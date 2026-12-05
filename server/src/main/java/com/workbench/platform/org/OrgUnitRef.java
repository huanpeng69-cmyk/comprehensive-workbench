package com.workbench.platform.org;

/**
 * 组织单元的只读视图（id + 名称 + 所属单位 id + 所属租户 id）。
 *
 * <p>{@code companyId} 供写路径上溯「这条记录属于哪个单位」用（阶段 2 软隔离，ADR-M002）。
 * {@code tenantId} 同理供上溯「这条记录属于哪个租户」用（阶段 B，ADR-T001），本期种子数据
 * 据此把 {@code tenant_id} 一起写入，不强制查询过滤。</p>
 *
 * <p>刻意不暴露 {@code com.workbench.identity.domain.OrgUnit}：业务模块只能通过
 * {@link OrgQueryPort} 拿到本记录，从而保持「业务模块不得依赖 identity 仓储/实体」的模块边界
 * （见 {@code ModuleBoundaryTest}）。</p>
 */
public record OrgUnitRef(Long id, String name, Long companyId, Long tenantId) {
}
