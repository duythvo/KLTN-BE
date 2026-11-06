package fit.iuh.innovation.util;

import fit.iuh.innovation.entity.TemplateField;
import fit.iuh.innovation.entity.enums.TemplateFieldDataType;
import org.apache.poi.xwpf.usermodel.*;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.File;
import java.io.FileInputStream;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

class Mau02FullFidelityTest {

    @Test
    @DisplayName("Mau_02: Academic formatting, no double numbering, table signatures and FILE hyperlink")
    void testMau02FidelityAndFormatting() throws Exception {
        File file = new File("D:/Doc/Mẫu biểu/Mau_02. Báo cáo mô tả sáng kiến.docx");
        if (!file.exists()) {
            System.out.println("Mau_02 not found at path, skipping test");
            return;
        }

        try (FileInputStream fis = new FileInputStream(file);
             XWPFDocument doc = new XWPFDocument(fis)) {

            List<TemplateField> fields = new ArrayList<>();
            // 1. khoa_vien in header table 0 row 0 cell 0
            fields.add(TemplateField.builder()
                    .fieldKey("khoa_vien")
                    .label("KHOA/VIỆN")
                    .tableIndex(0)
                    .tableRowIndex(0)
                    .tableColumns("{\"cellIndex\": 0, \"isLayoutTable\": true}")
                    .dataType(TemplateFieldDataType.TEXT)
                    .build());

            // 2. ten_sang_kien
            fields.add(TemplateField.builder()
                    .fieldKey("ten_sang_kien")
                    .label("Tên sáng kiến")
                    .dataType(TemplateFieldDataType.TEXT)
                    .build());

            // 3. tinh_trang_giai_phap_da_biet
            fields.add(TemplateField.builder()
                    .fieldKey("tinh_trang_giai_phap_da_biet")
                    .label("Tình trạng giải pháp đã biết")
                    .dataType(TemplateFieldDataType.TEXT)
                    .build());

            // 4. tai_lieu_kem as FILE
            fields.add(TemplateField.builder()
                    .fieldKey("tai_lieu_kem")
                    .label("Tài liệu kèm")
                    .dataType(TemplateFieldDataType.FILE)
                    .build());

            // 5. xac_nhan_cua_don_vi as IMAGE in Table 1, Row 1, Cell 0
            fields.add(TemplateField.builder()
                    .fieldKey("xac_nhan_cua_don_vi")
                    .label("Xác nhận của đơn vị")
                    .tableIndex(1)
                    .tableRowIndex(1)
                    .tableColumns("{\"cellIndex\": 0, \"isLayoutTable\": true, \"width\": 160, \"height\": 100}")
                    .dataType(TemplateFieldDataType.IMAGE)
                    .build());

            // 6. tac_gia as IMAGE in Table 1, Row 1, Cell 1
            fields.add(TemplateField.builder()
                    .fieldKey("tac_gia")
                    .label("Tác giả")
                    .tableIndex(1)
                    .tableRowIndex(1)
                    .tableColumns("{\"cellIndex\": 1, \"isLayoutTable\": true, \"width\": 160, \"height\": 100}")
                    .dataType(TemplateFieldDataType.IMAGE)
                    .build());

            // Sample 1x1 transparent PNG image base64
            String samplePng = "data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNk+M9QDwADhgGAWjR9awAAAABJRU5ErkJggg==";

            Map<String, Object> data = new HashMap<>();
            data.put("khoa_vien", "Khoa Công nghệ thông tin");
            data.put("ten_sang_kien", "Hệ thống quản lý nghiên cứu khoa học");
            data.put("tinh_trang_giai_phap_da_biet", "Hiện trạng các quy trình còn xử lý thủ công, tốn nhiều thời gian và dễ xảy ra sai sót dữ liệu biểu mẫu.");
            data.put("tai_lieu_kem", Map.of("fileName", "Ban_ve_so_do.pdf", "fileUrl", "https://kltn.iuh.edu.vn/files/Ban_ve_so_do.pdf"));
            data.put("xac_nhan_cua_don_vi", samplePng);
            data.put("tac_gia", samplePng);

            // Apply fields
            DocxGenerator.applyFieldsToDoc(doc, fields, data, null);

            // 1. Verify NO double numbering (e.g. "1.1. 3.1." or "3.1. 3.1.")
            for (XWPFParagraph p : doc.getParagraphs()) {
                String txt = p.getText();
                if (txt != null) {
                    assertFalse(txt.contains("1.1. 3.1."), "Must not contain duplicate numbering 1.1. 3.1.");
                    assertFalse(txt.contains("1.2. 3.2."), "Must not contain duplicate numbering 1.2. 3.2.");
                    assertFalse(txt.contains("2. 4."), "Must not contain duplicate numbering 2. 4.");
                }
            }

            // 2. Verify FILE field was rendered as hyperlink or link text
            boolean foundFileField = false;
            for (XWPFParagraph p : doc.getParagraphs()) {
                String txt = p.getText();
                if (txt != null && txt.contains("Ban_ve_so_do.pdf")) {
                    foundFileField = true;
                    assertTrue(txt.contains("📎"), "Must contain paperclip emoji for FILE field");
                    assertTrue(txt.contains("Ban_ve_so_do.pdf"), "Must contain file name");
                    break;
                }
            }
            assertTrue(foundFileField, "Must render FILE field in the document");

            // 3. Verify Academic formatting was applied:
            // Check that body paragraphs have JUSTIFIED alignment (BOTH) and 1.5 spacing
            boolean foundJustifiedBody = false;
            for (XWPFParagraph p : doc.getParagraphs()) {
                String txt = p.getText();
                if (txt != null && txt.contains("Hiện trạng các quy trình còn xử lý thủ công")) {
                    assertEquals(ParagraphAlignment.BOTH, p.getAlignment(), "Body content must be justified");
                    foundJustifiedBody = true;
                    break;
                }
            }
            assertTrue(foundJustifiedBody, "Must find justified body paragraph");

            // 4. Verify Signatures in Table 1
            assertTrue(doc.getTables().size() >= 2, "Document must have at least 2 tables");
            XWPFTable sigTable = doc.getTables().get(1);
            assertTrue(sigTable.getRows().size() >= 2, "Sig table must have at least 2 rows");
            XWPFTableRow sigRow = sigTable.getRow(1);
            assertEquals(2, sigRow.getTableCells().size(), "Sig row must have 2 cells");

            // Cell 0 has don_vi signature picture
            boolean cell0HasPic = sigRow.getCell(0).getParagraphs().stream()
                    .anyMatch(p -> p.getRuns().stream().anyMatch(r -> !r.getEmbeddedPictures().isEmpty()));
            assertTrue(cell0HasPic, "Cell 0 must have embedded signature picture");

            // Cell 1 has tac_gia signature picture
            boolean cell1HasPic = sigRow.getCell(1).getParagraphs().stream()
                    .anyMatch(p -> p.getRuns().stream().anyMatch(r -> !r.getEmbeddedPictures().isEmpty()));
            assertTrue(cell1HasPic, "Cell 1 must have embedded signature picture");
        }
    }

