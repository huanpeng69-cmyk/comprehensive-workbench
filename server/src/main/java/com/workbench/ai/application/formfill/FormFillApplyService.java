package com.workbench.ai.application.formfill;

import com.workbench.ai.application.tool.FormFillStore;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 表单代填的 apply 管道（ADR-M016）：把解析阶段暂存的值安全地落库。
 *
 * <p>前端拿到 {@code parse_form_fill} 工具返回的 {@code sessionId} 后调这里，流程：</p>
 * <ol>
 *   <li><b>取暂存</b>：{@link FormFillStore#consume} 一次性消费，防同 id 重放；</li>
 *   <li><b>定位接入点</b>：按 {@code bizType} 找 {@link FormAdapter}；</li>
 *   <li><b>视图权限 + 快照</b>：{@link FormAdapter#loadForWrite} 复用各业务 Service 守卫，
 *       无权限 / 不存在抛异常；</li>
 *   <li><b>落库</b>：{@link FormAdapter#applyValues} 走既有写路径；</li>
 *   <li><b>结构性回滚</b>：本方法标 {@code @Transactional}，与各 Service 的写事务传播 REQUIRED
 *       加入同一事务——落库抛异常时整体回滚，不会留下「半填」记录。</li>
 * </ol>
 */
@Service
public class FormFillApplyService {

  private final FormFillStore store;
  private final FormAdapterRegistry registry;

  public FormFillApplyService(FormFillStore store, FormAdapterRegistry registry) {
    this.store = store;
    this.registry = registry;
  }

  /**
   * 把一次解析暂存的值应用到目标业务记录。
   *
   * @param sessionId 解析阶段 {@code parse_form_fill} 返回的会话 id（一次性）
   * @param bizType   业务类型码（leave / notice / employee …）
   * @param bizId     目标业务记录 id
   * @return 落库后的结果（VO / 实体），供前端确认
   * @throws IllegalArgumentException sessionId 不存在/已消费、未知 bizType、bizId 无权限或不存在
   */
  @Transactional
  public Object apply(String sessionId, String bizType, String bizId) {
    if (sessionId == null || sessionId.isBlank()) {
      throw new IllegalArgumentException("sessionId 不能为空");
    }
    Map<String, Object> fields = store.consume(sessionId);
    if (fields == null) {
      throw new IllegalArgumentException(
          "本次填单的暂存值不存在或已消费（可能已过期或重复提交），请重新让智能体解析");
    }

    FormAdapter adapter = registry.get(bizType);
    if (adapter == null) {
      throw new IllegalArgumentException("未知的表单类型：" + bizType + "（已注册：" + registry.allBizTypes() + "）");
    }
    if (bizId == null || bizId.isBlank()) {
      throw new IllegalArgumentException("bizId 不能为空");
    }

    // 视图权限 + 结构性快照：无权限/不存在由 adapter 抛异常，事务回滚、不落库。
    // 返回值用于「落库前快照」，供实现层面做一致校验；管道自身靠事务保证原子性。
    adapter.loadForWrite(bizId);

    // 真正落库：走既有 Service 写路径，权限守卫在 Service 内完成。
    Object applied = adapter.applyValues(bizId, fields);
    if (applied == null) {
      throw new IllegalStateException("表单落库后返回了空结果，已回滚");
    }
    return applied;
  }
}