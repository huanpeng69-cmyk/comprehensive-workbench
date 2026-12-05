package com.workbench.notice.application;

import com.workbench.notice.domain.Notice;
import com.workbench.notice.repository.NoticeRepository;
import com.workbench.platform.ai.BusinessQueryPort;
import com.workbench.platform.ai.BusinessQueryScope;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;

/** 通知公告给 Agent 的单位范围只读查询适配器。 */
@Component
public class NoticeBusinessQueryPort implements BusinessQueryPort {

  private static final int MAX_ROWS = 50;
  private final NoticeRepository repository;

  public NoticeBusinessQueryPort(NoticeRepository repository) {
    this.repository = repository;
  }

  @Override
  public String resource() {
    return "notice";
  }

  @Override
  public List<Map<String, Object>> query(BusinessQueryScope scope,
      Map<String, Object> filters, List<String> fields, int limit) {
    String keyword = value(filters, "keyword");
    return repository.findByCompanyIdOrderByPublishedAtDesc(scope.companyId()).stream()
        .filter(n -> keyword == null || contains(n.getTitle(), keyword)
            || contains(n.getCategory(), keyword))
        .limit(Math.min(MAX_ROWS, limit))
        .map(n -> select(n, fields))
        .toList();
  }

  private static Map<String, Object> select(Notice n, List<String> fields) {
    Map<String, Object> all = new LinkedHashMap<>();
    all.put("id", n.getId());
    all.put("title", n.getTitle());
    all.put("category", n.getCategory());
    all.put("scope", n.getScope());
    all.put("publishedAt", n.getPublishedAt());
    all.put("urgent", n.getUrgent());
    String content = n.getContent();
    all.put("content", content == null ? null : content.substring(0, Math.min(2000, content.length())));
    Map<String, Object> out = new LinkedHashMap<>();
    for (String field : fields) {
      if (all.containsKey(field)) {
        out.put(field, all.get(field));
      }
    }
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
