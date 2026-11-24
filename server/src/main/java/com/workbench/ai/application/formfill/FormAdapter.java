package com.workbench.ai.application.formfill;

import java.util.List;
import java.util.Map;

/**
 * 表单代填的「业务接入点」（PageScript 的执行载体，ADR-M016）。
 *
 * <p>每个可被智能体代填的业务表单实现一个 {@link FormAdapter}，声明三件事：</p>
 * <ol>
 *   <li><b>可填字段白名单</b>（{@link #fieldSpecs()}）——模型只能产出这些字段的值；</li>
 *   <li><b>目标记录视图权限 + 快照</b>（{@link #loadForWrite(String)}）——按 bizId 取记录，<b>复用
 *       各业务 Service 现有的数据范围守卫</b>（单位 + 项目部两级），无权限/不存在抛异常；</li>
 *   <li><b>真正落库</b>（{@link #applyValues(String, Map)}）——把代填值通过<b>既有写路径</b>
 *       （如 {@code LeaveService.update} / {@code EmployeeService.update}）落库，不绕过任何权限守卫。</li>
 * </ol>
 *
 * <p><b>为什么落库必须走 Service 而不直改实体</b>：各 Service 的 update 里已做了
 * {@code assertCanModify}（单位 + 项目部）+ 归属解析 + 流程集成。Adapter 若绕过它直接改实体，
 * 就是开了一条绕过现有权限守卫的旁路——正是《手脑分离》文档最警惕的「Agent 成为越权口子」。
 * 所以 {@link #applyValues} 的契约是「交给 Service 落库」，权限校验在 Service 内完成。</p>
 *
 * <p>接入方式与 {@code BizCompletionRegistry} 一致：各 Adapter 注册进
 * {@link FormAdapterRegistry}，{@code FormFillApplyService} 按 bizType 找到对应 Adapter。
 * 新增一个表单 = 新写一个 Adapter + 注册，不动 apply 管道。</p>
 */
public interface FormAdapter {

  /** 业务类型码（与前端传的 bizType 一致），如 leave / notice / employee。 */
  String bizType();

  /** 可填字段白名单。Key 是字段名，Value 是规格。 */
  List<FieldSpec> fieldSpecs();

  /**
   * 按 bizId 取目标记录并做<b>视图权限校验</b>。
   *
   * <p>返回当前记录的结构性快照（用于失败回滚对比）；无权限 / 不存在必须抛异常，
   * 由 {@code FormFillApplyService} 转成明确错误，<b>绝不能让 apply 落成越权写</b>。
   * 具体业务范围校验（单位 / 项目部）委托给各业务 Service 既有守卫。</p>
   *
   * @return 当前记录快照（任意可哈希对象，用于回滚对比）；必须非 null
   */
  Object loadForWrite(String bizId);

  /**
   * 把代填值应用到 bizId 记录并<b>通过既有写路径落库</b>。
   *
   * <p>实现里用 fieldSpecs() 的字段名映射到实体属性，构造一条调用
   * {@code XxxService.update(bizId, entity)} 的请求。权限校验在 Service 内完成。</p>
   *
   * @return 落库后的结果（VO / 实体），供前端确认
   */
  Object applyValues(String bizId, Map<String, Object> fields);
}