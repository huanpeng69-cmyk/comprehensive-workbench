package com.workbench.ai.application.tool;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Component;

/**
 * Agent 受控业务数据读取工具（ADR-M017）。
 *
 * <p>只允许查询注册资源和字段；过滤条件只用于业务筛选，单位、项目部和租户范围永远取自
 * {@link ToolCaller}，模型不能通过参数伪造范围。工资额外要求 HR/财务/系统管理员角色，
 * 查询结果由 {@link BusinessDataQueryService} 脱敏、限行并序列化。</p>
 */
@Component
public class QueryBusinessDataTool implements AgentTool {

  private final BusinessDataQueryService queryService;

  public QueryBusinessDataTool(BusinessDataQueryService queryService) {
    this.queryService = queryService;
  }

  @Override
  public String name() {
    return "query_business_data";
  }

  @Override
  public String description() {
    return "读取当前用户有权查看的业务数据。支持 employee（人员）、leave（请假）、salary（工资）。"
        + "只能使用资源允许的字段和业务过滤条件；不要传 companyId、projectId 或 tenantId，"
        + "系统会按当前登录身份自动限制数据范围。工资必须提供 month=YYYY-MM。";
  }

  @Override
  public Map<String, Object> parametersSchema() {
    Map<String, Object> resource = new LinkedHashMap<>();
    resource.put("type", "string");
    resource.put("enum", List.of("employee", "leave", "salary"));
    resource.put("description", "要读取的业务资源");

    Map<String, Object> filters = new LinkedHashMap<>();
    filters.put("type", "object");
    filters.put("description", "业务筛选条件；不要传 companyId/projectId/tenantId");
    filters.put("additionalProperties", true);

    Map<String, Object> fields = new LinkedHashMap<>();
    fields.put("type", "array");
    fields.put("items", Map.of("type", "string"));
    fields.put("description", "要返回的字段；未提供时使用该资源的安全默认字段");

    Map<String, Object> props = new LinkedHashMap<>();
    props.put("resource", resource);
    props.put("filters", filters);
    props.put("fields", fields);

    Map<String, Object> schema = new LinkedHashMap<>();
    schema.put("type", "object");
    schema.put("properties", props);
    schema.put("required", List.of("resource"));
    return schema;
  }

  @Override
  public String execute(Map<String, Object> args) {
    return "【缺少调用者范围】业务查询必须由 Agent 身份快照调用。";
  }

  @Override
  public String execute(Map<String, Object> args, ToolCaller caller) {
    String resource = args == null ? null : stringValue(args.get("resource"));
    Map<String, Object> filters = args == null ? Map.of() : mapValue(args.get("filters"));
    List<String> fields = args == null ? List.of() : stringList(args.get("fields"));
    return queryService.query(resource, filters, fields, caller);
  }

  @Override
  public Set<String> requiredRoles() {
    // salary 在 facade 内另做 HR/FINANCE/SYSTEM_ADMIN 门槛；employee/leave 保持现有范围语义。
    return Set.of();
  }

  private static String stringValue(Object value) {
    return value == null ? null : String.valueOf(value).trim();
  }

  @SuppressWarnings("unchecked")
  private static Map<String, Object> mapValue(Object value) {
    if (value instanceof Map<?, ?> map) {
      return (Map<String, Object>) map;
    }
    return Map.of();
  }

  private static List<String> stringList(Object value) {
    if (!(value instanceof List<?> list)) {
      return List.of();
    }
    return list.stream().filter(item -> item instanceof String)
        .map(item -> ((String) item).trim()).filter(item -> !item.isBlank()).distinct().toList();
  }
}
