package com.workbench.ai.application.tool;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.workbench.platform.ai.BusinessQueryPort;
import com.workbench.platform.ai.BusinessQueryScope;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** query_business_data 的范围、字段、敏感信息与模块边界回归。 */
class BusinessDataQueryServiceTest {

  private final BusinessQueryPort employee = mockPort("employee");
  private final BusinessQueryPort leave = mockPort("leave");
  private final BusinessQueryPort salary = mockPort("salary");
  private final BusinessQueryPort notice = mockPort("notice");
  private final BusinessQueryPort party = mockPort("party_fee");
  private final BusinessDataQueryService service = new BusinessDataQueryService(
      List.of(employee, leave, salary, notice, party), new ObjectMapper());

  @Test
  void employeeUsesTrustedScopeAndDoesNotExposeSensitiveFields() {
    when(employee.query(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any(),
        org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.anyInt()))
        .thenReturn(List.of(Map.of("name", "张三", "position", "工程师")));

    String result = service.query("employee", Map.of("companyId", 999L),
        List.of("name", "position", "idCard", "phone", "monthlyPay"),
        new ToolCaller("alice", java.util.Set.of("HR_ADMIN"), 7L, 10L, true));

    verify(employee).query(
        org.mockito.ArgumentMatchers.argThat(s -> s.companyId().equals(10L)),
        org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any(),
        org.mockito.ArgumentMatchers.eq(50));
    assertTrue(result.contains("张三"));
    assertTrue(!result.contains("idCard"));
    assertTrue(!result.contains("phone"));
    assertTrue(!result.contains("monthlyPay"));
  }

  @Test
  void projectQueryUsesTrustedProjectIdAndIgnoresModelScope() {
    when(employee.query(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any(),
        org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.anyInt()))
        .thenReturn(List.of());

    service.query("employee", Map.of("projectId", 999L), List.of("name"),
        new ToolCaller("alice", java.util.Set.of("PROJECT_MANAGER"), 7L, 10L, false));

    verify(employee).query(
        org.mockito.ArgumentMatchers.argThat(s -> s.projectId().equals(7L)),
        org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any(),
        org.mockito.ArgumentMatchers.eq(50));
  }

  @Test
  void leaveUsesSafeFieldsAndProjectScope() {
    when(leave.query(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any(),
        org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.anyInt()))
        .thenReturn(List.of(Map.of("leaveType", "事假", "status", "待审批")));

    String result = service.query("leave", Map.of(), List.of(),
        new ToolCaller("alice", java.util.Set.of("PROJECT_MANAGER"), 7L, 10L, false));

    verify(leave).query(org.mockito.ArgumentMatchers.argThat(s -> s.projectId().equals(7L)),
        org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.eq(50));
    assertTrue(result.contains("事假"));
  }

  @Test
  void salaryNeedsPrivilegedCompanyRoleAndMonth() {
    ToolCaller projectUser = new ToolCaller("alice", java.util.Set.of("PROJECT_MANAGER"), 7L, 10L, false);
    assertThrows(IllegalStateException.class,
        () -> service.query("salary", Map.of("month", "2026-01"), List.of("name"), projectUser));

    ToolCaller hr = new ToolCaller("alice", java.util.Set.of("HR_ADMIN"), null, 10L, true);
    assertThrows(IllegalArgumentException.class,
        () -> service.query("salary", Map.of(), List.of("name"), hr));
  }

  @Test
  void additionalResourcesAreAvailableThroughPortsAndPartyIsPrivileged() {
    when(notice.query(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any(),
        org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.anyInt()))
        .thenReturn(List.of(Map.of("title", "通知")));
    String noticeResult = service.query("notice", Map.of(), List.of("title", "companyId"),
        new ToolCaller("alice", java.util.Set.of("PROJECT_MANAGER"), 7L, 10L, false));
    assertTrue(noticeResult.contains("通知"));
    assertTrue(!noticeResult.contains("companyId"));

    assertThrows(IllegalStateException.class,
        () -> service.query("party_fee", Map.of(), List.of("total"),
            new ToolCaller("alice", java.util.Set.of("PROJECT_MANAGER"), 7L, 10L, false)));
  }

  private static BusinessQueryPort mockPort(String resource) {
    BusinessQueryPort port = mock(BusinessQueryPort.class);
    when(port.resource()).thenReturn(resource);
    return port;
  }
}
