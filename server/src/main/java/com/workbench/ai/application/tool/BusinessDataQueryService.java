package com.workbench.ai.application.tool;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.workbench.platform.ai.BusinessQueryPort;
import com.workbench.platform.ai.BusinessQueryScope;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;

/**
 * Agent 只读业务查询 facade。
 *
 * <p>AI 模块只依赖 platform.ai 查询端口，业务 Repository 由各业务模块自己的适配器持有；
 * 这样不会破坏模块边界。公司、项目和角色范围来自 ToolCaller，模型传入的同名参数被忽略。</p>
 */
@Service
public class BusinessDataQueryService {

  private static final int MAX_ROWS = 50;
  private static final int MAX_TEXT = 12_000;

  private final Map<String, BusinessQueryPort> ports;
  private final ObjectMapper objectMapper;

  public BusinessDataQueryService(List<BusinessQueryPort> queryPorts, ObjectMapper objectMapper) {
    this.ports = queryPorts.stream().collect(java.util.stream.Collectors.toUnmodifiableMap(
        BusinessQueryPort::resource, p -> p, (a, b) -> a));
    this.objectMapper = objectMapper;
  }

  /** 受控读取入口：资源、字段、行数和数据范围均由服务端白名单控制。 */
  public String query(String resource, Map<String, Object> filters,
      List<String> requestedFields, ToolCaller caller) {
    if (caller == null || caller.companyId() == null) {
      return "【无权限】当前登录态缺少单位范围，无法读取业务数据。";
    }
    String normalized = resource == null ? "" : resource.trim().toLowerCase();
    BusinessQueryPort port = ports.get(normalized);
    if (port == null) {
      throw new IllegalArgumentException("不支持的业务资源：" + resource
          + "（当前支持 " + ports.keySet().stream().sorted().toList() + "）");
    }
    if ("salary".equals(normalized) || "party_fee".equals(normalized)) {
      requirePrivilegedRole(caller, normalized);
    }
    if ("salary".equals(normalized) && stringFilter(filters, "month") == null) {
      throw new IllegalArgumentException("读取工资数据必须提供 month=YYYY-MM");
    }
    List<String> fields = normalizeFields(normalized, requestedFields);
    BusinessQueryScope scope = new BusinessQueryScope(
        caller.username(), caller.roles(), caller.companyId(), caller.projectId(), caller.companyScope());
    List<Map<String, Object>> rows = port.query(
        scope, filters == null ? Map.of() : filters, fields, MAX_ROWS);
    return toJson(Map.of("resource", normalized, "count", rows.size(), "rows", rows));
  }

  private static void requirePrivilegedRole(ToolCaller caller, String resource) {
    boolean allowed = caller.companyScope() && caller.roles().stream().anyMatch(role ->
        role.equals("HR_ADMIN") || role.equals("FINANCE") || role.equals("SYSTEM_ADMIN"));
    if (!allowed) {
      throw new IllegalStateException(resource + " 数据仅限 HR、财务或系统管理员读取");
    }
  }

  private static List<String> normalizeFields(String resource, List<String> requested) {
    List<String> allowed = switch (resource) {
      case "employee" -> List.of("id", "seq", "name", "gender", "age", "joinDate",
          "employmentType", "education", "school", "major", "title", "political",
          "position", "salaryGrade", "project", "status", "certificates", "contractRel", "category");
      case "leave" -> List.of("id", "applicant", "applicantName", "project", "leaveType",
          "startDate", "endDate", "days", "status", "createdAt");
      case "salary" -> List.of("id", "month", "department", "seq", "name", "salaryGrade",
          "postDays", "postSalary", "titleAllowance", "overtime", "bonus", "dueTotal", "netTotal");
      case "condolence" -> List.of("id", "applicant", "project", "category", "status", "createdAt", "amount");
      case "party_fee" -> List.of("id", "name", "quarter", "base1", "fee1", "base2", "fee2", "base3", "fee3", "total");
      case "notice" -> List.of("id", "title", "category", "scope", "publishedAt", "urgent", "content");
      case "workflow" -> List.of("taskId", "instanceId", "nodeName", "assignee", "status", "createdAt",
          "id", "bizType", "bizId", "title", "currentNodeSeq", "finishedAt");
      default -> List.of();
    };
    if (requested == null || requested.isEmpty()) {
      return allowed;
    }
    return requested.stream().filter(allowed::contains).distinct().toList();
  }

  private static String stringFilter(Map<String, Object> filters, String key) {
    Object value = filters == null ? null : filters.get(key);
    return value == null || String.valueOf(value).isBlank() ? null : String.valueOf(value).trim();
  }

  private String toJson(Object value) {
    try {
      String text = objectMapper.writeValueAsString(value);
      return text.length() <= MAX_TEXT ? text : text.substring(0, MAX_TEXT) + "…";
    } catch (JsonProcessingException ex) {
      return "【查询结果序列化失败】";
    }
  }
}
