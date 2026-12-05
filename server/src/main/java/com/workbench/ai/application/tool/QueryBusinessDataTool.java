package com.workbench.ai.application.tool;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Component;

/** Agent 受控业务数据读取工具（ADR-M017）。 */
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
    return "读取当前用户有权查看的业务数据。支持 employee（人员）、leave（请假）、salary（工资）、"
        + "condolence（慰问金）、party_fee（党费）、notice（公告）、workflow（待办/我的流程）。"
        + "只能使用资源允许的字段和业务过滤条件；不要传 companyId、projectId 或 tenantId，"
        + "系统会按当前登录身份自动限制数据范围。工资必须提供 month=YYYY-MM。";
  }

  @Override
  public Map<String, Object> parametersSchema() {
    Map<String, Object> resource = new LinkedHashMap<>();
    resource.put("type", "string");
    resource.put("enum", List.of("employee", "leave", "salary", "condolence", "party_fee", "notice", "workflow"));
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
