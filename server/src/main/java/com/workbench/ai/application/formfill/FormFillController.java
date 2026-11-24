package com.workbench.ai.application.formfill;

import com.workbench.common.Result;
import com.workbench.security.Permissions;
import java.io.IOException;
import java.util.List;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * 表单代填端点（ADR-M016）。
 *
 * <p>三类能力：</p>
 * <ul>
 *   <li>{@code POST /apply}：前端拿到 parse_form_fill 的 sessionId 后，用该 id + bizType + bizId 落库；
 *       真正写走各 {@link FormAdapter} → 各业务 Service 既有数据范围守卫，不绕过任何权限；</li>
 *   <li>{@code POST /extract}：上传 docx/xlsx/txt/pdf 等文档，提取正文供智能体当上下文读；只读、不落库；</li>
 *   <li>{@code GET /biz-types}：列出已注册的可代填表单类型，供前端渲染「哪些表单可 AI 代填」。</li>
 * </ul>
 *
 * <p>入口统一复用 {@code ai:agent:use} 权限（能发起 Agent 的用户才能代填/提取）。</p>
 */
@RestController
@RequestMapping("/api/ai/form-fill")
public class FormFillController {

  private final FormFillApplyService applyService;
  private final FormAdapterRegistry formAdapterRegistry;
  private final DocumentExtractService documentExtractService;

  public FormFillController(FormFillApplyService applyService, FormAdapterRegistry formAdapterRegistry,
      DocumentExtractService documentExtractService) {
    this.applyService = applyService;
    this.formAdapterRegistry = formAdapterRegistry;
    this.documentExtractService = documentExtractService;
  }

  /** 把一次解析暂存的值应用到目标业务记录。 */
  @PreAuthorize(Permissions.HAS_AI_AGENT_USE)
  @PostMapping("/apply")
  public Result<Object> apply(@RequestBody ApplyRequest request) {
    Object applied = applyService.apply(request.sessionId(), request.bizType(), request.bizId());
    return Result.success(applied);
  }

  /** 上传文档并提取正文（只读，不落库）。 */
  @PreAuthorize(Permissions.HAS_AI_AGENT_USE)
  @PostMapping("/extract")
  public Result<ExtractedDocument> extract(@RequestParam("file") MultipartFile file) {
    byte[] data;
    try {
      data = file.getBytes();
    } catch (IOException ex) {
      throw new IllegalArgumentException("读取上传文件失败：" + ex.getMessage(), ex);
    }
    String text = documentExtractService.extract(file.getOriginalFilename(), data);
    String ext = extensionOf(file.getOriginalFilename());
    ExtractedDocument doc = new ExtractedDocument(
        file.getOriginalFilename() == null ? "" : file.getOriginalFilename(),
        ext.isEmpty() ? "unknown" : ext,
        text,
        text.length());
    return Result.success(doc);
  }


  /** 列出某表单类型的可填字段白名单（供前端构造 user 消息时把 schema 带给模型）。 */
  @PreAuthorize(Permissions.HAS_AI_AGENT_USE)
  @GetMapping("/fields")
  public Result<List<FieldSpec>> fields(@RequestParam String bizType) {
    FormAdapter adapter = formAdapterRegistry.get(bizType);
    if (adapter == null) {
      return Result.fail("404", "未知表单类型：" + bizType);
    }
    return Result.success(adapter.fieldSpecs());
  }

  /** 列出已注册的可代填表单类型（供前端渲染「哪些表单可 AI 代填」）。 */
  @PreAuthorize(Permissions.HAS_AI_AGENT_USE)
  @GetMapping("/biz-types")
  public Result<List<String>> bizTypes() {
    return Result.success(formAdapterRegistry.allBizTypes());
  }

  private static String extensionOf(String fileName) {
    if (fileName == null) {
      return "";
    }
    int dot = fileName.lastIndexOf('.');
    if (dot < 0 || dot == fileName.length() - 1) {
      return "";
    }
    return fileName.substring(dot + 1).toLowerCase();
  }

  /** apply 请求体：sessionId（一次性）+ 业务类型 + 目标记录 id。 */
  public record ApplyRequest(String sessionId, String bizType, String bizId) {
  }

  /** 文档提取结果：原始文件名 + 格式 + 正文 + 字符数。 */
  public record ExtractedDocument(String fileName, String format, String text, int charCount) {
  }
}
