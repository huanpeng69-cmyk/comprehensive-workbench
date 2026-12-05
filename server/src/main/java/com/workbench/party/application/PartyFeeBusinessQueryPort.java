package com.workbench.party.application;

import com.workbench.party.domain.PartyFee;
import com.workbench.party.repository.PartyFeeRepository;
import com.workbench.platform.ai.BusinessQueryPort;
import com.workbench.platform.ai.BusinessQueryScope;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;

/** 党费给 Agent 的只读查询适配器；facade 已校验 COMPANY + 特权角色。 */
@Component
public class PartyFeeBusinessQueryPort implements BusinessQueryPort {

  private static final int MAX_ROWS = 50;
  private final PartyFeeRepository repository;

  public PartyFeeBusinessQueryPort(PartyFeeRepository repository) {
    this.repository = repository;
  }

  @Override
  public String resource() { return "party_fee"; }

  @Override
  public List<Map<String, Object>> query(BusinessQueryScope scope,
      Map<String, Object> filters, List<String> fields, int limit) {
    String quarter = value(filters, "quarter");
    List<PartyFee> rows = quarter == null
        ? repository.findByCompanyIdOrderByIdAsc(scope.companyId())
        : repository.findByCompanyIdAndQuarterOrderByIdAsc(scope.companyId(), quarter);
    return rows.stream().limit(Math.min(MAX_ROWS, limit)).map(r -> select(r, fields)).toList();
  }

  private static Map<String, Object> select(PartyFee r, List<String> fields) {
    Map<String, Object> all = new LinkedHashMap<>();
    all.put("id", r.getId()); all.put("name", r.getName()); all.put("quarter", r.getQuarter());
    all.put("base1", r.getBase1()); all.put("fee1", r.getFee1()); all.put("base2", r.getBase2());
    all.put("fee2", r.getFee2()); all.put("base3", r.getBase3()); all.put("fee3", r.getFee3());
    all.put("total", r.getTotal());
    Map<String, Object> out = new LinkedHashMap<>();
    for (String f : fields) if (all.containsKey(f)) out.put(f, all.get(f));
    return out;
  }

  private static String value(Map<String, Object> filters, String key) {
    Object value = filters == null ? null : filters.get(key);
    return value == null || String.valueOf(value).isBlank() ? null : String.valueOf(value).trim();
  }
}
