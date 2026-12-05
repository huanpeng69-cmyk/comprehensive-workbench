package com.workbench.platform.ai;

import java.util.Set;

/** Agent 业务查询使用的可信范围快照；不接受模型提供的范围参数。 */
public record BusinessQueryScope(
    String username,
    Set<String> roles,
    Long companyId,
    Long projectId,
    boolean companyScope) {

  public BusinessQueryScope {
    roles = roles == null ? Set.of() : Set.copyOf(roles);
  }
}
