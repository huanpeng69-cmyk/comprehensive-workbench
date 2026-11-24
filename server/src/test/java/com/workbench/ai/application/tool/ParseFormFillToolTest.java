package com.workbench.ai.application.tool;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * 表单代填解析工具（{@link ParseFormFillTool}）的严格失败校验。
 *
 * <p>锁住四条契约：合法值暂存并回 sessionId（值不经过模型）；字段不在白名单 / 值类型错 /
 * 缺必填 / 超长 都按「严格失败」抛异常——绝不能吞成「已暂存」，否则前端会拿到一份假填单。</p>
 */
class ParseFormFillToolTest {

  private final FormFillStore store = new FormFillStore();
  private final ParseFormFillTool tool = new ParseFormFillTool(store);

  /** 一张最小请假单的字段 schema（白名单 + 类型 + 必填）。 */
  private static Map<String, Object> schema() {
    Map<String, Object> reason = new LinkedHashMap<>();
    reason.put("type", "string");
    reason.put("required", true);
    Map<String, Object> days = new LinkedHashMap<>();
    days.put("type", "integer");
    days.put("required", true);
    Map<String, Object> note = new LinkedHashMap<>();
    note.put("type", "string");
    note.put("maxLength", 50);
    Map<String, Object> s = new LinkedHashMap<>();
    s.put("reason", reason);
    s.put("days", days);
    s.put("note", note);
    return s;
  }

  @Test
  void validFieldsAreStoredAndReturnSessionId() {
    Map<String, Object> args = new LinkedHashMap<>();
    args.put("session_id", "sess-1");
    args.put("schema", schema());
    Map<String, Object> fields = new LinkedHashMap<>();
    fields.put("reason", "家中有事");
    fields.put("days", 2);
    args.put("fields", fields);

    String result = tool.execute(args);

    assertTrue(result.contains("sessionId=sess-1"), "必须回 sessionId，不把值带给模型，实际：" + result);
    assertTrue(!result.contains("家中有事"), "值绝不能出现在工具返回文本里（否则模型/浏览器会看到），实际：" + result);
    // 暂存里能取回原值（apply 阶段用），且是同一份。
    Map<String, Object> stored = store.consume("sess-1");
    assertNotNull(stored, "校验通过后值必须已暂存，apply 阶段才能取到");
    assertEquals("家中有事", stored.get("reason"));
    assertEquals(2, stored.get("days"));
  }

  @Test
  void fieldOutsideWhitelistIsStrictFailure() {
    Map<String, Object> args = argsWithFields(Map.of("salary", "10000")); // salary 不在 schema

    IllegalArgumentException ex = assertThrows(IllegalArgumentException.class, () -> tool.execute(args));

    assertTrue(ex.getMessage().contains("salary"), "要指出是哪个字段越权，实际：" + ex.getMessage());
    assertTrue(ex.getMessage().contains("白名单"), "要说明是白名单问题，实际：" + ex.getMessage());
  }

  @Test
  void typeMismatchIsStrictFailure() {
    // schema 里 days 是 integer，模型却给了字符串。
    Map<String, Object> fields = new LinkedHashMap<>();
    fields.put("reason", "病假");
    fields.put("days", "不是数字");
    Map<String, Object> args = argsWithFields(fields);

    IllegalArgumentException ex = assertThrows(IllegalArgumentException.class, () -> tool.execute(args));

    assertTrue(ex.getMessage().contains("days"), "实际：" + ex.getMessage());
    assertTrue(ex.getMessage().contains("类型"), "实际：" + ex.getMessage());
  }

  @Test
  void missingRequiredFieldIsStrictFailure() {
    // reason 标了 required，却缺失。
    Map<String, Object> fields = new LinkedHashMap<>();
    fields.put("days", 1);
    Map<String, Object> args = argsWithFields(fields);

    IllegalArgumentException ex = assertThrows(IllegalArgumentException.class, () -> tool.execute(args));

    assertTrue(ex.getMessage().contains("reason"), "要指出缺失的必填字段，实际：" + ex.getMessage());
    assertTrue(ex.getMessage().contains("必填"), "实际：" + ex.getMessage());
  }

  @Test
  void overLengthFieldIsStrictFailure() {
    Map<String, Object> fields = new LinkedHashMap<>();
    fields.put("reason", "事假");
    fields.put("days", 1);
    fields.put("note", "a".repeat(60)); // maxLength=50
    Map<String, Object> args = argsWithFields(fields);

    IllegalArgumentException ex = assertThrows(IllegalArgumentException.class, () -> tool.execute(args));

    assertTrue(ex.getMessage().contains("note"), "实际：" + ex.getMessage());
    assertTrue(ex.getMessage().contains("超长"), "实际：" + ex.getMessage());
  }

  @Test
  void blankSessionIdIsStrictFailure() {
    Map<String, Object> args = argsWithFields(Map.of("reason", "事假", "days", 1));
    args.put("session_id", "  ");

    IllegalArgumentException ex = assertThrows(IllegalArgumentException.class, () -> tool.execute(args));

    assertTrue(ex.getMessage().contains("session_id"), "实际：" + ex.getMessage());
  }

  private static Map<String, Object> argsWithFields(Map<String, Object> fields) {
    Map<String, Object> args = new LinkedHashMap<>();
    args.put("session_id", "sess-x");
    args.put("schema", schema());
    args.put("fields", fields);
    return args;
  }
}