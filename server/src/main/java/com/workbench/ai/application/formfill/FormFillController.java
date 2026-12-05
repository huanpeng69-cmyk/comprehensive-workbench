package com.workbench.ai.application.formfill;

import com.workbench.ai.application.tool.FormFillOwner;
import com.workbench.ai.application.tool.FormFillStore;
import com.workbench.common.Result;
import com.workbench.security.CurrentUserHolder;
import com.workbench.security.Permissions;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/** 表单代填端点：apply、preview、文档提取和字段元数据。 */
@RestController
@RequestMapping("/api/ai/form-fill")
public class FormFillController {

  private final FormFillApplyService applyService;
  private final FormAdapterRegistry formAdapterRegistry;
  private final DocumentExtractService documentExtractService;
  private final FormFillStore formFillStore;

  public FormFillController(FormFillApplyService applyService, FormAdapterRegistry formAdapterRegistry,
      DocumentExtractService documentExtractService, FormFillStore formFillStore) {
    this.applyService = applyService;
    this.formAdapterRegistry = formAdapterRegistry;
    this.documentExtractService = documentExtractService;
    this.formFillStore = formFillStore;
  }

  /** 把一次解析暂存的值应用到目标业务记录。 */
  @PreAuthorize(Permissions.HAS_AI_AGENT_USE)
  @PostMapping("/apply")
  public Result<Object> apply(@RequestBody ApplyRequest request) {
    Object applied = applyService.apply(request.sessionId(), request.bizType(), request.bizId());
    return Result.success(applied);
  }

  /**
   * 读取当前用户自己创建的暂存字段，不消费 session；前端用于填入本地草稿。
   * 该接口不返回目标业务记录，也不允许跨用户查看字段值。
   */
  @PreAuthorize(Permissions.HAS_AI_AGENT_USE)
  @PostMapping("/preview")
  public Result<Map<String, Object>> preview(@RequestBody PreviewRequest request) {
    Map<String, Object> fields = formFillStore.preview(request.sessionId(), FormFillOwner.current());
    if (fields == null) {
      throw new IllegalArgumentException("暂存值不存在、已消费或不属于当前用户");
    }
    return Result.success(fields);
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

  /** 某表单类型的可填字段白名单。 */
  @PreAuthorize(Permissions.HAS_AI_AGENT_USE)
  @GetMapping("/fields")
  public Result<List<FieldSpec>> fields(@RequestParam String bizType) {
    FormAdapter adapter = formAdapterRegistry.get(bizType);
    if (adapter == null) {
      return Result.fail("404", "未知表单类型：" + bizType);
    }
    return Result.success(adapter.fieldSpecs());
  }

  /** 已注册的可代填表单类型。 */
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

  public record ApplyRequest(String sessionId, String bizType, String bizId) {
  }

  public record PreviewRequest(String sessionId) {
  }

  public record ExtractedDocument(String fileName, String format, String text, int charCount) {
  }
}
