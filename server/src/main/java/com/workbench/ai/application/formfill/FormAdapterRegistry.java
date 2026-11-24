package com.workbench.ai.application.formfill;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Component;

/**
 * 表单代填接入点的注册表（ADR-M016）。
 *
 * <p>Spring 会把所有 {@link FormAdapter} 实现（{@code @Component}）收集进来，按 bizType 建索引。
 * 新增一个可代填表单 = 新写一个 Adapter（{@code @Component}），容器自动注册，apply 管道不改。</p>
 */
@Component
public class FormAdapterRegistry {

  private final Map<String, FormAdapter> adapters = new ConcurrentHashMap<>();

  public FormAdapterRegistry(List<FormAdapter> formAdapters) {
    for (FormAdapter a : formAdapters) {
      adapters.put(a.bizType(), a);
    }
  }

  /** 按业务类型取接入点；不存在返回 null。 */
  public FormAdapter get(String bizType) {
    return adapters.get(bizType);
  }

  /** 全部已注册业务类型（供前端列出「哪些表单可代填」）。 */
  public List<String> allBizTypes() {
    return adapters.keySet().stream().sorted().toList();
  }
}