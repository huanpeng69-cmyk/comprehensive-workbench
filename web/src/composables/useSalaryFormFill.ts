import type { SalaryRecord } from '@/mock/types'
import { DUE_FORMULA, NET_FORMULA } from '@/mock/salaryOptions'
import { salaryVal, isFormula } from '@/utils/salary'
import { getStandard } from '@/utils/salaryGradeStandard'
import { useSalaryStore } from '@/stores/salary'

/**
 * 工资「按公式代填」（ADR-M016 P1d，路 B：前端算、后端存）。
 *
 * 读数据 → 公式执行（复用既有 evalFormula 引擎，不新造）→ 把算好的数字写回记录。
 * 数值由前端既有公式引擎算出（已被工资表与测试验证），服务端只负责
 * 「存取 + 字段白名单 + 数据范围守卫」，不信任模型做算术。
 *
 * @param dueFormulaOverride  人设里写的应领公式（可选，缺省用记录内公式或 DUE_FORMULA）
 * @param netFormulaOverride  人设里写的实领公式（可选，缺省用记录内公式或 NET_FORMULA）
 */
export function useSalaryFormFill(dueFormulaOverride?: string, netFormulaOverride?: string) {
  const store = useSalaryStore()

  /** 读数据 + 公式执行：算出该记录本期的应领 / 实领。 */
  function compute(rec: SalaryRecord): { dueTotal: number; netTotal: number } {
    const standard = getStandard(rec.salaryGrade)
    const ctx = { grade: rec.salaryGrade, standard }
    // 优先用「人设公式」，其次记录内已有公式，最后默认公式。
    const dueFormula = dueFormulaOverride?.trim() || (isFormula(rec.dueTotal) ? String(rec.dueTotal) : DUE_FORMULA)
    const netFormula = netFormulaOverride?.trim() || (isFormula(rec.netTotal) ? String(rec.netTotal) : NET_FORMULA)
    // salaryVal 需要「被求值的字段」是公式；这里把公式临时挂到记录上求值（不改原对象）。
    const dueProbe: SalaryRecord = { ...rec, dueTotal: dueFormula }
    const netProbe: SalaryRecord = { ...rec, netTotal: netFormula }
    return { dueTotal: salaryVal(dueProbe, 'dueTotal', 0, ctx), netTotal: salaryVal(netProbe, 'netTotal', 0, ctx) }
  }

  /** 公式执行 + 填表：把算好的数字写回 dueTotal/netTotal 并落库。 */
  async function fillByFormula(month: string, rec: SalaryRecord): Promise<{ dueTotal: number; netTotal: number }> {
    const v = compute(rec)
    const next: SalaryRecord = { ...rec, dueTotal: String(v.dueTotal), netTotal: String(v.netTotal) }
    await store.updateRecord(month, next)
    return v
  }

  return { compute, fillByFormula }
}