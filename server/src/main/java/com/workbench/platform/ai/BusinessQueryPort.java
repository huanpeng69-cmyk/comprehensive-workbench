package com.workbench.platform.ai;

import java.util.List;
import java.util.Map;

/** 业务模块提供给 Agent 只读查询的中台端口。实现留在业务模块，AI 模块不直连仓储。 */
public interface BusinessQueryPort {

  String resource();

  List<Map<String, Object>> query(BusinessQueryScope scope,
      Map<String, Object> filters, List<String> fields, int limit);
}
