package com.workbench.ai.application.tool;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.workbench.hr.domain.Employee;
import com.workbench.hr.repository.EmployeeRepository;
import com.workbench.condolence.domain.Condolence;
import com.workbench.condolence.repository.CondolenceRepository;
import com.workbench.notice.domain.Notice;
import com.workbench.notice.repository.NoticeRepository;
import com.workbench.party.domain.PartyFee;
import com.workbench.party.repository.PartyFeeRepository;
import com.workbench.workflow.domain.ProcessInstance;
import com.workbench.workflow.domain.Task;
import com.workbench.workflow.repository.ProcessInstanceRepository;
import com.workbench.workflow.repository.TaskRepository;
import com.workbench.leave.domain.Leave;
import com.workbench.leave.repository.LeaveRepository;
import com.workbench.platform.datascope.DataScopeResolver;
import com.workbench.salary.domain.SalaryRecord;
import com.workbench.salary.repository.SalaryRecordRepository;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;

/**
 * Agent 的只读业务查询 facade。
 *
 * <p>工具线程不读 SecurityContext；调用者身份通过 ToolCaller 显式传入。本类只接受资源码、
 * 字段白名单和业务过滤条件，绝不接受 SQL、Repository 名称或模型指定的 company/project/tenant。
 * 查询实现把可信 company/project 范围拼在服务层之外，避免模型伪造范围扩大可见数据。</p>
 */
@Service
public class BusinessDataQueryService {
  private static final int MAX_ROWS = 50;
  private static final int MAX_TEXT = 12_000;
  private final EmployeeRepository employeeRepository;
  private final LeaveRepository leaveRepository;
  private final DataScopeResolver dataScopeResolver;
  private final SalaryRecordRepository salaryRecordRepository;
  private final CondolenceRepository condolenceRepository;
  private final PartyFeeRepository partyFeeRepository;
  private final NoticeRepository noticeRepository;
  private final TaskRepository taskRepository;
  private final ProcessInstanceRepository processInstanceRepository;
  private final ObjectMapper objectMapper;
  public BusinessDataQueryService(EmployeeRepository employeeRepository,
      LeaveRepository leaveRepository, SalaryRecordRepository salaryRecordRepository,
      CondolenceRepository condolenceRepository, PartyFeeRepository partyFeeRepository,
      NoticeRepository noticeRepository, TaskRepository taskRepository,
      ProcessInstanceRepository processInstanceRepository,
      DataScopeResolver dataScopeResolver, ObjectMapper objectMapper) {
    this.employeeRepository = employeeRepository;
    this.leaveRepository = leaveRepository;
    this.salaryRecordRepository = salaryRecordRepository;
    this.condolenceRepository = condolenceRepository;
    this.partyFeeRepository = partyFeeRepository;
    this.noticeRepository = noticeRepository;
    this.taskRepository = taskRepository;
    this.processInstanceRepository = processInstanceRepository;
    this.dataScopeResolver = dataScopeResolver;
    this.objectMapper = objectMapper;
  }

  /** 受控读取入口：返回给模型的是脱敏后的 JSON 摘要。 */
  public String query(String resource, Map<String, Object> filters,
      List<String> requestedFields, ToolCaller caller) {
    if (caller == null || caller.companyId() == null) {
      return "【无权限】当前登录态缺少单位范围，无法读取业务数据。";
    }
    String normalized = resource == null ? "" : resource.trim().toLowerCase();
    List<String> fields = normalizeFields(normalized, requestedFields);
    Map<String, Object> safeFilters = filters == null ? Map.of() : filters;
    List<Map<String, Object>> rows = switch (normalized) {
      case "employee" -> queryEmployees(safeFilters, fields, caller);
      case "leave" -> queryLeaves(safeFilters, fields, caller);
      case "salary" -> querySalary(safeFilters, fields, caller);
      case "condolence" -> queryCondolence(safeFilters, fields, caller);
      case "party_fee" -> queryPartyFee(safeFilters, fields, caller);
      case "notice" -> queryNotice(fields, caller);
      case "workflow" -> queryWorkflow(safeFilters, fields, caller);
      default -> throw new IllegalArgumentException("不支持的业务资源：" + resource
          + "（当前支持 employee / leave / salary / condolence / party_fee / notice / workflow）");
    };
    return toJson(Map.of("resource", normalized, "count", rows.size(), "rows", rows));
  }

