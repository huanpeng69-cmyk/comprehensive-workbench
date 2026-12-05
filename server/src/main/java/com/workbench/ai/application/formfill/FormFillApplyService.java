package com.workbench.ai.application.formfill;

import com.workbench.ai.application.tool.FormFillOwner;
import com.workbench.ai.application.tool.FormFillStore;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 表单代填的 apply 管道（ADR-M016）：把解析阶段暂存的值安全地落库。
 *
 * <p>目标记录的视图权限先于 session 消费校验；这样越权或不存在的目标不会烧掉本次
 * 解析结果。生产 Agent session 还会比较用户名、单位和项目部归属。</p>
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
   * @param bizType   业务类型码
   * @param bizId     目标业务记录 id
   * @return 落库后的结果
   */
  @Transactional
  public Object apply(String sessionId, String bizType, String bizId) {
    if (sessionId == null || sessionId.isBlank()) {
      throw new IllegalArgumentException("sessionId 不能为空");
    }
    FormAdapter adapter = registry.get(bizType);
    if (adapter == null) {
      throw new IllegalArgumentException(
          "未知的表单类型：" + bizType + "（已注册：" + registry.allBizTypes() + "）");
    }
    if (bizId == null || bizId.isBlank()) {
      throw new IllegalArgumentException("bizId 不能为空");
    }

    // session 不存在时直接拒绝，不触发业务 Service 查询；已存在再校验目标记录，最后一次性消费。
    if (!store.contains(sessionId)) {
      throw new IllegalArgumentException(
          "本次填单的暂存值不存在或已消费（可能已过期或重复提交），请重新让智能体解析");
    }
    adapter.loadForWrite(bizId);
    FormFillOwner owner = store.ownerOf(sessionId);
    Map<String, Object> fields = owner == null
        ? store.consume(sessionId)
        : store.consume(sessionId, FormFillOwner.current());
    if (fields == null) {
      throw new IllegalArgumentException(
          "本次填单的暂存值不存在、已消费或不属于当前用户，请重新让智能体解析");
    }

    // 真正落库：走既有 Service 写路径，权限守卫在 Service 内完成。
    Object applied = adapter.applyValues(bizId, fields);
    if (applied == null) {
      throw new IllegalStateException("表单落库后返回了空结果，已回滚");
    }
    return applied;
  }
}
