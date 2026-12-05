package com.workbench.ai.application.tool;

/**
 * Agent 工具线程中的表单 session 归属上下文。
 *
 * <p>安全上下文不会自动跨线程池传播；ToolInvoker 在提交工具任务时显式绑定，
 * ParseFormFillTool 再从这里读取。任务结束必须清理，避免线程池复用时串用户。</p>
 */
public final class FormFillOwnerContext {

  private static final ThreadLocal<FormFillOwner> CURRENT = new ThreadLocal<>();

  private FormFillOwnerContext() {
  }

  public static FormFillOwner current() {
    return CURRENT.get();
  }

  static FormFillOwner bind(FormFillOwner owner) {
    FormFillOwner previous = CURRENT.get();
    if (owner == null) {
      CURRENT.remove();
    } else {
      CURRENT.set(owner);
    }
    return previous;
  }

  static void restore(FormFillOwner previous) {
    if (previous == null) {
      CURRENT.remove();
    } else {
      CURRENT.set(previous);
    }
  }
}