  private List<Map<String, Object>> queryEmployees(Map<String, Object> filters,
      List<String> fields, ToolCaller caller) {
    List<Employee> records;
    if (caller.companyScope()) {
      records = employeeRepository.findAllByCompanyIdOrderBySeqAscIdAsc(caller.companyId());
    } else if (caller.projectId() != null) {
      records = employeeRepository.findByProjectIdOrderBySeqAscIdAsc(caller.projectId());
    } else {
      return List.of();
    }
    String keyword = stringFilter(filters, "keyword");
    return records.stream()
        .filter(e -> keyword == null || containsIgnoreCase(e.getName(), keyword)
            || containsIgnoreCase(e.getPosition(), keyword)
            || containsIgnoreCase(e.getProject(), keyword))
        .limit(MAX_ROWS)
        .map(e -> employeeRow(e, fields))
        .toList();
  }

  private List<Map<String, Object>> queryLeaves(Map<String, Object> filters,
      List<String> fields, ToolCaller caller) {
    List<Leave> records;
    if (caller.companyScope()) {
      records = leaveRepository.findByCompanyIdOrderByCreatedAtDesc(caller.companyId());
    } else if (caller.projectId() != null) {
      records = leaveRepository.findByProjectIdOrderByCreatedAtDesc(caller.projectId());
    } else {
      return List.of();
    }
    String status = stringFilter(filters, "status");
    String applicant = stringFilter(filters, "applicant");
    return records.stream()
        .filter(r -> status == null || status.equals(r.getStatus()))
        .filter(r -> applicant == null || applicant.equals(r.getApplicant()))
        .limit(MAX_ROWS)
        .map(r -> leaveRow(r, fields))
        .toList();
  }

  private List<Map<String, Object>> querySalary(Map<String, Object> filters,
      List<String> fields, ToolCaller caller) {
    if (!caller.companyScope() || !hasSalaryRole(caller)) {
      throw new IllegalStateException("工资数据仅限 HR、财务或系统管理员读取");
    }
    String month = stringFilter(filters, "month");
    if (month == null || !month.matches("\\d{4}-\\d{2}")) {
      throw new IllegalArgumentException("读取工资数据必须提供 month=YYYY-MM");
    }
    return salaryRecordRepository.findByCompanyIdAndMonthOrderBySeqAscIdAsc(caller.companyId(), month)
        .stream().limit(MAX_ROWS).map(r -> salaryRow(r, fields)).toList();
  }

  private static boolean hasSalaryRole(ToolCaller caller) {
    return caller.roles().stream().anyMatch(role -> role.equals("HR_ADMIN")
        || role.equals("FINANCE") || role.equals("SYSTEM_ADMIN"));
  }

  private List<Map<String, Object>> queryCondolence(Map<String, Object> filters,
      List<String> fields, ToolCaller caller) {
    List<Condolence> records = caller.companyScope()
        ? condolenceRepository.findByCompanyIdOrderByCreatedAtDesc(caller.companyId())
        : caller.projectId() == null ? List.of()
            : condolenceRepository.findByProjectIdOrderByCreatedAtDesc(caller.projectId());
    String status = stringFilter(filters, "status");
    return records.stream().filter(r -> status == null || status.equals(r.getStatus()))
        .limit(MAX_ROWS).map(r -> select(condolenceMap(r), fields)).toList();
  }

  private List<Map<String, Object>> queryPartyFee(Map<String, Object> filters,
      List<String> fields, ToolCaller caller) {
    if (!caller.companyScope() || !hasSalaryRole(caller)) {
      throw new IllegalStateException("党费数据仅限 HR、财务或系统管理员读取");
    }
    String quarter = stringFilter(filters, "quarter");
    List<PartyFee> records = quarter == null
        ? partyFeeRepository.findByCompanyIdOrderByIdAsc(caller.companyId())
        : partyFeeRepository.findByCompanyIdAndQuarterOrderByIdAsc(caller.companyId(), quarter);
    return records.stream().limit(MAX_ROWS).map(r -> select(partyFeeMap(r), fields)).toList();
  }

