package com.workbench.condolence.application;

import com.workbench.condolence.domain.Condolence;
import com.workbench.condolence.repository.CondolenceRepository;
import com.workbench.platform.ai.BusinessQueryPort;
import com.workbench.platform.ai.BusinessQueryScope;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;

/** 慰问金给 Agent 的只读查询适配器；默认隐藏事由和审批意见等敏感正文。 */
@Component
public class CondolenceBusinessQueryPort implements BusinessQueryPort {

  private static final int MAX_ROWS = 50;
  private final CondolenceRepository repository;

  public CondolenceBusinessQueryPort(CondolenceRepository repository) {
    this.repository = repository;
  }

  @Override
  public String resource() { return "condolence"; }

  @Override
  public List<Map<String, Object>> query(BusinessQueryScope scope,
      Map<String, Object> filters, List<String> fields, int limit) {
    List<Condolence> rows = scope.companyScope()
        ? repository.findByCompanyIdOrderByCreatedAtDesc(scope.companyId())
        : scope.projectId() == null ? List.of()
            : repository.findByProjectIdOrderByCreatedAtDesc(scope.projectId());
    String status = value(filters, "status");
    return rows.stream().filter(r -> status == null || status.equals(r.getStatus()))
        .limit(Math.min(MAX_ROWS, limit)).map(r -> select(r, fields)).toList();
  }

  private static Map<String, Object> select(Condolence r, List<String> fields) {
    Map<String, Object> all = new LinkedHashMap<>();
    all.put("id", r.getId()); all.put("applicant", r.getApplicant()); all.put("project", r.getProject());
    all.put("category", r.getCategory()); all.put("status", r.getStatus()); all.put("createdAt", r.getCreatedAt());
    all.put("amount", r.getAmount());
    Map<String, Object> out = new LinkedHashMap<>();
    for (String f : fields) if (all.containsKey(f)) out.put(f, all.get(f));
    return out;
  }

  private static String value(Map<String, Object> filters, String key) {
    Object value = filters == null ? null : filters.get(key);
    return value == null || String.valueOf(value).isBlank() ? null : String.valueOf(value).trim();
  }
}
