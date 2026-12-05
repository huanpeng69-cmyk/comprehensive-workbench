package com.workbench.salary.application;

import com.workbench.platform.ai.BusinessQueryPort;
import com.workbench.platform.ai.BusinessQueryScope;
import com.workbench.salary.domain.SalaryRecord;
import com.workbench.salary.repository.SalaryRecordRepository;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;

/** 工资给 Agent 的只读查询适配器；查询角色和单位门槛由 AI facade 统一校验。 */
@Component
public class SalaryBusinessQueryPort implements BusinessQueryPort {

  private static final int MAX_ROWS = 50;
  private final SalaryRecordRepository repository;

  public SalaryBusinessQueryPort(SalaryRecordRepository repository) {
    this.repository = repository;
  }

  @Override
  public String resource() { return "salary"; }

  @Override
  public List<Map<String, Object>> query(BusinessQueryScope scope,
      Map<String, Object> filters, List<String> fields, int limit) {
    String month = value(filters, "month");
    if (month == null || !month.matches("\\d{4}-\\d{2}")) {
      throw new IllegalArgumentException("读取工资数据必须提供 month=YYYY-MM");
    }
    return repository.findByCompanyIdAndMonthOrderBySeqAscIdAsc(scope.companyId(), month).stream()
        .limit(Math.min(MAX_ROWS, limit)).map(r -> select(r, fields)).toList();
  }

  private static Map<String, Object> select(SalaryRecord r, List<String> fields) {
    Map<String, Object> all = new LinkedHashMap<>();
    all.put("id", r.getId()); all.put("month", r.getMonth()); all.put("department", r.getDepartment());
    all.put("seq", r.getSeq()); all.put("name", r.getName()); all.put("salaryGrade", r.getSalaryGrade());
    all.put("postDays", r.getPostDays()); all.put("postSalary", r.getPostSalary());
    all.put("titleAllowance", r.getTitleAllowance()); all.put("overtime", r.getOvertime());
    all.put("bonus", r.getBonus()); all.put("dueTotal", r.getDueTotal()); all.put("netTotal", r.getNetTotal());
    Map<String, Object> out = new LinkedHashMap<>();
    for (String f : fields) if (all.containsKey(f)) out.put(f, all.get(f));
    return out;
  }

  private static String value(Map<String, Object> filters, String key) {
    Object value = filters == null ? null : filters.get(key);
    return value == null || String.valueOf(value).isBlank() ? null : String.valueOf(value).trim();
  }
}
