package com.workbench.ai.application.tool;

import com.workbench.security.CurrentUserHolder;

/**
 * 表单代填 session 的归属快照。
 *
 * <p>session 不能只靠不可猜的 id 保护：同一登录用户之外的账号即使拿到 id，也不应能消费它。
 * 归属快照在 Agent 主线程/工具线程建立，apply 请求再从当前认证上下文建立一份做比较。
 * companyId/projectId 是当前阶段现有数据范围的边界；未来租户 claim 接入后可继续扩展此快照，
 * 不改变 session 的一次性语义。</p>
 */
public record FormFillOwner(String username, Long companyId, Long projectId) {

  /** 从当前请求的认证上下文建立归属快照。 */
  public static FormFillOwner current() {
    return new FormFillOwner(
        CurrentUserHolder.currentUsername(),
        CurrentUserHolder.currentCompanyId(),
        CurrentUserHolder.currentProjectId());
  }

  /** 从 Agent 已在主线程取出的调用者身份建立归属快照。 */
  public static FormFillOwner fromCaller(ToolCaller caller) {
    if (caller == null) {
      return null;
    }
    return new FormFillOwner(caller.username(), caller.companyId(), caller.projectId());
  }

  /**
   * 比较 session 归属。null 归属只用于旧的直接单测/内部调用；生产 Agent 调用总会带归属。
   */
  public boolean matches(FormFillOwner current) {
    if (current == null) {
      return false;
    }
    return java.util.Objects.equals(username, current.username)
        && java.util.Objects.equals(companyId, current.companyId)
        && java.util.Objects.equals(projectId, current.projectId);
  }
}
