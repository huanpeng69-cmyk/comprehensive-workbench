package com.workbench.ai.application.tool;

import java.util.Map;
import java.util.Set;

/**
 * Agent 可调用的工具抽象。每个工具描述自己是什么、参数长什么样、怎么执行。
 * 返回的字符串就是喂回模型的「工具结果」——任何异常都应降级成说明性文本，绝不能抛出，
 * 否则会打断整个 Agent 循环。该契约由工具自觉遵守；越界、卡死、超时等「不合约」情况
 * 由 {@link ToolInvoker} 兜底（隔离执行 + 超时中断 + 降级文案），编排层不直接调用本接口。
 */
public interface AgentTool {

  /** 工具名（与 LLM function calling 的 name 对齐）。 */
  String name();

  /** 给模型看的工具用途说明。 */
  String description();

  /** OpenAI function calling 的 parameters JSON Schema 对象（不含外层 type=function 包裹）。 */
  Map<String, Object> parametersSchema();

  /** 执行工具，返回给模型的文本结果。 */
  String execute(Map<String, Object> args);

  /**
   * 带调用者身份的执行入口。默认退回旧签名供只读兼容工具使用；依赖归属范围的工具必须覆写此方法。
   * ToolInvoker 在主线程快照调用者后显式传入，工具线程不得回读 SecurityContext。
   */
  default String execute(Map<String, Object> args, ToolCaller caller) {
    FormFillOwner previous = FormFillOwnerContext.bind(FormFillOwner.fromCaller(caller));
    try {
      return execute(args);
    } finally {
      FormFillOwnerContext.restore(previous);
    }
  }

  /**
   * 允许调用本工具的角色码（去掉 {@code ROLE_} 前缀，如 {@code HR}、{@code ADMIN}）。
   *
   * <p>空集合表示不限制角色。默认不限制是为了不改动既有工具的行为；新增的敏感工具应显式声明，
   * 由 {@link ToolInvoker} 在调用前比对当前用户角色，不足则拒绝并留 {@code DENIED} 审计。</p>
   */
  default Set<String> requiredRoles() {
    return Set.of();
  }

  /**
   * 是否只读工具（只查不改）。
   *
   * <p>这是<b>有强制力</b>的声明，不只是给审计看的一个标记：返回 {@code false} 的工具由
   * {@link ToolInvoker} 在执行前另做授权判定，未显式授权时一律拒绝并留 {@code DENIED/403}
   * 审计，不进工具实现。默认 {@code true} 是保守取值——新工具不声明即按「不会改动任何数据」处理。</p>
   *
   * <p>反向的风险也写在这里：返回值写错方向（本该 false 却写了 true）不会被任何判定拦下，
   * 只会让一个写工具在审计里伪装成只读。故实现写类工具时必须同时覆盖
   * {@link #writesResource()}，并把该资源登记进 {@link ToolInvoker#AUTHORIZED_WRITE_RESOURCES}，
   * 否则它<b>根本调不通</b>（见 {@link #writesResource()}）。</p>
   */
  default boolean readOnly() {
    return true;
  }

  /**
   * 本工具会写入的资源码，供 {@link ToolInvoker} 做「写操作必须显式授权」判定。
   *
   * <p>默认 {@code null} 表示<b>未声明写入资源</b>：除非 {@link #readOnly()} 显式为 {@code false}
   * 且该资源已登记在 {@link ToolInvoker#AUTHORIZED_WRITE_RESOURCES}，否则声明为写类
   * （{@code readOnly() == false}）的工具会被一律拒绝。</p>
   *
   * <p>为什么需要这一层而不是只看 {@code readOnly()}：{@code readOnly} 是一个布尔开关，
   * 任何新工具复制粘贴时都可能漏改，漏改的后果是「写工具静默通过只读判定」——
   * 这正是本类 javadoc 所警告的失效方向。资源码是具体字符串，未登记即拒绝，
   * 把「漏声明」变成「跑不通」而不是「越权」。</p>
   *
   * @return 资源码（如 {@code "form:fill"}）；只读工具返回 {@code null}
   */
  default String writesResource() {
    return null;
  }

  /**
   * 是否要求「项目部」数据范围。
   *
   * <p>{@code true}（默认）表示工具只能在该用户的<b>项目上下文</b>内执行：调用者既没有
   * {@code projectId}、又不具备全公司数据范围（{@code data_scope=COMPANY}）时，
   * {@link ToolInvoker} 直接拒绝并留 {@code DENIED} 审计，不进入工具实现。
   * COMPANY 级角色合法地没有 {@code projectId}，因此判定用「全公司范围 OR 已绑定项目部」，
   * 而不是「projectId 非空」——硬判会误拒公司级账号。</p>
   *
   * <p>默认 {@code true} 是保守取值：新工具不声明即按「需要项目范围」处理，
   * 写错方向的代价是拒绝而不是越权。确实与项目部无关的工具（如外部知识库检索）必须显式声明
   * {@code false}，并在其 javadoc 里说明理由。</p>
   */
  default boolean needsProjectScope() {
    return true;
  }

  /** 单次调用最长等待毫秒数；超时由 {@link ToolInvoker} 中断并按「工具超时」降级。 */
  default int timeoutMs() {
    return 15_000;
  }

  /**
   * 工具返回结果的最大字符数；超出由 {@link ToolInvoker} 截断后再回灌给模型。
   *
   * <p>这是「指令/表单值注入预算」的落点（ADR-M015）：像「生成表单填充值」这类工具会把
   * 一整套字段值回灌给模型，值体积极易随字段个数线性膨胀，逐条内联最终挤爆上下文窗口。
   * 工具必须按「预估输出体积」声明上限，由执行器统一截断——不截断只审计，等于把 400 甩给用户。</p>
   *
   * <p>默认 {@value #DEFAULT_RESULT_MAX_CHARS} 与既有工具行为对齐（原 KnowledgeBaseTool 就在
   * 4000 处截断）；新增注入类工具应据此按「字段数 × 单值长」估算并覆盖。</p>
   */
  default int resultMaxChars() {
    return DEFAULT_RESULT_MAX_CHARS;
  }

  /** {@link #resultMaxChars()} 的默认值：与既有工具结果截断口径一致。 */
  int DEFAULT_RESULT_MAX_CHARS = 4_000;
}