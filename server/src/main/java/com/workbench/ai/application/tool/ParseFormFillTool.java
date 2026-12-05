package com.workbench.ai.application.tool;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;

/**
 * 表单代填的「解析 + 校验 + 暂存」工具（ADR-M016）。
 *
 * <p>它是 P1a 的注入类工具：模型读了 user 消息里的页面上下文（表单字段 schema 与用户指令）后，
 * 把每个字段要填的值作为 {@code tool_calls} 参数调本工具；本工具做三件事：</p>
 * <ol>
 *   <li><b>结构化校验</b>：字段名必须都在入参自带的 {@code schema} 白名单内（防模型幻觉出
 *       不存在的字段）、值类型 / 长度合规——校验失败按「严格失败」抛异常，由 {@link ToolInvoker}
 *       降级成说明性文本回灌，模型据此修正后重试；</li>
 *   <li><b>会话级密文暂存</b>：校验通过的表单值存入 {@link FormFillStore}，值不落库、不进模型、不进浏览器；</li>
 *   <li><b>回 id</b>：只把 {@code sessionId} 给模型——后续 {@code apply} 用这个 id 取密文落库。</li>
 * </ol>
 *
 * <p><b>为什么 schema 随入参而不是服务端登记</b>：本工具不依赖页面脚本登记表，字段白名单由
 * 前端在构造 user 消息时带入（页面知道自己的表单结构）；这轮先立住「校验 + 暂存」的骨架，
 * 真正的页面脚本（{@code PageScript}，按业务表单登记可填字段）在 P1b 引入并收紧白名单。</p>
 *
 * <p><b>语义归属</b>：本工具不写任何业务库（只写内存暂存），故 {@link #readOnly()} 为 true；
 * 暂存值按 {@code sessionId} 归属，与项目部无关，故 {@link #needsProjectScope()} 为 false——
 * 它不查任何业务数据，只是把模型产出的值暂存起来等 apply。</p>
 */
@Component
public class ParseFormFillTool implements AgentTool {

  /** 工具名：与 LLM function calling 对齐。 */
  static final String NAME = "parse_form_fill";

  private final FormFillStore store;

  public ParseFormFillTool(FormFillStore store) {
    this.store = store;
  }

  @Override
  public String name() {
    return NAME;
  }

  @Override
  public String description() {
    return "把用户消息里描述的、要填入当前表单的字段值收集起来做结构化校验并暂存，"
        + "返回一个 sessionId。模型在理解了用户指令、确定了每个表单字段该填什么之后调用本工具，"
        + "入参 fields 是 {字段名: 值} 的映射，schema 是允许出现的字段白名单（来自页面上下文）。"
        + "调用成功后模型只需把返回的 sessionId 报给用户，不要回显字段值。";
  }

  @Override
  public Map<String, Object> parametersSchema() {
    Map<String, Object> sessionId = new LinkedHashMap<>();
    sessionId.put("type", "string");
    sessionId.put("description", "本次填单的会话标识，由前端随页面上下文一并提供，模型原样透传");
    Map<String, Object> schema = new LinkedHashMap<>();
    schema.put("type", "object");
    schema.put("description", "允许出现的字段白名单：字段名 → {type, maxLength, required}，来自页面上下文");
    Map<String, Object> fields = new LinkedHashMap<>();
    fields.put("type", "object");
    fields.put("description", "要填的表单值：{字段名: 值}，字段名必须都在 schema 内");
    Map<String, Object> props = new LinkedHashMap<>();
    props.put("session_id", sessionId);
    props.put("schema", schema);
    props.put("fields", fields);
    Map<String, Object> root = new LinkedHashMap<>();
    root.put("type", "object");
    root.put("properties", props);
    root.put("required", List.of("session_id", "schema", "fields"));
    return root;
  }

  @Override
  public boolean needsProjectScope() {
    return false;
  }

  @Override
  public boolean readOnly() {
    // 不写任何业务库，只写内存暂存；故算只读。真正落库在 P1b 的 apply 接口，由那边做写授权。
    return true;
  }

