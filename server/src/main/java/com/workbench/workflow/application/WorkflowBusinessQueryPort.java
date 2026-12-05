package com.workbench.workflow.application;

import com.workbench.platform.ai.BusinessQueryPort;
import com.workbench.platform.ai.BusinessQueryScope;
import com.workbench.workflow.domain.ProcessInstance;
import com.workbench.workflow.domain.Task;
import com.workbench.workflow.repository.ProcessInstanceRepository;
import com.workbench.workflow.repository.TaskRepository;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;

/** 工作流给 Agent 的只读查询适配器：仅待办和本人发起流程。 */
@Component
public class WorkflowBusinessQueryPort implements BusinessQueryPort {

  private static final int MAX_ROWS = 50;
  private final TaskRepository taskRepository;
  private final ProcessInstanceRepository processInstanceRepository;

  public WorkflowBusinessQueryPort(TaskRepository taskRepository,
      ProcessInstanceRepository processInstanceRepository) {
    this.taskRepository = taskRepository;
    this.processInstanceRepository = processInstanceRepository;
  }

  @Override
  public String resource() { return "workflow"; }

  @Override
  public List<Map<String, Object>> query(BusinessQueryScope scope,
      Map<String, Object> filters, List<String> fields, int limit) {
    if ("instances".equals(value(filters, "kind"))) {
      return processInstanceRepository
          .findByCompanyIdAndInitiatorOrderByCreatedAtDesc(scope.companyId(), scope.username())
          .stream().limit(Math.min(MAX_ROWS, limit)).map(r -> selectInstance(r, fields)).toList();
    }
    return taskRepository.findMyTodos(scope.username(), scope.companyId()).stream()
        .limit(Math.min(MAX_ROWS, limit)).map(r -> selectTask(r, fields)).toList();
  }

  private static Map<String, Object> selectTask(Task r, List<String> fields) {
    Map<String, Object> all = new LinkedHashMap<>();
    all.put("taskId", r.getId()); all.put("instanceId", r.getInstanceId());
    all.put("nodeName", r.getNodeName()); all.put("assignee", r.getAssignee());
    all.put("status", r.getStatus()); all.put("createdAt", r.getCreatedAt());
    return select(all, fields);
  }

  private static Map<String, Object> selectInstance(ProcessInstance r, List<String> fields) {
    Map<String, Object> all = new LinkedHashMap<>();
    all.put("id", r.getId()); all.put("bizType", r.getBizType()); all.put("bizId", r.getBizId());
    all.put("title", r.getTitle()); all.put("status", r.getStatus());
    all.put("currentNodeSeq", r.getCurrentNodeSeq()); all.put("createdAt", r.getCreatedAt());
    all.put("finishedAt", r.getFinishedAt());
    return select(all, fields);
  }

  private static Map<String, Object> select(Map<String, Object> all, List<String> fields) {
    Map<String, Object> out = new LinkedHashMap<>();
    for (String f : fields) if (all.containsKey(f)) out.put(f, all.get(f));
    return out;
  }

  private static String value(Map<String, Object> filters, String key) {
    Object value = filters == null ? null : filters.get(key);
    return value == null || String.valueOf(value).isBlank() ? null : String.valueOf(value).trim();
  }
}
