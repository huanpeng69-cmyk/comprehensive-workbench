package com.workbench.ai.application.formfill;

/**
 * 一个可填表单字段的规格（白名单 + 类型 + 必填 + 长度）。
 *
 * <p>由 {@link FormAdapter#fieldSpecs()} 声明，供两处使用：</p>
 * <ul>
 *   <li>前端构造 user 消息时，把字段 schema 带进去让模型知道该产哪些值；</li>
 *   <li>{@code ParseFormFillTool} 校验模型产出的值：字段名必须在白名单内、类型/长度/必填合规。</li>
 * </ul>
 *
 * @param field      字段名（与业务实体属性对应，如 {@code reason} / {@code days}）
 * @param type       值类型：{@code string} / {@code integer} / {@code number} / {@code boolean}
 * @param required   是否必填
 * @param maxLength  最大长度（字符串类型）；非字符串字段可不设，默认不限制
 * @param label      中文名，用于模型理解和前端确认面板展示
 */
public record FieldSpec(
    String field,
    String type,
    boolean required,
    int maxLength,
    String label) {

  /** 简化构造：非必填、不限长。 */
  public static FieldSpec of(String field, String type, String label) {
    return new FieldSpec(field, type, false, Integer.MAX_VALUE, label);
  }

  /** 必填字符串字段。 */
  public static FieldSpec required(String field, String label) {
    return new FieldSpec(field, "string", true, Integer.MAX_VALUE, label);
  }
}