  /**
   * 校验并暂存表单值，返回 {@code sessionId}。
   *
   * <p><b>本方法抛异常是设计内的</b>：校验失败按「严格失败」抛出（{@link ToolInvoker} 会把它
   * 降级成说明性文本回灌给模型，模型据此修正）。这不同于「execute 不抛异常」的通用契约——
   * 对解析工具，失败必须显式、可诊断，不能吞成「已暂存」。</p>
   *
   * @throws IllegalArgumentException 校验失败：字段不在白名单、值类型错、超长、缺必填
   */
  @Override
  public String execute(Map<String, Object> args) {
    String sessionId = asString(args.get("session_id"));
    if (sessionId == null || sessionId.isBlank()) {
      throw new IllegalArgumentException("session_id 缺失：无法定位本次填单的暂存位置。");
    }
    Map<String, Object> schema = asMap(args.get("schema"));
    if (schema.isEmpty()) {
      throw new IllegalArgumentException("schema 为空：缺少字段白名单，无法校验字段合法性。");
    }
    Map<String, Object> fields = asMap(args.get("fields"));
    if (fields.isEmpty()) {
      throw new IllegalArgumentException("fields 为空：没有要填的表单值。");
    }

    StringBuilder problems = new StringBuilder();
    for (Map.Entry<String, Object> e : fields.entrySet()) {
      String field = e.getKey();
      Object value = e.getValue();
      // 白名单判定：字段名必须出现在 schema 里。
      if (!schema.containsKey(field)) {
        problems.append("字段「").append(field).append("」不在表单白名单内；");
        continue;
      }
      @SuppressWarnings("unchecked")
      Map<String, Object> spec = (Map<String, Object>) schema.get(field);
      // 值类型校验。
      String wantType = asString(spec == null ? null : spec.get("type"));
      if (!typeMatches(wantType, value)) {
        problems.append("字段「").append(field).append("」值类型不符（期望 ").append(wantType)
            .append("，实际 ").append(valueType(value)).append("）；");
        continue;
      }
      // 长度校验。
      int maxLen = asInt(spec == null ? null : spec.get("maxLength"), Integer.MAX_VALUE);
      if (value != null && String.valueOf(value).length() > maxLen) {
        problems.append("字段「").append(field).append("」超长（上限 ").append(maxLen).append(" 字符）；");
      }
    }
    // 必填字段判定：schema 里标了 required 的，fields 里必须有。
    for (Map.Entry<String, Object> e : schema.entrySet()) {
      Map<String, Object> spec = asMap(e.getValue());
      if (Boolean.TRUE.equals(spec.get("required")) && !fields.containsKey(e.getKey())) {
        problems.append("必填字段「").append(e.getKey()).append("」缺失；");
      }
    }

    if (problems.length() > 0) {
      throw new IllegalArgumentException(
          "表单值校验未通过，请修正后重试：" + problems.substring(0, Math.min(problems.length(), 500)));
    }

    // 全部通过：暂存，值不经过模型。
    store.put(sessionId, fields, FormFillOwnerContext.current());
    return "已暂存本次填单的表单值，sessionId=" + sessionId
        + "。请把 sessionId 报给用户，不要回显字段值。";
  }

  private static boolean typeMatches(String wantType, Object value) {
    if (value == null) {
      return true;
    }
    if (wantType == null) {
      return true;
    }
    return switch (wantType) {
      case "string" -> value instanceof String;
      case "integer" -> value instanceof Number;
      case "number" -> value instanceof Number;
      case "boolean" -> value instanceof Boolean;
      default -> true;
    };
  }

  private static String valueType(Object value) {
    if (value instanceof String) {
      return "string";
    }
    if (value instanceof Number) {
      return "number";
    }
    if (value instanceof Boolean) {
      return "boolean";
    }
    return value == null ? "null" : value.getClass().getSimpleName();
  }

  private static String asString(Object o) {
    return o == null ? null : String.valueOf(o).trim();
  }

  private static int asInt(Object o, int def) {
    if (o instanceof Number n) {
      return n.intValue();
    }
    if (o instanceof String s && s.matches("\\d+")) {
      return Integer.parseInt(s);
    }
    return def;
  }

  @SuppressWarnings("unchecked")
  private static Map<String, Object> asMap(Object o) {
    if (o instanceof Map<?, ?> m) {
      return (Map<String, Object>) m;
    }
    return new LinkedHashMap<>();
  }
}