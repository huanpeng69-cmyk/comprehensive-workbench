package com.workbench.leave.application;

import com.workbench.leave.domain.Leave;
import com.workbench.leave.repository.LeaveRepository;
import com.workbench.platform.ai.BusinessQueryPort;
import com.workbench.platform.ai.BusinessQueryScope;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;

/** 请假给 Agent 的只读查询适配器；默认不返回事由等私人内容。 */
@Component
public class LeaveBusinessQueryPort implements BusinessQueryPort {

  private static final int MAX_ROWS = 50;
  private final LeaveRepository repository;

  public LeaveBusinessQueryPort(LeaveRepository repository) {
    this.repository = repository;
  }

  @Override
  public String resource() { return "leave"; }

  @Override
  public List<Map<String, Object>> query(BusinessQueryScope scope,
      Map<String, Object> filters, List<String> fields, int limit) {
    List<Leave> rows;
    if (scope.companyScope()) {
      rows = repository.findByCompanyIdOrderByCreatedAtDesc(scope.companyId());
    } else if (scope.projectId() != null) {
      rows = repository.findByProjectIdOrderByCreatedAtDesc(scope.projectId());
    } else {
      return List.of();
    }
    String status = value(filters, "status");
    String applicant = value(filters, "applicant");
    return rows.stream().filter(r -> status == null || status.equals(r.getStatus()))
        .filter(r -> applicant == null || applicant.equals(r.getApplicant()))
        .limit(Math.min(MAX_ROWS, limit)).map(r -> select(r, fields)).toList();
  }

  private static Map<String, Object> select(Leave r, List<String> fields) {
    Map<String, Object> all = new LinkedHashMap<>();
    all.put("id", r.getId()); all.put("applicant", r.getApplicant());
    all.put("applicantName", r.getApplicantName()); all.put("project", r.getProject());
    all.put("leaveType", r.getLeaveType()); all.put("startDate", r.getStartDate());
    all.put("endDate", r.getEndDate()); all.put("days", r.getDays());
    all.put("status", r.getStatus()); all.put("createdAt", r.getCreatedAt());
    Map<String, Object> out = new LinkedHashMap<>();
    for (String f : fields) if (all.containsKey(f)) out.put(f, all.get(f));
    return out;
  }

  private static String value(Map<String, Object> filters, String key) {
    Object value = filters == null ? null : filters.get(key);
    return value == null || String.valueOf(value).isBlank() ? null : String.valueOf(value).trim();
  }
}