  private List<Map<String, Object>> queryNotice(List<String> fields, ToolCaller caller) {
    return noticeRepository.findByCompanyIdOrderByPublishedAtDesc(caller.companyId()).stream()
        .limit(MAX_ROWS).map(r -> select(noticeMap(r), fields)).toList();
  }

  private List<Map<String, Object>> queryWorkflow(Map<String, Object> filters,
      List<String> fields, ToolCaller caller) {
    String kind = stringFilter(filters, "kind");
    if ("instances".equals(kind)) {
      return processInstanceRepository
          .findByCompanyIdAndInitiatorOrderByCreatedAtDesc(caller.companyId(), caller.username())
          .stream().limit(MAX_ROWS).map(r -> select(instanceMap(r), fields)).toList();
    }
    return taskRepository.findMyTodos(caller.username(), caller.companyId()).stream()
        .limit(MAX_ROWS).map(r -> select(taskMap(r), fields)).toList();
  }

  private static Map<String, Object> condolenceMap(Condolence r) {
    Map<String, Object> m = new LinkedHashMap<>();
    m.put("id", r.getId()); m.put("applicant", r.getApplicant()); m.put("project", r.getProject());
    m.put("category", r.getCategory()); m.put("status", r.getStatus()); m.put("createdAt", r.getCreatedAt());
    m.put("amount", r.getAmount()); return m;
  }

  private static Map<String, Object> partyFeeMap(PartyFee r) {
    Map<String, Object> m = new LinkedHashMap<>();
    m.put("id", r.getId()); m.put("name", r.getName()); m.put("quarter", r.getQuarter());
    m.put("base1", r.getBase1()); m.put("fee1", r.getFee1()); m.put("base2", r.getBase2());
    m.put("fee2", r.getFee2()); m.put("base3", r.getBase3()); m.put("fee3", r.getFee3());
    m.put("total", r.getTotal()); return m;
  }

  private static Map<String, Object> noticeMap(Notice r) {
    Map<String, Object> m = new LinkedHashMap<>();
    m.put("id", r.getId()); m.put("title", r.getTitle()); m.put("category", r.getCategory());
    m.put("scope", r.getScope()); m.put("publishedAt", r.getPublishedAt()); m.put("urgent", r.getUrgent());
    String content = r.getContent();
    m.put("content", content == null ? null : content.substring(0, Math.min(content.length(), 2000)));
    return m;
  }

  private static Map<String, Object> taskMap(Task r) {
    Map<String, Object> m = new LinkedHashMap<>();
    m.put("taskId", r.getId()); m.put("instanceId", r.getInstanceId()); m.put("nodeName", r.getNodeName());
    m.put("assignee", r.getAssignee()); m.put("status", r.getStatus()); m.put("createdAt", r.getCreatedAt());
    return m;
  }

  private static Map<String, Object> instanceMap(ProcessInstance r) {
    Map<String, Object> m = new LinkedHashMap<>();
    m.put("id", r.getId()); m.put("bizType", r.getBizType()); m.put("bizId", r.getBizId());
    m.put("title", r.getTitle()); m.put("status", r.getStatus()); m.put("currentNodeSeq", r.getCurrentNodeSeq());
    m.put("createdAt", r.getCreatedAt()); m.put("finishedAt", r.getFinishedAt()); return m;
  }


  private static Map<String, Object> employeeRow(Employee e, List<String> fields) {
    Map<String, Object> all = new LinkedHashMap<>();
    all.put("id", e.getId());
    all.put("seq", e.getSeq());
    all.put("name", e.getName());
    all.put("gender", e.getGender());
    all.put("age", e.getAge());
    all.put("joinDate", e.getJoinDate());
    all.put("employmentType", e.getEmploymentType());
    all.put("education", e.getEducation());
    all.put("school", e.getSchool());
    all.put("major", e.getMajor());
    all.put("title", e.getTitle());
    all.put("political", e.getPolitical());
    all.put("position", e.getPosition());
    all.put("salaryGrade", e.getSalaryGrade());
    all.put("project", e.getProject());
    all.put("status", e.getStatus());
    all.put("certificates", e.getCertificates());
    all.put("contractRel", e.getContractRel());
    all.put("category", e.getCategory());
    return select(all, fields);
  }

