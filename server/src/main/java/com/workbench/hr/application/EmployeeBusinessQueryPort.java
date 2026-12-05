package com.workbench.hr.application;

import com.workbench.hr.domain.Employee;
import com.workbench.hr.repository.EmployeeRepository;
import com.workbench.platform.ai.BusinessQueryPort;
import com.workbench.platform.ai.BusinessQueryScope;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;

/** 人员花名册给 Agent 的只读查询适配器；脱敏与字段白名单留在业务边界内。 */
@Component
public class EmployeeBusinessQueryPort implements BusinessQueryPort {

  private static final int MAX_ROWS = 50;
  private final EmployeeRepository repository;

  public EmployeeBusinessQueryPort(EmployeeRepository repository) {
    this.repository = repository;
  }

  @Override
  public String resource() { return "employee"; }

  @Override
  public List<Map<String, Object>> query(BusinessQueryScope scope,
      Map<String, Object> filters, List<String> fields, int limit) {
    List<Employee> rows;
    if (scope.companyScope()) {
      rows = repository.findAllByCompanyIdOrderBySeqAscIdAsc(scope.companyId());
    } else if (scope.projectId() != null) {
      rows = repository.findByProjectIdOrderBySeqAscIdAsc(scope.projectId());
    } else {
      return List.of();
    }
    String keyword = value(filters, "keyword");
    return rows.stream().filter(e -> keyword == null || contains(e.getName(), keyword)
        || contains(e.getPosition(), keyword) || contains(e.getProject(), keyword))
        .limit(Math.min(MAX_ROWS, limit)).map(e -> select(e, fields)).toList();
  }

  private static Map<String, Object> select(Employee e, List<String> fields) {
    Map<String, Object> all = new LinkedHashMap<>();
    all.put("id", e.getId()); all.put("seq", e.getSeq()); all.put("name", e.getName());
    all.put("gender", e.getGender()); all.put("age", e.getAge()); all.put("joinDate", e.getJoinDate());
    all.put("employmentType", e.getEmploymentType()); all.put("education", e.getEducation());
    all.put("school", e.getSchool()); all.put("major", e.getMajor()); all.put("title", e.getTitle());
    all.put("political", e.getPolitical()); all.put("position", e.getPosition());
    all.put("salaryGrade", e.getSalaryGrade()); all.put("project", e.getProject());
    all.put("status", e.getStatus()); all.put("certificates", e.getCertificates());
    all.put("contractRel", e.getContractRel()); all.put("category", e.getCategory());
    Map<String, Object> out = new LinkedHashMap<>();
    for (String f : fields) if (all.containsKey(f)) out.put(f, all.get(f));
    return out;
  }

  private static String value(Map<String, Object> filters, String key) {
    Object value = filters == null ? null : filters.get(key);
    return value == null || String.valueOf(value).isBlank() ? null : String.valueOf(value).trim();
  }

  private static boolean contains(String value, String keyword) {
    return value != null && value.toLowerCase().contains(keyword.toLowerCase());
  }
}
