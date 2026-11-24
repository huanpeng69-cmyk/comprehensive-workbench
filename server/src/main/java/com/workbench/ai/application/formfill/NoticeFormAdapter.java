package com.workbench.ai.application.formfill;

import com.workbench.notice.application.NoticeService;
import com.workbench.notice.domain.Notice;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;

/**
 * 通知公告表单接入点（ADR-M016，P1b 第三个接入）。
 *
 * <p>复用 {@link NoticeService} 既有写路径：{@link NoticeService#update} 内部已做本单位
 * 数据范围守卫（跨单位按「不存在」拒绝）。本 Adapter 只做「字段映射 + 委托落库」。</p>
 */
@Component
public class NoticeFormAdapter implements FormAdapter {

  private final NoticeService noticeService;

  public NoticeFormAdapter(NoticeService noticeService) {
    this.noticeService = noticeService;
  }

  @Override
  public String bizType() {
    return "notice";
  }

  @Override
  public List<FieldSpec> fieldSpecs() {
    return List.of(
        new FieldSpec("title", "string", true, 200, "公告标题"),
        new FieldSpec("category", "string", false, 32, "公告分类"),
        new FieldSpec("scope", "string", false, 64, "可见范围"),
        new FieldSpec("urgent", "boolean", false, 1, "是否加急"),
        new FieldSpec("content", "string", false, 4000, "公告正文"));
  }

  @Override
  public Object loadForWrite(String bizId) {
    // 返回现有记录快照（已过本单位守卫），applyValues 用作合并基底。
    return noticeService.findForUpdate(Long.valueOf(bizId));
  }

  @Override
  public Object applyValues(String bizId, Map<String, Object> fields) {
    Notice base = noticeService.findForUpdate(Long.valueOf(bizId)); // 已过守卫
    Notice patch = new Notice();
    if (fields.containsKey("title")) {
      patch.setTitle(asString(fields.get("title")));
    }
    if (fields.containsKey("category")) {
      patch.setCategory(asString(fields.get("category")));
    }
    if (fields.containsKey("scope")) {
      patch.setScope(asString(fields.get("scope")));
    }
    if (fields.containsKey("urgent")) {
      Object v = fields.get("urgent");
      patch.setUrgent(v == null ? null : Boolean.valueOf(String.valueOf(v)));
    }
    if (fields.containsKey("content")) {
      patch.setContent(asString(fields.get("content")));
    }
    return noticeService.update(Long.valueOf(bizId), patch);
  }

  private static String asString(Object o) {
    return o == null ? null : String.valueOf(o);
  }
}