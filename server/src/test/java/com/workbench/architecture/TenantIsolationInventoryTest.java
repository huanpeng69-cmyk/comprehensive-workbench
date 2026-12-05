package com.workbench.architecture;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import jakarta.persistence.Entity;
import java.util.HashSet;
import java.util.Set;
import java.util.TreeSet;
import org.junit.jupiter.api.Test;

/**
 * 多租户阶段 B 基线（docs/decisions/2026-11-23-saas-multi-tenant.md ADR-T001/T002）：
 * 实体隔离分类清单。
 *
 * <p>每个 JPA 实体必须且只能落在两类之一：</p>
 * <ul>
 *   <li>{@link #ISOLATED}：带 {@code tenantId} 字段（V23 迁移已把 13 张表收紧为 NOT NULL，
 *       业务写路径经 {@code WriteOwnershipResolver.requireTenantId} 或等价的组织上溯写入）；</li>
 *   <li>{@link #GLOBAL}：刻意共享、没有租户维度。每条都写明商业化后的去向（ADR-T005），
 *       阶段 C 完成后这张表只应剩平台级实体。</li>
 * </ul>
 *
 * <p>作用：<b>新加实体却没决定隔离口径 → 立刻变红</b>；给全局实体偷偷加了 tenantId、
 * 或删了隔离实体的 tenantId → 也变红。阶段 C/D 开启强制隔离（Hibernate {@code @TenantId}
 * 过滤 + PostgreSQL RLS）时，这张清单就是要逐条收紧的范围。</p>
 */
class TenantIsolationInventoryTest {

  private static final String SCOPE_FIELD = "tenantId";

  /** 已按租户隔离的实体（类简单名），V23 迁移里对应的 13 张表。 */
  private static final Set<String> ISOLATED = Set.of(
      "OrgUnit", "User", "Employee", "Leave", "Condolence", "ProcessInstance",
      "SalaryMonth", "SalaryRecord", "PerfRecord", "Notice", "PartyFee",
      "FileAttachment", "UserMemory");

  /** 当前全局共享的实体，注释为商业化后的去向（ADR-T005）。 */
  private static final Set<String> GLOBAL = Set.of(
      "Permission",                // 保持全局：权限点由产品定义
      "Role",                      // → 模板角色（全局）+ 租户副本
      "ProcessDefinition",         // → 流程模板 + 租户副本
      "ProcessDefinitionVersion",  // 随 ProcessDefinition
      "ProcessNode",               // 随 ProcessDefinition
      "Task",                      // → 租户化：随 ProcessInstance 归属
      "SalaryConfig",              // → (tenant_id, company_id) 两级配置
      "AiConfig",                  // → 平台默认 + 租户自带 key
      "AuditLog",                  // → 租户化 + RLS
      "CodeRule",                  // → 租户化：文号规则因客户而异
      "CodeSequence");             // 随 CodeRule

  private static final JavaClasses CLASSES = new ClassFileImporter()
      .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
      .importPackages("com.workbench");

  @Test
  void 每个实体都必须声明隔离口径() {
    Set<String> actualIsolated = new TreeSet<>();
    Set<String> actualGlobal = new TreeSet<>();
    for (JavaClass c : CLASSES) {
      if (!c.isAnnotatedWith(Entity.class)) {
        continue;
      }
      boolean scoped = c.getAllFields().stream().anyMatch(f -> f.getName().equals(SCOPE_FIELD));
      (scoped ? actualIsolated : actualGlobal).add(c.getSimpleName());
    }

    Set<String> unclassified = new TreeSet<>(actualIsolated);
    unclassified.addAll(actualGlobal);
    unclassified.removeAll(ISOLATED);
    unclassified.removeAll(GLOBAL);
    assertTrue(unclassified.isEmpty(),
        "新实体未声明隔离口径，请登记到 ISOLATED 或 GLOBAL 并写明理由：" + unclassified);

    assertEquals(new TreeSet<>(ISOLATED), actualIsolated,
        "ISOLATED 与实际带 " + SCOPE_FIELD + " 的实体不一致（漏加字段，或清单过期）");
    assertEquals(new TreeSet<>(GLOBAL), actualGlobal,
        "GLOBAL 与实际不带 " + SCOPE_FIELD + " 的实体不一致（全局实体被加了租户维度，或清单过期）");
  }

  @Test
  void 两张清单不得重叠() {
    Set<String> both = new HashSet<>(ISOLATED);
    both.retainAll(GLOBAL);
    assertTrue(both.isEmpty(), "同一实体不能既隔离又全局：" + both);
  }
}