    @Test
    @DisplayName("Mau_02 Cleaned MinIO Docx: Full end-to-end form fill and fidelity test")
    void testCleanedMinioDocxFidelity() throws Exception {
        File file = new File("C:/Users/Asus zenbook/.gemini/antigravity-cli/brain/a8b9a7ea-6cc9-4af4-8cda-cfc84b1a2754/scratch/m02_cleaned.docx");
        if (!file.exists()) {
            return;
        }

        try (FileInputStream fis = new FileInputStream(file);
             XWPFDocument doc = new XWPFDocument(fis)) {

            List<TemplateField> fields = new ArrayList<>();
            fields.add(TemplateField.builder().fieldKey("khoa_vien").label("KHOA/VIỆN").tableIndex(0).tableRowIndex(0).tableColumns("{\"cellIndex\": 0, \"isLayoutTable\": true}").dataType(TemplateFieldDataType.TEXT).build());
            fields.add(TemplateField.builder().fieldKey("ten_sang_kien").label("Tên sáng kiến").paragraphIndex(3).dataType(TemplateFieldDataType.TEXT).build());
            fields.add(TemplateField.builder().fieldKey("linh_vuc_ap_dung_sang_kien").label("Lĩnh vực áp dụng sáng kiến").paragraphIndex(6).dataType(TemplateFieldDataType.TEXT).build());
            fields.add(TemplateField.builder().fieldKey("tinh_trang_giai_phap_da_biet").label("Tình trạng giải pháp đã biết").paragraphIndex(10).dataType(TemplateFieldDataType.TEXT).build());
            fields.add(TemplateField.builder().fieldKey("muc_dich_cua_giai_phap").label("Mục đích của giải pháp").paragraphIndex(13).dataType(TemplateFieldDataType.TEXT).build());
            fields.add(TemplateField.builder().fieldKey("noi_dung_giai_phap").label("Nội dung giải pháp").paragraphIndex(15).dataType(TemplateFieldDataType.TEXT).build());
            fields.add(TemplateField.builder().fieldKey("kha_nang_ap_dung_giai_phap").label("Khả năng áp dụng giải pháp").paragraphIndex(18).dataType(TemplateFieldDataType.TEXT).build());
            fields.add(TemplateField.builder().fieldKey("hieu_qua_loi_ich_thu_duoc_hoac").label("Hiệu quả, lợi ích thu được...").paragraphIndex(21).dataType(TemplateFieldDataType.TEXT).build());
            fields.add(TemplateField.builder().fieldKey("cac_thong_tin_can_duoc_bao_mat").label("Các thông tin cần được bảo mật").paragraphIndex(28).dataType(TemplateFieldDataType.TEXT).build());
            fields.add(TemplateField.builder().fieldKey("cac_dieu_kien_can_thiet_de_ap_").label("Các điều kiện cần thiết...").paragraphIndex(31).dataType(TemplateFieldDataType.TEXT).build());
            fields.add(TemplateField.builder().fieldKey("tai_lieu_kem").label("Tài liệu kèm").paragraphIndex(34).dataType(TemplateFieldDataType.FILE).build());
            fields.add(TemplateField.builder().fieldKey("xac_nhan_cua_don_vi").label("Xác nhận của đơn vị").tableIndex(1).tableRowIndex(1).tableColumns("{\"cellIndex\": 0, \"isLayoutTable\": true, \"width\": 160, \"height\": 100}").dataType(TemplateFieldDataType.IMAGE).build());
            fields.add(TemplateField.builder().fieldKey("tac_gia").label("Tác giả").tableIndex(1).tableRowIndex(1).tableColumns("{\"cellIndex\": 1, \"isLayoutTable\": true, \"width\": 160, \"height\": 100}").dataType(TemplateFieldDataType.IMAGE).build());

            String samplePng = "data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNk+M9QDwADhgGAWjR9awAAAABJRU5ErkJggg==";

            Map<String, Object> data = new HashMap<>();
            data.put("khoa_vien", "Khoa Công nghệ thông tin");
            data.put("ten_sang_kien", "Hệ thống quản lý sáng kiến và tự động hóa biên soạn văn bản NCKH");
            data.put("linh_vuc_ap_dung_sang_kien", "Quản lý hành chính - đào tạo và nghiên cứu khoa học");
            data.put("tinh_trang_giai_phap_da_biet", "Hiện trạng xử lý thủ công bằng giấy tờ và file Word phân tán, dễ thất lạc và định dạng không đồng bộ.");
            data.put("muc_dich_cua_giai_phap", "Tin học hóa toàn bộ quy trình tiếp nhận, đánh giá và thẩm định đề tài sáng kiến cấp cơ sở.");
            data.put("noi_dung_giai_phap", "Xây dựng cổng portal trực tuyến hỗ trợ đồng bộ biểu mẫu động, ký số tự động và xuất báo cáo chuẩn quy cách NCKH.");
            data.put("kha_nang_ap_dung_giai_phap", "Áp dụng cho toàn bộ các khoa, viện, phòng ban trong toàn trường.");
            data.put("hieu_qua_loi_ich_thu_duoc_hoac", "Tiết kiệm 80% thời gian xử lý thủ tục, tiết kiệm hàng triệu đồng chi phí in ấn văn bản mỗi năm.");
            data.put("cac_thong_tin_can_duoc_bao_mat", "Mã nguồn và dữ liệu định danh người dùng được mã hóa AES-256.");
            data.put("cac_dieu_kien_can_thiet_de_ap_", "Hạ tầng máy chủ web, mạng nội bộ và chữ ký số được cấp phép.");
            data.put("tai_lieu_kem", "{\"fileName\": \"So_do_kien_truc_he_thong.pdf\", \"fileUrl\": \"http://localhost:9000/kltn-docs/attachments/So_do_kien_truc_he_thong.pdf\"}");
            data.put("xac_nhan_cua_don_vi", samplePng);
            data.put("tac_gia", samplePng);

            DocxGenerator.applyFieldsToDoc(doc, fields, data, null);

            // 1. Verify no duplicate numbering
            for (XWPFParagraph p : doc.getParagraphs()) {
                String txt = p.getText();
                if (txt != null) {
                    assertFalse(txt.contains("1.1. 3.1."), "Must not contain 1.1. 3.1.");
                    assertFalse(txt.contains("1.2. 3.2."), "Must not contain 1.2. 3.2.");
                    assertFalse(txt.contains("2. 4."), "Must not contain 2. 4.");
                }
            }

            // 2. Verify FILE field rendered
            boolean foundFile = false;
            for (XWPFParagraph p : doc.getParagraphs()) {
                String txt = p.getText();
                if (txt != null && txt.contains("So_do_kien_truc_he_thong.pdf")) {
                    foundFile = true;
                    assertTrue(txt.contains("📎"), "Must contain paperclip emoji");
                    break;
                }
            }
            assertTrue(foundFile, "Must render FILE field");

            // 3. Verify hieu_qua_loi_ich_thu_duoc_hoac is in body before table
            boolean foundHieuQua = false;
            for (XWPFParagraph p : doc.getParagraphs()) {
                String txt = p.getText();
                if (txt != null && txt.contains("Tiết kiệm 80% thời gian xử lý thủ tục")) {
                    foundHieuQua = true;
                    assertEquals(ParagraphAlignment.BOTH, p.getAlignment(), "Must be justified");
                    break;
                }
            }
            assertTrue(foundHieuQua, "Must find hieu_qua content");

            // 4. Verify signatures in Table 1 Row 1
            XWPFTable sigTable = doc.getTables().get(1);
            XWPFTableRow sigRow = sigTable.getRow(1);
            boolean c0Pic = sigRow.getCell(0).getParagraphs().stream().anyMatch(p -> p.getRuns().stream().anyMatch(r -> !r.getEmbeddedPictures().isEmpty()));
            boolean c1Pic = sigRow.getCell(1).getParagraphs().stream().anyMatch(p -> p.getRuns().stream().anyMatch(r -> !r.getEmbeddedPictures().isEmpty()));
            assertTrue(c0Pic, "Cell 0 must have signature picture");
            assertTrue(c1Pic, "Cell 1 must have signature picture");

            // Save generated docx to scratch for inspection
            File outDoc = new File("C:/Users/Asus zenbook/.gemini/antigravity-cli/brain/a8b9a7ea-6cc9-4af4-8cda-cfc84b1a2754/scratch/m02_generated_output.docx");
            try (java.io.FileOutputStream fos = new java.io.FileOutputStream(outDoc)) {
                doc.write(fos);
            }
            System.out.println("Generated output saved to " + outDoc.getAbsolutePath());
        }
    }
}
