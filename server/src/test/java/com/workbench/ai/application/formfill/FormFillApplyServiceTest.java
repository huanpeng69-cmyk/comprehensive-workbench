package com.workbench.ai.application.formfill;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.workbench.ai.application.tool.FormFillStore;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * 表单代填 apply 管道的四条底线（ADR-M016）。
 *
 * <p>sessionId 一次性（防重放）、未知 bizType 拒绝、bizId 缺失拒绝、视图权限拒绝时不落库、
 * 落库返回空结果回滚——锁死「AI 代填不能越权、不能重放、不能留下半填记录」。</p>
 */
class FormFillApplyServiceTest {

  private final FormFillStore store = new FormFillStore();
  private final FormAdapter adapter = mock(FormAdapter.class);
  private FormFillApplyService service;

  @BeforeEach
  void setUp() {
    when(adapter.bizType()).thenReturn("leave");
    when(adapter.fieldSpecs()).thenReturn(List.of());
    service = new FormFillApplyService(store, new FormAdapterRegistry(List.of(adapter)));
  }

  private static Map<String, Object> fields() {
    return Map.of("reason", "家中有事", "days", 2);
  }

  @Test
  void validApplyConsumesAndPersists() {
    store.put("sess-ok", fields());
    when(adapter.loadForWrite("1")).thenReturn("leave:1");
    when(adapter.applyValues(eq("1"), any())).thenReturn("applied-leave");

    Object result = service.apply("sess-ok", "leave", "1");

    assertEquals("applied-leave", result);
    // 一次性消费：二次 apply 同一 id 必须失败（防重放）。
    assertThrows(IllegalArgumentException.class, () -> service.apply("sess-ok", "leave", "1"));
  }

  @Test
  void unknownSessionIdIsRejectedAndNeverPersists() {
    IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
        () -> service.apply("no-such-session", "leave", "1"));

    assertTrue(ex.getMessage().contains("不存在"), "实际：" + ex.getMessage());
    verify(adapter, never()).loadForWrite(any());
    verify(adapter, never()).applyValues(any(), any());
  }

  @Test
  void blankSessionIdIsRejected() {
    assertThrows(IllegalArgumentException.class, () -> service.apply("  ", "leave", "1"));
    verify(adapter, never()).loadForWrite(any());
  }

  @Test
  void unknownBizTypeIsRejected() {
    store.put("sess-biz", fields());
    assertThrows(IllegalArgumentException.class, () -> service.apply("sess-biz", "salary", "1"));
    verify(adapter, never()).applyValues(any(), any());
  }

  @Test
  void nullBizIdIsRejected() {
    store.put("sess-id", fields());
    assertThrows(IllegalArgumentException.class, () -> service.apply("sess-id", "leave", null));
    verify(adapter, never()).loadForWrite(any());
  }

  @Test
  void viewPermissionDeniedStopsBeforePersist() {
    // loadForWrite 抛异常 = 无视图权限/记录不存在：不得落库。
    store.put("sess-deny", fields());
    when(adapter.loadForWrite("99")).thenThrow(new IllegalArgumentException("请假记录不存在：99"));

    assertThrows(IllegalArgumentException.class, () -> service.apply("sess-deny", "leave", "99"));
    verify(adapter, never()).applyValues(any(), any());
  }

  @Test
  void nullApplyResultRollsBack() {
    store.put("sess-null", fields());
    when(adapter.loadForWrite("1")).thenReturn("leave:1");
    when(adapter.applyValues(any(), any())).thenReturn(null);

    assertThrows(IllegalStateException.class, () -> service.apply("sess-null", "leave", "1"));
  }
}