package com.workbench.ai.application.formfill;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import java.nio.charset.StandardCharsets;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;

/**
 * 文档正文提取的三条底线（ADR-M016 P1c-2）：
 * txt 直读、docx/xlsx 走 zip+XML、非法/不支持格式必须抛可读异常（不静默返回空）。
 */
class DocumentExtractServiceTest {

  private final DocumentExtractService service = new DocumentExtractService();

  @Test
  void plainTextReadsAsUtf8() {
    byte[] data = "姓名：张三\n岗位：工程师".getBytes(StandardCharsets.UTF_8);
    String text = service.extract("a.txt", data);
    assertEquals("姓名：张三\n岗位：工程师", text);
  }

  @Test
  void docxExtractsTextFromWordXml() throws Exception {
    byte[] data = buildZip(new String[][] {
        {"word/document.xml",
            "<?xml version=\"1.0\"?><w:document><w:body><w:p><w:r><w:t>姓名</w:t></w:r></w:p><w:p><w:r><w:t>李四</w:t></w:r></w:p></w:body></w:document>"}
    });
    String text = service.extract("b.docx", data);
    assertTrue(text.contains("姓名") && text.contains("李四"), "实际：" + text);
  }

  @Test
  void xlsxExtractsCellTexts() throws Exception {
    byte[] data = buildZip(new String[][] {
        {"xl/worksheets/sheet1.xml",
            "<?xml version=\"1.0\"?><worksheet><sheetData><row><c t=\"inlineStr\"><is><t>岗位工资</t></is></c><c><v>1200</v></c></row></sheetData></worksheet>"}
    });
    String text = service.extract("c.xlsx", data);
    assertTrue(text.contains("岗位工资") && text.contains("1200"), "实际：" + text);
  }

  @Test
  void pdfExtractsText() throws Exception {
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    try (PDDocument doc = new PDDocument()) {
      PDPage page = new PDPage();
      doc.addPage(page);
      try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
        cs.beginText();
        cs.setFont(PDType1Font.HELVETICA, 12);
        cs.newLineAtOffset(50, 700);
        cs.showText("Salary due total 2024-01");
        cs.endText();
      }
      doc.save(out);
      doc.close();
    }
    String text = service.extract("d.pdf", out.toByteArray());
    assertTrue(text.contains("Salary due total 2024-01"), "实际：" + text);
  }

  @Test
  void unsupportedFormatThrowsReadable() {
    IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
        () -> service.extract("evil.exe", new byte[] {1, 2, 3}));
    assertTrue(ex.getMessage().contains("不支持"), "实际：" + ex.getMessage());
  }

  @Test
  void emptyFileThrows() {
    assertThrows(IllegalArgumentException.class, () -> service.extract("e.txt", new byte[0]));
  }

  @Test
  void missingDocumentXmlInDocxThrows() throws Exception {
    byte[] data = buildZip(new String[][] {{"[Content_Types].xml", "<Types/>"}});
    assertThrows(IllegalArgumentException.class, () -> service.extract("bad.docx", data));
  }

  /** 构造一个最小 zip 字节流，用于喂给 docx/xlsx 解析。 */
  private static byte[] buildZip(String[][] entries) throws Exception {
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    try (ZipOutputStream zos = new ZipOutputStream(out)) {
      for (String[] e : entries) {
        zos.putNextEntry(new ZipEntry(e[0]));
        zos.write(e[1].getBytes(StandardCharsets.UTF_8));
        zos.closeEntry();
      }
    }
    return out.toByteArray();
  }
}
