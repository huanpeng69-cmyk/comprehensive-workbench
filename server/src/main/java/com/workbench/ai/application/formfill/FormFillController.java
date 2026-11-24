package com.workbench.ai.application.formfill;

import com.workbench.common.Result;
import com.workbench.security.Permissions;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 表单代填的 apply 端点（ADR-M016）。
 *
 * <p>前端在 {@code parse_form_fill} 工具返回 {@code sessionId} 后，用该 id + 业务类型 + 目标记录 id
 * 调本端点落库。安全约束分层：</p>
 * <ul>
 *   <li>入口复用 {@code ai:agent:use} 权限（能发起 Agent 代填的用户才能 apply）；</li>
 *   <li>真正落库走各 {@link FormAdapter} → 各业务 Service 既有数据范围守卫（单位 + 项目部），
 *       无权限按「不存在」拒绝——不绕过任何守卫。</li>
 * </ul>
 */
@RestController
@RequestMapping("/api/ai/form-fill")
public class FormFillController {

  private final FormFillApplyService applyService;

  public FormFillController(FormFillApplyService applyService) {
    this.applyService = applyService;
  }

  /**
   * 把一次解析暂存的值应用到目标业务记录。
   *
   * @param request {sessionId, bizType, bizId}
   */
  @PreAuthorize(Permissions.HAS_AI_AGENT_USE)
  @PostMapping("/apply")
  public Result<Object> apply(@RequestBody ApplyRequest request) {
    Object applied = applyService.apply(request.sessionId(), request.bizType(), request.bizId());
    return Result.success(applied);
  }

  /** apply 请求体：sessionId（一次性）+ 业务类型 + 目标记录 id。 */
  public record ApplyRequest(String sessionId, String bizType, Long bizId) {
  }
}