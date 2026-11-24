package com.workbench.notice.application;

import com.workbench.audit.application.AuditService;
import com.workbench.notice.domain.Notice;
import com.workbench.notice.repository.NoticeRepository;
import com.workbench.platform.datascope.DataScopeResolver;
import com.workbench.security.CurrentUserHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 通知公告的写路径（ADR-M016，P1b 为表单代填补的写能力）。
 *
 * <p>原 {@code NoticeController} 只有只读接口（首页聚合用）。本 Service 提供带数据范围守卫的
 * {@link #update}，供 {@code NoticeFormAdapter} 走既有守卫落库——不绕过任何权限校验。
 * 数据范围：只能操作本单位公告（companyId 由守卫判定），跨单位一律按「不存在」拒绝。</p>
 */
@Service
public class NoticeService {

  private final NoticeRepository noticeRepository;
  private final DataScopeResolver dataScopeResolver;
  private final AuditService auditService;

  public NoticeService(NoticeRepository noticeRepository, DataScopeResolver dataScopeResolver,
      AuditService auditService) {
    this.noticeRepository = noticeRepository;
    this.dataScopeResolver = dataScopeResolver;
    this.auditService = auditService;
  }

  /**
   * 按 id 取公告并做<b>本单位数据范围校验</b>（供 FormAdapter 做合并基底，不暴露给前端）。
   */
  public Notice findForUpdate(Long id) {
    Notice existing = noticeRepository.findById(id)
        .orElseThrow(() -> new IllegalArgumentException("公告不存在：" + id));
    assertCanModify(existing);
    return existing;
  }

  /**
   * 更新公告：仅本单位记录可改，跨单位按「不存在」拒绝（不暴露目标存在与否）。
   */
  @Transactional
  public Notice update(Long id, Notice patch) {
    Notice existing = noticeRepository.findById(id)
        .orElseThrow(() -> new IllegalArgumentException("公告不存在：" + id));
    assertCanModify(existing);
    if (patch.getTitle() != null) {
      existing.setTitle(patch.getTitle());
    }
    if (patch.getCategory() != null) {
      existing.setCategory(patch.getCategory());
    }
    if (patch.getScope() != null) {
      existing.setScope(patch.getScope());
    }
    if (patch.getContent() != null) {
      existing.setContent(patch.getContent());
    }
    if (patch.getUrgent() != null) {
      existing.setUrgent(patch.getUrgent());
    }
    Notice saved = noticeRepository.save(existing);
    auditService.log(CurrentUserHolder.currentUsername(), "NOTICE_UPDATE", "NOTICE",
        String.valueOf(saved.getId()), "修改公告：「" + saved.getTitle() + "」");
    return saved;
  }

  private void assertCanModify(Notice existing) {
    if (!dataScopeResolver.canAccessCompany(existing.getCompanyId())) {
      auditService.log(CurrentUserHolder.currentUsername(), "ACCESS_DENIED", "NOTICE",
          String.valueOf(existing.getId()), "尝试越权操作非本单位公告");
      throw new IllegalArgumentException("公告不存在或无权访问");
    }
  }
}