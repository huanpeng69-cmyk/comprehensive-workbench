package com.workbench.ai.application.formfill;

import com.workbench.hr.application.EmployeeService;
import com.workbench.hr.domain.Employee;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;

/**
 * 人员花名册表单接入点（ADR-M016，P1b 第二个接入）。
 *
 * <p>{@code EmployeeService.update} 是全字段覆盖（copyEditableFields），因此
 * {@link #applyValues} 必须先经 {@link EmployeeService#findForUpdate} 拿现有记录
 * （已过 assertCanModify 数据范围守卫）做基底，再用代填值覆盖，最后调 update——
 * 否则未代填字段会被清空。</p>
 */
@Component
public class EmployeeFormAdapter implements FormAdapter {

  private final EmployeeService employeeService;

  public EmployeeFormAdapter(EmployeeService employeeService) {
    this.employeeService = employeeService;
  }

  @Override
  public String bizType() {
    return "employee";
  }

  @Override
  public List<FieldSpec> fieldSpecs() {
    return List.of(
        new FieldSpec("name", "string", true, 64, "姓名"),
        new FieldSpec("gender", "string", false, 8, "性别"),
        new FieldSpec("phone", "string", false, 20, "手机号"),
        new FieldSpec("id_card", "string", false, 32, "身份证号"),
        new FieldSpec("position", "string", false, 64, "岗位"),
        new FieldSpec("employment_type", "string", false, 16, "用工类型"));
  }

  @Override
  public Object loadForWrite(String bizId) {
    // 返回现有记录快照（已过数据范围守卫），applyValues 用作合并基底。
    return employeeService.findForUpdate(Long.valueOf(bizId));
  }

  @Override
  public Object applyValues(String bizId, Map<String, Object> fields) {
    Employee base = employeeService.findForUpdate(Long.valueOf(bizId)); // 已过守卫
    // 用代填值覆盖基底；未出现的字段保留原值（避免全字段覆盖清空）。
    if (fields.containsKey("name")) {
      base.setName(asString(fields.get("name")));
    }
    if (fields.containsKey("gender")) {
      base.setGender(asString(fields.get("gender")));
    }
    if (fields.containsKey("phone")) {
      base.setPhone(asString(fields.get("phone")));
    }
    if (fields.containsKey("id_card")) {
      base.setIdCard(asString(fields.get("id_card")));
    }
    if (fields.containsKey("position")) {
      base.setPosition(asString(fields.get("position")));
    }
    if (fields.containsKey("employment_type")) {
      base.setEmploymentType(asString(fields.get("employment_type")));
    }
    return employeeService.update(Long.valueOf(bizId), base);
  }

  private static String asString(Object o) {
    return o == null ? null : String.valueOf(o);
  }
}