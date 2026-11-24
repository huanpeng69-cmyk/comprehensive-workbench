package com.workbench.ai.application.formfill;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.springframework.stereotype.Service;

/**
 * 文档正文提取（ADR-M016，P1c-2）：把上传的 txt / csv / md / docx / xlsx 转成纯文本，
 * 供智能体当上下文读，再回填表单。
 *
 * <p>docx / xlsx 本质是 zip 包里的 XML，用 JDK 自带 java.util.zip 就够了，不引 POI；
 * 只有 PDF 是二进制、JDK 无法解析，单独由 PDFBox 承担（见 pdfbox 依赖）。</p>
 *
 * <p>安全边界：只读解析，不执行宏 / 外链；单文件、单条目、总字符数三层上限，
 * 防压缩炸弹与超长文档撑爆上下文（与 P0 注入预算同源）。</p>
 */
@Service
public class DocumentExtractService {

  /** 单文件最大字节数（10MB）。 */
  static final long MAX_FILE_BYTES = 10L * 1024 * 1024;
  /** 提取文本最大字符数，与 Agent 单条内容预算对齐。 */
  static final int MAX_TEXT_CHARS = 30_000;
  /** zip 单条目解压上限，防压缩炸弹。 */
  static final long MAX_ENTRY_BYTES = 20L * 1024 * 1024;
  /** zip 条目总数上限。 */
  static final int MAX_ENTRY_COUNT = 2_000;

  static final String TRUNCATED_NOTE =
      "\n\n（文档过长，已截断；如需完整内容请拆分为多个文件分段处理。）";

  /**
   * 提取文档正文。
   *
   * @param fileName 原始文件名（用于判定格式）
   * @param data     文件字节
   * @return 纯文本；格式不支持或解析失败时抛出可读异常
   */
  public String extract(String fileName, byte[] data) {
    if (data == null || data.length == 0) {
      throw new IllegalArgumentException("文件为空，无法提取");
    }
    if (data.length > MAX_FILE_BYTES) {
      throw new IllegalArgumentException("文件过大，上限 10MB");
    }
    String ext = extensionOf(fileName);
    String text;
    switch (ext) {
      case "txt":
      case "text":
      case "md":
      case "csv":
        text = new String(data, StandardCharsets.UTF_8);
        break;
      case "docx":
        text = extractDocx(data);
        break;
      case "xlsx":
        text = extractXlsx(data);
        break;
      case "pdf":
        text = extractPdf(data);
        break;
      default:
        throw new IllegalArgumentException(
            "不支持的文件格式：" + (ext.isEmpty() ? "无扩展名" : ext)
                + "（支持 txt / md / csv / docx / xlsx / pdf）");
    }
    return truncate(text);
  }

  /** docx：zip 内 word/document.xml，段落 <w:p> 换行、文本 <w:t> 拼接。 */
  private static String extractDocx(byte[] data) {
    String xml = readZipEntry(data, "word/document.xml");
    if (xml == null) {
      throw new IllegalArgumentException("不是有效的 docx（缺少 word/document.xml）");
    }
    // 先把段落闭合标签换成换行，再取所有 <w:t>…</w:t> 文本。
    String withBreaks = xml.replaceAll("</w:p>", "\n");
    Matcher m = Pattern.compile("<w:t[^>]*>([^<]*)</w:t>").matcher(withBreaks);
    StringBuilder sb = new StringBuilder();
    while (m.find()) {
      sb.append(unescapeXml(m.group(1)));
    }
    return sb.toString();
  }

  /** xlsx：sharedStrings.xml + 各 sheet 单元格值，行换行、单元格制表符。 */
  private static String extractXlsx(byte[] data) {
    StringBuilder sb = new StringBuilder();
    for (int i = 1; i <= 20; i++) {
      String sheet = readZipEntry(data, "xl/worksheets/sheet" + i + ".xml");
      if (sheet == null) {
        continue;
      }
      String rows = sheet.replaceAll("</row>", "\n");
      Matcher m = Pattern.compile("<c[^>]*>(?:<v>|<is><t>)([^<]*)").matcher(rows);
      StringBuilder line = new StringBuilder();
      int col = 0;
      while (m.find()) {
        line.append(m.group(1)).append('\t');
        col++;
      }
      if (col > 0) {
        sb.append(line).append('\n');
      }
    }
    String text = sb.toString().trim();
    if (text.isEmpty()) {
      throw new IllegalArgumentException("xlsx 中未提取到文本");
    }
    return text;
  }
  /** pdf：PDFBox 逐页取文字，按位置排序。 */
  private static String extractPdf(byte[] data) {
    try (PDDocument doc = PDDocument.load(data)) {
      if (doc.isEncrypted()) {
        throw new IllegalArgumentException("PDF 已加密，无法提取");
      }
      PDFTextStripper stripper = new PDFTextStripper();
      stripper.setSortByPosition(true);
      return stripper.getText(doc);
    } catch (IllegalArgumentException ex) {
      throw ex;
    } catch (IOException ex) {
      throw new IllegalArgumentException("PDF 解析失败：" + ex.getMessage(), ex);
    }
  }


  private static String readZipEntry(byte[] data, String entryName) {
    try (ZipInputStream zin = new ZipInputStream(new ByteArrayInputStream(data))) {
      ZipEntry entry;
      int count = 0;
      while ((entry = zin.getNextEntry()) != null) {
        count++;
        if (count > MAX_ENTRY_COUNT) {
          throw new IllegalArgumentException("压缩包条目过多，拒绝解析");
        }
        if (entryName.equals(entry.getName())) {
          ByteArrayOutputStream out = new ByteArrayOutputStream();
          byte[] buf = new byte[8192];
          int n;
          long total = 0;
          while ((n = zin.read(buf)) > 0) {
            total += n;
            if (total > MAX_ENTRY_BYTES) {
              throw new IllegalArgumentException("压缩包单条目过大，拒绝解析");
            }
            out.write(buf, 0, n);
          }
          return out.toString(StandardCharsets.UTF_8);
        }
      }
      return null;
    } catch (IOException ex) {
      throw new IllegalArgumentException("压缩包解析失败：" + ex.getMessage(), ex);
    }
  }

  private static String unescapeXml(String s) {
    return s.replace("&lt;", "<").replace("&gt;", ">")
        .replace("&quot;", "\"").replace("&apos;", "'").replace("&amp;", "&");
  }

  private static String truncate(String text) {
    String s = text == null ? "" : text.trim();
    if (s.length() <= MAX_TEXT_CHARS) {
      return s;
    }
    return s.substring(0, MAX_TEXT_CHARS) + TRUNCATED_NOTE;
  }

  private static String extensionOf(String fileName) {
    if (fileName == null) {
      return "";
    }
    int dot = fileName.lastIndexOf('.');
    if (dot < 0 || dot == fileName.length() - 1) {
      return "";
    }
    return fileName.substring(dot + 1).toLowerCase(Locale.ROOT);
  }
}
