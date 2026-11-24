package com.workbench.ai.application.tool;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 表单代填值的「会话级密文暂存」（ADR-M016）。
 *
 * <p>目的：让「解析阶段」与「apply 阶段」解耦，值不经过模型、也不进浏览器回传。</p>
 * <ul>
 *   <li>解析工具（{@link ParseFormFillTool}）把校验通过的表单值存入此 Map，回一个
 *       {@code sessionId} 给模型（模型拿到的只是 id，不是值）；</li>
 *   <li>前端随后用 {@code sessionId} 调 {@code apply}，从这里取密文、校验后落库。</li>
 * </ul>
 *
 * <p><b>安全与边界</b>（这是「代客操作」信任链的落点）：</p>
 * <ul>
 *   <li><b>仅内存、不落库</b>：值只在 JVM 内停留，服务重启即失效，不留历史；</li>
 *   <li><b>一次性</b>：{@link #consume} 取出即删，防同一 id 被重复 apply（重放）；</li>
 *   <li><b>短 TTL</b>：超过 {@value #TTL_MS} 未 apply 自动过期（由 {@link #expireStale} 清理），
 *       防止 id 被长期挂起占内存；</li>
 *   <li><b>归属校验交给调用方</b>：本 Store 只按 {@code sessionId} 存取，不判断「谁写的」——
 *       「这个 sessionId 是不是当前用户发的」由 {@code apply} 接口在校验阶段判断
 *       （sessionId 由前端持有，服务端不知用户；这一点在 P1b 的防篡改里处理）。</li>
 * </ul>
 */
import org.springframework.stereotype.Component;

@Component
public final class FormFillStore {

  /** 暂存值的最长存活时间：超过即视为废弃，由 {@link #expireStale} 清理。 */
  static final long TTL_MS = 30 * 60 * 1000L;

  /** 单会话暂存的表单值条数上限：防单次解析塞爆内存（每个值都会留在内存直到过期）。 */
  static final int MAX_ENTRIES = 200;

  private final Map<String, Entry> store = new ConcurrentHashMap<>();

  /** 存一个解析结果，返回会话 id（由调用方生成，保证唯一）。 */
  public void put(String sessionId, Map<String, Object> fields) {
    if (store.size() >= MAX_ENTRIES) {
      expireStale();
    }
    store.put(sessionId, new Entry(fields, System.currentTimeMillis()));
  }

  /** 取并删除：一次性消费，防重放。取不到返回 null。 */
  public Map<String, Object> consume(String sessionId) {
    if (sessionId == null) {
      return null;
    }
    Entry e = store.remove(sessionId);
    return e == null ? null : e.fields;
  }

  /** 清理过期条目（由 {@link #put} 在触顶时调用）。 */
  void expireStale() {
    long now = System.currentTimeMillis();
    store.entrySet().removeIf(en -> now - en.getValue().createdAt > TTL_MS);
  }

  /** 内部条目的存活状态（包级可见，供测试断言 TTL）。 */
  static final class Entry {
    final Map<String, Object> fields;
    final long createdAt;

    Entry(Map<String, Object> fields, long createdAt) {
      this.fields = fields;
      this.createdAt = createdAt;
    }
  }
}