package com.workbench.ai.application.tool;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Component;

/**
 * 表单代填值的「会话级密文暂存」（ADR-M016）。
 *
 * <p>解析阶段只保存经过白名单校验的字段值；apply 阶段一次性消费。生产路径会把
 * session 绑定到用户名、单位和项目部，避免拿到 sessionId 的其他账号复用它。</p>
 */
@Component
public final class FormFillStore {

  /** 暂存值的最长存活时间：超过即视为废弃。 */
  static final long TTL_MS = 30 * 60 * 1000L;

  /** 单会话暂存条目上限：防止内存被挂起的解析结果撑爆。 */
  static final int MAX_ENTRIES = 200;

  private final Map<String, Entry> store = new ConcurrentHashMap<>();

  /** 兼容旧的直接单测/内部调用：不绑定归属。生产解析工具使用 owner-aware 重载。 */
  public void put(String sessionId, Map<String, Object> fields) {
    put(sessionId, fields, null);
  }

  /** 存一个带归属快照的解析结果。 */
  public void put(String sessionId, Map<String, Object> fields, FormFillOwner owner) {
    if (store.size() >= MAX_ENTRIES) {
      expireStale();
    }
    store.put(sessionId, new Entry(fields, owner, System.currentTimeMillis()));
  }

  /** 兼容旧的直接单测/内部调用：一次性消费但不校验归属。 */
  public Map<String, Object> consume(String sessionId) {
    Entry entry = take(sessionId);
    return entry == null ? null : entry.fields;
  }

  /** 取并删除，只有 session 创建者的归属快照才能消费。 */
  public Map<String, Object> consume(String sessionId, FormFillOwner owner) {
    Entry entry = store.get(sessionId);
    if (entry == null || entry.owner == null || !entry.owner.matches(owner)) {
      return null;
    }
    Entry removed = store.remove(sessionId, entry) ? entry : null;
    return removed == null ? null : removed.fields;
  }

  /** 读取归属，不消费 session；用于先验证目标记录再一次性消费。 */
  public FormFillOwner ownerOf(String sessionId) {
    Entry entry = store.get(sessionId);
    return entry == null ? null : entry.owner;
  }

  /** 读取当前 owner 的暂存字段，不消费 session；只供前端填入本地草稿。 */
  public Map<String, Object> preview(String sessionId, FormFillOwner owner) {
    Entry entry = store.get(sessionId);
    if (entry == null || entry.owner == null || !entry.owner.matches(owner)) {
      return null;
    }
    return entry.fields;
  }

  /** 只判断 session 是否存在，不消费也不暴露字段值。 */
  public boolean contains(String sessionId) {
    return sessionId != null && store.containsKey(sessionId);
  }

  private Entry take(String sessionId) {
    return sessionId == null ? null : store.remove(sessionId);
  }

  /** 清理过期条目（由 put 在触顶时调用）。 */
  void expireStale() {
    long now = System.currentTimeMillis();
    store.entrySet().removeIf(en -> now - en.getValue().createdAt > TTL_MS);
  }

  /** 内部条目的存活状态（包级可见，供测试断言 TTL）。 */
  static final class Entry {
    final Map<String, Object> fields;
    final FormFillOwner owner;
    final long createdAt;

    Entry(Map<String, Object> fields, FormFillOwner owner, long createdAt) {
      this.fields = fields;
      this.owner = owner;
      this.createdAt = createdAt;
    }
  }
}
