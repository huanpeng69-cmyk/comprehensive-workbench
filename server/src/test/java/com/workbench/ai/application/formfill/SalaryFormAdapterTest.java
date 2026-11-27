package com.workbench.ai.application.formfill;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.workbench.salary.application.SalaryService;
import com.workbench.salary.domain.SalaryRecord;
import java.util.Map;
import org.junit.jupiter.api.Test;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;

/**
 * 工资代填接入点（ADR-M016 P1d，路 B）：字段映射 + 委托既有守卫落库，不绕过权限。
 */
class SalaryFormAdapterTest {

  private final SalaryService salaryService = mock(SalaryService.class);
  private final SalaryFormAdapter adapter = new SalaryFormAdapter(salaryService);

  @Test
  void bizTypeIsSalary() {
    assertEquals("salary", adapter.bizType());
  }

  @Test
  void fieldSpecsExposeNumericSalaryFields() {
    assertTrue(adapter.fieldSpecs().size() >= 30, "应覆盖工资数值字段");
    assertTrue(adapter.fieldSpecs().stream().anyMatch(s -> s.field().equals("dueTotal")));
    assertTrue(adapter.fieldSpecs().stream().anyMatch(s -> s.field().equals("netTotal")));
  }

  @Test
  void loadDelegatesToGuardedFindForUpdate() {
    SalaryRecord rec = SalaryRecord.builder().id("2024-01-张三").name("张三").build();
    when(salaryService.findForUpdate("2024-01-张三")).thenReturn(rec);
    assertEquals(rec, adapter.loadForWrite("2024-01-张三"));
    verify(salaryService).findForUpdate("2024-01-张三");
  }

  @Test
  void applyMapsFieldsAndDelegatesToServiceUpdate() {
    SalaryRecord base = SalaryRecord.builder().id("2024-01-张三").month("2024-01").name("张三").build();
    SalaryRecord saved = SalaryRecord.builder().id("2024-01-张三").month("2024-01").name("张三")
        .dueTotal("9500").netTotal("8000").build();
    when(salaryService.findForUpdate("2024-01-张三")).thenReturn(base);
    when(salaryService.updateRecord(eq("2024-01"), eq("2024-01-张三"), any(SalaryRecord.class)))
        .thenReturn(saved);

    Object result = adapter.applyValues("2024-01-张三", Map.of("dueTotal", "9500", "netTotal", "8000"));

    assertEquals(saved, result);
    // 校验写入的是合并后的基底：dueTotal/netTotal 被代填值覆盖。
    verify(salaryService)
        .updateRecord(eq("2024-01"), eq("2024-01-张三"),
            argThat(r -> "9500".equals(r.getDueTotal()) && "8000".equals(r.getNetTotal())));
  }

  /** 岗位工资相关字段必须在白名单内，否则模型产出的值会被 apply 忽略、AI 算完写不进去。 */
  @Test
  void postDaysAndPostSalaryAreWritable() {
    assertTrue(adapter.fieldSpecs().stream().anyMatch(s -> s.field().equals("postDays")),
        "岗位工日必须可写");
    assertTrue(adapter.fieldSpecs().stream().anyMatch(s -> s.field().equals("postSalary")),
        "岗位工资必须可写");
  }

  /** AI 算出的岗位工日/岗位工资要落到对应列，且未涉及的其他列保持原值（不能被清空）。 */
  @Test
  void applyMapsPostDaysAndPostSalaryWithoutWipingOtherFields() {
    SalaryRecord base = SalaryRecord.builder()
        .id("2026-11-张三").month("2026-11").name("张三")
        .bonus("500").pension("800")
        .build();
    when(salaryService.findForUpdate("2026-11-张三")).thenReturn(base);
    when(salaryService.updateRecord(eq("2026-11"), eq("2026-11-张三"), any(SalaryRecord.class)))
        .thenReturn(base);

    adapter.applyValues("2026-11-张三", Map.of("postDays", "19.75", "postSalary", "6240.50"));

    verify(salaryService).updateRecord(eq("2026-11"), eq("2026-11-张三"), argThat(r ->
        "19.75".equals(r.getPostDays())
            && "6240.50".equals(r.getPostSalary())
            && "500".equals(r.getBonus())
            && "800".equals(r.getPension())));
  }

  /** 未出现在 fields 里的字段一律不动：AI 只算岗位工资时，原来的公式/数值必须原样保留。 */
  @Test
  void applyLeavesUnmentionedFieldsUntouched() {
    SalaryRecord base = SalaryRecord.builder()
        .id("2026-11-张三").month("2026-11").name("张三")
        .dueTotal("=[岗位工资]+[奖金]")
        .build();
    when(salaryService.findForUpdate("2026-11-张三")).thenReturn(base);
    when(salaryService.updateRecord(eq("2026-11"), eq("2026-11-张三"), any(SalaryRecord.class)))
        .thenReturn(base);

    adapter.applyValues("2026-11-张三", Map.of("postSalary", "6240.50"));

    verify(salaryService).updateRecord(eq("2026-11"), eq("2026-11-张三"), argThat(r ->
        "=[岗位工资]+[奖金]".equals(r.getDueTotal())
            && "6240.50".equals(r.getPostSalary())));
  }

}
