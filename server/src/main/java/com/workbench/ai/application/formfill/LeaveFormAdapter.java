package com.workbench.ai.application.formfill;

import com.workbench.leave.application.LeaveService;
import com.workbench.leave.application.dto.LeaveVo;
import com.workbench.leave.domain.Leave;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;

/**
 * 请假单表单接入点（ADR-M016，P1b 第一个端到端示例）。
 *
 * <p>复用 {@link LeaveService} 既有写路径：{@link LeaveService#update} 内部已做
 * {@code assertCanModify}（单位 + 项目部两级数据范围守卫），且仅待审批状态可改。
 * 因此本 Adapter 不重复校验，只做「字段映射 + 委托落库」——这是避免给 Agent 开
 * 绕过权限旁路的关键。</p>
 */
@Component
public class LeaveFormAdapter implements FormAdapter {

  private final LeaveService leaveService;

  public LeaveFormAdapter(LeaveService leaveService) {
    this.leaveService = leaveService;
  }

  @Override
  public String bizType() {
    return "leave";
  }

  @Override
  public List<FieldSpec> fieldSpecs() {
    return List.of(
        new FieldSpec("leave_type", "string", true, 16, "请假类型"),
        new FieldSpec("start_date", "string", true, 20, "开始日期"),
        new FieldSpec("end_date", "string", true, 20, "结束日期"),
        new FieldSpec("reason", "string", false, 255, "请假事由"));
  }

  @Override
  public Object loadForWrite(String bizId) {
    // LeaveService 没有单独的 findById 暴露；update 内部取记录并校验。
    // 这里无法直接拿记录做快照，改为依赖 update 的 assertCanModify 守卫 + 事务回滚。
    // 返回一个占位快照（bizId 作为一致性标记），无权限时 update 会抛异常。
    return "leave:" + bizId;
  }

  @Override
  public Object applyValues(String bizId, Map<String, Object> fields) {
    // 用 fieldSpecs 映射：构造一条「待更新的请假」，只含可填字段。
    // LeaveService.update 只覆盖 leaveType/startDate/endDate/days/reason，
    // 其余字段（applicant/companyId 等）不受影响。
    Leave patch = new Leave();
    patch.setLeaveType(asString(fields.get("leave_type")));
    patch.setStartDate(asString(fields.get("start_date")));
    patch.setEndDate(asString(fields.get("end_date")));
    patch.setReason(asString(fields.get("reason")));
    // days 由 LeaveService 按日期自动算；不直接填，避免与日期不一致。
    LeaveVo vo = leaveService.update(Long.valueOf(bizId), patch);
    return vo;
  }

  private static String asString(Object o) {
    return o == null ? null : String.valueOf(o);
  }
}