  private static Map<String, Object> leaveRow(Leave r, List<String> fields) {
    Map<String, Object> all = new LinkedHashMap<>();
    all.put("id", r.getId());
    all.put("applicant", r.getApplicant());
    all.put("applicantName", r.getApplicantName());
    all.put("project", r.getProject());
    all.put("leaveType", r.getLeaveType());
    all.put("startDate", r.getStartDate());
    all.put("endDate", r.getEndDate());
    all.put("days", r.getDays());
    all.put("status", r.getStatus());
    all.put("createdAt", r.getCreatedAt());
    // reason 默认不在字段白名单中；只有后续明确开放才会返回。
    return select(all, fields);
  }

  private static Map<String, Object> salaryRow(SalaryRecord r, List<String> fields) {
    Map<String, Object> all = new LinkedHashMap<>();
    all.put("id", r.getId());
    all.put("month", r.getMonth());
    all.put("department", r.getDepartment());
    all.put("seq", r.getSeq());
    all.put("name", r.getName());
    all.put("salaryGrade", r.getSalaryGrade());
    all.put("postDays", r.getPostDays());
    all.put("postSalary", r.getPostSalary());
    all.put("titleAllowance", r.getTitleAllowance());
    all.put("overtime", r.getOvertime());
    all.put("bonus", r.getBonus());
    all.put("dueTotal", r.getDueTotal());
    all.put("netTotal", r.getNetTotal());
    return select(all, fields);
  }

  private static Map<String, Object> select(Map<String, Object> all, List<String> fields) {
    Map<String, Object> selected = new LinkedHashMap<>();
    for (String field : fields) {
      if (all.containsKey(field)) {
        selected.put(field, all.get(field));
      }
    }
    return selected;
  }

  private static List<String> normalizeFields(String resource, List<String> requested) {
    List<String> allowed = switch (resource) {
      case "employee" -> List.of("id", "seq", "name", "gender", "age", "joinDate",
          "employmentType", "education", "school", "major", "title", "political",
          "position", "salaryGrade", "project", "status", "certificates", "contractRel", "category");
      case "leave" -> List.of("id", "applicant", "applicantName", "project", "leaveType",
          "startDate", "endDate", "days", "status", "createdAt");
      case "salary" -> List.of("id", "month", "department", "seq", "name", "salaryGrade",
          "postDays", "postSalary", "titleAllowance", "overtime", "bonus", "dueTotal", "netTotal");
      case "condolence" -> List.of("id", "applicant", "project", "category", "status", "createdAt", "amount");
      case "party_fee" -> List.of("id", "name", "quarter", "base1", "fee1", "base2", "fee2", "base3", "fee3", "total");
      case "notice" -> List.of("id", "title", "category", "scope", "publishedAt", "urgent", "content");
      case "workflow" -> List.of("taskId", "instanceId", "nodeName", "assignee", "status", "createdAt",
          "id", "bizType", "bizId", "title", "currentNodeSeq", "finishedAt");
      default -> List.of();
    };
    if (requested == null || requested.isEmpty()) {
      return allowed;
    }
    return requested.stream().filter(allowed::contains).distinct().toList();
  }
  private static String stringFilter(Map<String, Object> filters, String key) {
    Object value = filters.get(key);
    if (value == null || String.valueOf(value).isBlank()) {
      return null;
    }
    return String.valueOf(value).trim();
  }

  private static boolean containsIgnoreCase(String value, String keyword) {
    return value != null && value.toLowerCase().contains(keyword.toLowerCase());
  }

  private String toJson(Object value) {
    try {
      String text = objectMapper.writeValueAsString(value);
      return text.length() <= MAX_TEXT ? text : text.substring(0, MAX_TEXT) + "…";
    } catch (JsonProcessingException ex) {
      return "【查询结果序列化失败】";
    }
  }
}
