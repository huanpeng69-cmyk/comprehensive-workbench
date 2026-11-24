package com.workbench.ai.application.formfill;

import com.workbench.salary.application.SalaryService;
import com.workbench.salary.domain.SalaryRecord;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;

/**
 * 工资明细表单接入点（ADR-M016，P1d 工资代填；路 B = 前端算、后端存）。
 *
 * <p>recordId 约定为 {@code ${month}-${name}}（前端 salary 模块主键），故 bizId 用 String；
 * month 取 recordId 前 7 位。落库走 {@link SalaryService#updateRecord} 既有守卫
 * （assertCompanyScope + writeOwnershipResolver），不绕过任何权限。</p>
 *
 * <p>数值字段（NumLike）统一 varchar，可存「=公式」或数字。路 B 下前端用既有
 * {@code evalFormula} 把公式算成数字再交给 apply 落库；本 Adapter 只做「字段映射 + 委托落库」。</p>
 */
@Component
public class SalaryFormAdapter implements FormAdapter {

  /** 可填的工资数值字段（NumLike，均为字符串存储，允许数字或「=公式」）。 */
  private static final List<String> NUM_FIELDS = List.of(
      "postDays", "postSalary", "titleAllowance", "otDays", "overtime", "bonus", "makeUp",
      "seniority", "siteAllowance", "dueTotal", "pension", "unemployment", "medical",
      "housingFund", "annuity", "largeMedical", "otherDeduct", "childEdu", "continuingEdu",
      "housingLoan", "housingRent", "elderlyCare", "infantCare", "tax", "taxAdjust", "deduct",
      "netTotal", "monthPerf", "unionFee", "leaveDeduct");

  private final SalaryService salaryService;

  public SalaryFormAdapter(SalaryService salaryService) {
    this.salaryService = salaryService;
  }

  @Override
  public String bizType() {
    return "salary";
  }

  @Override
  public List<FieldSpec> fieldSpecs() {
    return NUM_FIELDS.stream()
        .map(f -> new FieldSpec(f, "string", false, 64, f))
        .toList();
  }

  @Override
  public Object loadForWrite(String bizId) {
    // 返回现有工资记录快照（已过数据范围守卫），applyValues 用作合并基底。
    return salaryService.findForUpdate(bizId);
  }

  @Override
  public Object applyValues(String bizId, Map<String, Object> fields) {
    SalaryRecord base = salaryService.findForUpdate(bizId); // 已过守卫，作合并基底
    applyField(base, fields, "postDays");
    applyField(base, fields, "postSalary");
    applyField(base, fields, "titleAllowance");
    applyField(base, fields, "otDays");
    applyField(base, fields, "overtime");
    applyField(base, fields, "bonus");
    applyField(base, fields, "makeUp");
    applyField(base, fields, "seniority");
    applyField(base, fields, "siteAllowance");
    applyField(base, fields, "dueTotal");
    applyField(base, fields, "pension");
    applyField(base, fields, "unemployment");
    applyField(base, fields, "medical");
    applyField(base, fields, "housingFund");
    applyField(base, fields, "annuity");
    applyField(base, fields, "largeMedical");
    applyField(base, fields, "otherDeduct");
    applyField(base, fields, "childEdu");
    applyField(base, fields, "continuingEdu");
    applyField(base, fields, "housingLoan");
    applyField(base, fields, "housingRent");
    applyField(base, fields, "elderlyCare");
    applyField(base, fields, "infantCare");
    applyField(base, fields, "tax");
    applyField(base, fields, "taxAdjust");
    applyField(base, fields, "deduct");
    applyField(base, fields, "netTotal");
    applyField(base, fields, "monthPerf");
    applyField(base, fields, "unionFee");
    applyField(base, fields, "leaveDeduct");
    String month = bizId.substring(0, 7);
    return salaryService.updateRecord(month, bizId, base);
  }

  private static void applyField(SalaryRecord r, Map<String, Object> fields, String key) {
    if (!fields.containsKey(key)) {
      return;
    }
    Object v = fields.get(key);
    String s = v == null ? null : String.valueOf(v);
    switch (key) {
      case "postDays" -> r.setPostDays(s);
      case "postSalary" -> r.setPostSalary(s);
      case "titleAllowance" -> r.setTitleAllowance(s);
      case "otDays" -> r.setOtDays(s);
      case "overtime" -> r.setOvertime(s);
      case "bonus" -> r.setBonus(s);
      case "makeUp" -> r.setMakeUp(s);
      case "seniority" -> r.setSeniority(s);
      case "siteAllowance" -> r.setSiteAllowance(s);
      case "dueTotal" -> r.setDueTotal(s);
      case "pension" -> r.setPension(s);
      case "unemployment" -> r.setUnemployment(s);
      case "medical" -> r.setMedical(s);
      case "housingFund" -> r.setHousingFund(s);
      case "annuity" -> r.setAnnuity(s);
      case "largeMedical" -> r.setLargeMedical(s);
      case "otherDeduct" -> r.setOtherDeduct(s);
      case "childEdu" -> r.setChildEdu(s);
      case "continuingEdu" -> r.setContinuingEdu(s);
      case "housingLoan" -> r.setHousingLoan(s);
      case "housingRent" -> r.setHousingRent(s);
      case "elderlyCare" -> r.setElderlyCare(s);
      case "infantCare" -> r.setInfantCare(s);
      case "tax" -> r.setTax(s);
      case "taxAdjust" -> r.setTaxAdjust(s);
      case "deduct" -> r.setDeduct(s);
      case "netTotal" -> r.setNetTotal(s);
      case "monthPerf" -> r.setMonthPerf(s);
      case "unionFee" -> r.setUnionFee(s);
      case "leaveDeduct" -> r.setLeaveDeduct(s);
      default -> {
        // 未知字段忽略（白名单外的值不会被写）
      }
    }
  }
}