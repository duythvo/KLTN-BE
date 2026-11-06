package fit.iuh.innovation.util;

import fit.iuh.innovation.entity.TemplateField;
import fit.iuh.innovation.entity.enums.TemplateFieldDataType;
import org.apache.poi.xwpf.usermodel.*;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.openxmlformats.schemas.drawingml.x2006.wordprocessingDrawing.CTAnchor;
import org.openxmlformats.schemas.drawingml.x2006.wordprocessingDrawing.STRelFromV;

import java.io.*;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

public class Mau01FullFidelityTest {

    @Test
    @DisplayName("Verify Mau_01 generation with 3 rows table and signature follows flow to Page 2")
    void testMau01With3RowsAndSignature() throws Exception {
        File file = new File("D:/Doc/Mẫu biểu/Mau_01. Đơn đề nghị xét sáng kiến.docx");
        if (!file.exists()) {
            System.out.println("Mau_01 file does not exist at path, skipping");
            return;
        }

        byte[] origBytes;
        try (FileInputStream fis = new FileInputStream(file)) {
            origBytes = fis.readAllBytes();
        }

        try (XWPFDocument doc = new XWPFDocument(new ByteArrayInputStream(origBytes))) {
            // Find paragraph index of "(Ký và ghi rõ họ tên)"
            int sigLineParaIdx = -1;
            List<XWPFParagraph> paras = doc.getParagraphs();
            for (int i = 0; i < paras.size(); i++) {
                String t = paras.get(i).getText();
                if (t != null && t.contains("Ký và ghi rõ họ tên")) {
                    sigLineParaIdx = i;
                    break;
                }
            }
            assertTrue(sigLineParaIdx > 0, "Must find (Ký và ghi rõ họ tên) paragraph");
            System.out.println("Found (Ký và ghi rõ họ tên) at paragraph index: " + sigLineParaIdx);

            // Create signature field anchored to (Ký và ghi rõ họ tên)
            TemplateField sigField = TemplateField.builder()
                    .fieldKey("chu_ky_tac_gia")
                    .label("Chữ ký tác giả")
                    .dataType(TemplateFieldDataType.IMAGE)
                    .paragraphIndex(sigLineParaIdx)
                    .runIndex(0)
                    .tableColumns("{\"width\": 180, \"height\": 80, \"wrapMode\": \"front\", \"relativeTo\": \"paragraph\", \"anchorParagraphIndex\": " + sigLineParaIdx + ", \"paraOffsetYPt\": 25.0, \"xPt\": 400.0}")
                    .build();

            // Table fields
            TemplateField fStt = new TemplateField(); fStt.setFieldKey("so_tt"); fStt.setTableIndex(1); fStt.setTableRowIndex(1); fStt.setParagraphIndex(-1); fStt.setRunIndex(0);
            TemplateField fTen = new TemplateField(); fTen.setFieldKey("ho_va_ten"); fTen.setTableIndex(1); fTen.setTableRowIndex(1); fTen.setParagraphIndex(-1); fTen.setRunIndex(1);

            List<TemplateField> fields = List.of(sigField, fStt, fTen);

            Map<String, Object> data = new HashMap<>();
            List<Map<String, Object>> rows = List.of(
                    Map.of("so_tt", "1", "ho_va_ten", "TS. Nguyễn Văn A"),
                    Map.of("so_tt", "2", "ho_va_ten", "ThS. Trần Thị B"),
                    Map.of("so_tt", "3", "ho_va_ten", "KS. Lê Văn C")
            );
            data.put("table_1", rows);
            data.put("chu_ky_tac_gia", "data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNk+M9QDwADhgGAWjR9awAAAABJRU5ErkJggg==");

            DocxGenerator.applyFieldsToDoc(doc, fields, data, null);

            // 1. Verify table has expanded to 4 rows
            XWPFTable t1 = doc.getTables().get(1);
            assertEquals(4, t1.getRows().size(), "Table 1 must have 4 rows");

            // 2. Verify signature block paragraphs have preserved their spaces
            XWPFParagraph pTacGia = doc.getParagraphs().stream().filter(p -> p.getText().contains("Tác giả sáng kiến")).findFirst().orElseThrow();
            String tacGiaText = pTacGia.getText();
            System.out.println("Tac gia text: [" + tacGiaText + "]");
            assertTrue(tacGiaText.contains("Tác giả sáng kiến"));
            assertTrue(tacGiaText.startsWith("   "), "Tác giả sáng kiến must retain leading indentation spaces!");

            XWPFParagraph pSigLine = doc.getParagraphs().stream().filter(p -> p.getText().contains("Ký và ghi rõ họ tên")).findFirst().orElseThrow();
            String sigLineText = pSigLine.getText();
            System.out.println("Sig line text: [" + sigLineText + "]");
            assertTrue(sigLineText.contains("Ký và ghi rõ họ tên"));
            assertTrue(sigLineText.startsWith("   "), "(Ký và ghi rõ họ tên) must retain leading indentation spaces!");

            // 3. Verify signature drawing is in the document and anchored to PARAGRAPH
            boolean foundAnchor = false;
            for (XWPFRun r : pSigLine.getRuns()) {
                for (var drawing : r.getCTR().getDrawingList()) {
                    if (drawing.sizeOfAnchorArray() > 0) {
                        CTAnchor anchor = drawing.getAnchorArray(0);
                        assertEquals(STRelFromV.PARAGRAPH, anchor.getPositionV().getRelativeFrom(), "Vertical position must be relative to PARAGRAPH!");
                        assertEquals((int) Math.round(25.0 * 12700), anchor.getPositionV().getPosOffset(), "Vertical offset must match paraOffsetYPt");
                        foundAnchor = true;
                    }
                }
            }
            assertTrue(foundAnchor, "Signature CTAnchor must be anchored directly inside the signature paragraph!");
        }
    }
}
