package com.workbench.ai.application.tool;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.workbench.hr.domain.Employee;
import com.workbench.hr.repository.EmployeeRepository;
import com.workbench.leave.domain.Leave;
import com.workbench.leave.repository.LeaveRepository;
import com.workbench.platform.datascope.DataScopeResolver;
import com.workbench.salary.repository.SalaryRecordRepository;
import java.util.List;
import com.workbench.condolence.repository.CondolenceRepository;
import com.workbench.notice.repository.NoticeRepository;
import com.workbench.party.repository.PartyFeeRepository;
import com.workbench.workflow.repository.ProcessInstanceRepository;
import com.workbench.workflow.repository.TaskRepository;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

/** query_business_data 的范围、字段和敏感信息回归。 */
class BusinessDataQueryServiceTest {

  private final EmployeeRepository employees = Mockito.mock(EmployeeRepository.class);
  private final LeaveRepository leaves = Mockito.mock(LeaveRepository.class);
  private final SalaryRecordRepository salaries = Mockito.mock(SalaryRecordRepository.class);
  private final DataScopeResolver scope = Mockito.mock(DataScopeResolver.class);
  private final CondolenceRepository condolence = Mockito.mock(CondolenceRepository.class);
  private final PartyFeeRepository partyFees = Mockito.mock(PartyFeeRepository.class);
  private final NoticeRepository notices = Mockito.mock(NoticeRepository.class);
  private final TaskRepository tasks = Mockito.mock(TaskRepository.class);
  private final ProcessInstanceRepository instances = Mockito.mock(ProcessInstanceRepository.class);
  private final BusinessDataQueryService service = new BusinessDataQueryService(
      employees, leaves, salaries, condolence, partyFees, notices, tasks, instances, scope,
      new ObjectMapper());

  @Test
  void employeeUsesCompanySnapshotAndDoesNotExposeSensitiveFields() {
    Employee row = Employee.builder()
        .id(1L).seq(1).name("张三").position("工程师")
        .idCard("110101199001010011").phone("13800000000").build();
    when(employees.findAllByCompanyIdOrderBySeqAscIdAsc(10L)).thenReturn(List.of(row));

    String result = service.query("employee", Map.of("companyId", 999L),
        List.of("id", "name", "position", "idCard", "phone", "monthlyPay"),
        new ToolCaller("alice", java.util.Set.of("HR_ADMIN"), 7L, 10L, true));

    verify(employees).findAllByCompanyIdOrderBySeqAscIdAsc(10L);
    assertTrue(result.contains("张三"));
    assertTrue(!result.contains("110101199001010011"));
    assertTrue(!result.contains("13800000000"));
    assertTrue(!result.contains("monthlyPay"));
  }

  @Test
  void projectEmployeeQueryUsesTrustedProjectIdAndIgnoresModelScope() {
    when(employees.findByProjectIdOrderBySeqAscIdAsc(7L)).thenReturn(List.of());

    service.query("employee", Map.of("projectId", 999L), List.of("name"),
        new ToolCaller("alice", java.util.Set.of("PROJECT_MANAGER"), 7L, 10L, false));

    verify(employees).findByProjectIdOrderBySeqAscIdAsc(7L);
  }

  @Test
  void leaveDefaultsToSafeFieldsAndUsesProjectScope() {
    Leave row = Leave.builder().id(3L).applicant("alice").applicantName("张三")
        .leaveType("事假").startDate("2026-01-01").endDate("2026-01-02")
        .days(2).reason("私人原因").status("待审批").build();
    when(leaves.findByProjectIdOrderByCreatedAtDesc(7L)).thenReturn(List.of(row));

    String result = service.query("leave", Map.of(), List.of(),
        new ToolCaller("alice", java.util.Set.of("PROJECT_MANAGER"), 7L, 10L, false));

    verify(leaves).findByProjectIdOrderByCreatedAtDesc(7L);
    assertTrue(result.contains("事假"));
    assertTrue(!result.contains("私人原因"), "请假事由默认不得进入通用 Agent 上下文");
  }

  @Test
  void salaryRequiresPrivilegedCompanyRoleAndMonth() {
    ToolCaller projectUser = new ToolCaller("alice", java.util.Set.of("PROJECT_MANAGER"), 7L, 10L, false);
    assertThrows(IllegalStateException.class,
        () -> service.query("salary", Map.of("month", "2026-01"), List.of("name"), projectUser));

    ToolCaller hr = new ToolCaller("alice", java.util.Set.of("HR_ADMIN"), null, 10L, true);
    assertThrows(IllegalArgumentException.class,
        () -> service.query("salary", Map.of(), List.of("name"), hr));
  }

  @Test
  void additionalResourcesAreRepresentedWithoutPrivateWorkflowOrOpinionFields() {
    String notice = service.query("notice", Map.of(), List.of("title", "content", "companyId"),
        new ToolCaller("alice", java.util.Set.of("PROJECT_MANAGER"), 7L, 10L, false));
    assertTrue(!notice.contains("companyId"));

    assertThrows(IllegalStateException.class,
        () -> service.query("party_fee", Map.of(), List.of("total"),
            new ToolCaller("alice", java.util.Set.of("PROJECT_MANAGER"), 7L, 10L, false)));
  }
}
