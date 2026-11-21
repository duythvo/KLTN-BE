package fit.iuh.evaluation.export;

import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.core.io.ClassPathResource;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.time.LocalDate;
import java.util.List;

/**
 * Mẫu 3 — "Tổng hợp danh sách đề nghị khen thưởng": điền thẳng vào FILE GỐC (giữ font, khung viền, ô gộp, chiều cao dòng).
 * Bố cục file gốc: tiêu đề A3 / A7; bảng cá nhân hàng 10–17 (8 hàng mẫu, cột A–L); phần "2. Danh hiệu tập thể" ô "x" ở cột D;
 * dòng "Ngày … tháng … năm" ở cột H.
 */
public final class Mau03Workbook {

    static final String TEMPLATE = "template/evaluation/mau3_tong_hop_goc.xlsx";
    private static final int FIRST_ROW = 9;   // hàng 10 (0-based)
    private static final int SAMPLE_ROWS = 8; // hàng 10–17
    private static final int LAST_COL = 11;   // cột L

    public record Person(String personalId, String fullName, String gender, boolean ldtt, boolean cstdcs, String note) {}

    /** leaderSignature: data URL ảnh chữ ký Trưởng đơn vị (PHASE-14), leaderName: họ tên dưới chữ ký. */
    public record Data(String departmentName, String academicYear, String unitTitleProposed, String signDate, List<Person> people,
                       String leaderSignature, String leaderName) {}

    private Mau03Workbook() {}

    public static byte[] fill(Data d) throws IOException {
        try (InputStream in = new ClassPathResource(TEMPLATE).getInputStream(); Workbook wb = new XSSFWorkbook(in)) {
            return fill(wb, d);
        }
    }

    static byte[] fill(Workbook wb, Data d) throws IOException {
        Sheet s = wb.getSheetAt(0);
        text(s, 2, 0, "TÊN ĐƠN VỊ: " + nz(d.departmentName()));
        text(s, 6, 0, "Năm học " + nz(d.academicYear()));

        List<Person> people = d.people() == null ? List.of() : d.people();
        int rows = Math.max(1, people.size()); // giữ ít nhất 1 hàng của bảng
        Row style = s.getRow(FIRST_ROW);
        if (rows > SAMPLE_ROWS) {
            s.shiftRows(FIRST_ROW + SAMPLE_ROWS, s.getLastRowNum(), rows - SAMPLE_ROWS, true, false);
            for (int r = FIRST_ROW + SAMPLE_ROWS; r < FIRST_ROW + rows; r++) copyRowStyle(style, s.createRow(r));
        } else if (rows < SAMPLE_ROWS) {
            s.shiftRows(FIRST_ROW + SAMPLE_ROWS, s.getLastRowNum(), rows - SAMPLE_ROWS, true, false);
        }
        for (int i = 0; i < rows; i++) {
            Row row = s.getRow(FIRST_ROW + i);
            row.setHeight(style.getHeight());
            for (int c = 0; c <= LAST_COL; c++) cell(row, c).setBlank();
            if (i >= people.size()) continue;
            Person p = people.get(i);
            cell(row, 0).setCellValue(i + 1);
            cell(row, 1).setCellValue(nz(p.personalId()));
            cell(row, 2).setCellValue(nz(p.fullName()));
            cell(row, 3).setCellValue(nz(p.gender()));
            cell(row, 4).setCellValue(p.ldtt() ? "x" : "");
            cell(row, 5).setCellValue(p.cstdcs() ? "x" : "");
            cell(row, 11).setCellValue(nz(p.note()));
        }

        // 2. Danh hiệu tập thể: "x" ở cột D của dòng tương ứng
        for (int r = FIRST_ROW + rows; r <= s.getLastRowNum(); r++) {
            Row row = s.getRow(r);
            if (row == null || row.getCell(2) == null || row.getCell(2).getCellType() != CellType.STRING) continue;
            String label = row.getCell(2).getStringCellValue();
            boolean mark = label.contains("Lao động tiên tiến") && "TITLE_LDTT_TT".equals(d.unitTitleProposed())
                    || label.contains("Lao động xuất sắc") && "TITLE_LDXS_TT".equals(d.unitTitleProposed());
            if (label.contains("Lao động tiên tiến") || label.contains("Lao động xuất sắc")) cell(row, 3).setCellValue(mark ? "x" : "");
        }

        // Ngày ký (ô gộp H:L) — chỉ điền khi đơn vị đã nhập ngày
        LocalDate date = parse(d.signDate());
        if (date != null) {
            for (int r = FIRST_ROW + rows; r <= s.getLastRowNum(); r++) {
                Row row = s.getRow(r);
                Cell h = row == null ? null : row.getCell(7);
                if (h != null && h.getCellType() == CellType.STRING && h.getStringCellValue().trim().startsWith("Ngày")) {
                    h.setCellValue(String.format("Ngày %02d tháng %02d năm %d", date.getDayOfMonth(), date.getMonthValue(), date.getYear()));
                }
            }
        }
        // Chữ ký + họ tên Trưởng đơn vị dưới ô "Trưởng đơn vị" (cột H)
        for (int r = FIRST_ROW + rows; r <= s.getLastRowNum(); r++) {
            Row row = s.getRow(r);
            Cell h = row == null ? null : row.getCell(7);
            if (h == null || h.getCellType() != CellType.STRING || !h.getStringCellValue().trim().startsWith("Trưởng đơn vị")) continue;
            byte[] img = image(d.leaderSignature());
            if (img != null) {
                int pic = wb.addPicture(img, d.leaderSignature().startsWith("data:image/png") ? Workbook.PICTURE_TYPE_PNG : Workbook.PICTURE_TYPE_JPEG);
                ClientAnchor anchor = wb.getCreationHelper().createClientAnchor();
                anchor.setCol1(8); anchor.setRow1(r + 1); anchor.setCol2(11); anchor.setRow2(r + 4);
                s.createDrawingPatriarch().createPicture(anchor, pic);
            }
            if (d.leaderName() != null && !d.leaderName().isBlank()) {
                Row nameRow = s.getRow(r + 5) != null ? s.getRow(r + 5) : s.createRow(r + 5);
                Cell name = cell(nameRow, 7);
                name.setCellValue(d.leaderName());
                name.setCellStyle(h.getCellStyle());
                s.addMergedRegion(new org.apache.poi.ss.util.CellRangeAddress(r + 5, r + 5, 7, 11));
            }
            break;
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        wb.write(out);
        return out.toByteArray();
    }

    private static void copyRowStyle(Row from, Row to) {
        to.setHeight(from.getHeight());
        for (int c = 0; c <= LAST_COL; c++) {
            Cell src = from.getCell(c);
            if (src != null) to.createCell(c).setCellStyle(src.getCellStyle());
        }
    }

    private static Cell cell(Row row, int c) {
        Cell cell = row.getCell(c);
        return cell != null ? cell : row.createCell(c);
    }

    private static void text(Sheet s, int r, int c, String v) {
        Row row = s.getRow(r);
        if (row != null) cell(row, c).setCellValue(v);
    }

    private static LocalDate parse(String iso) {
        try {
            return iso == null || iso.isBlank() ? null : LocalDate.parse(iso.substring(0, 10));
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static byte[] image(String dataUrl) {
        if (dataUrl == null || !dataUrl.matches("^data:image/(png|jpeg);base64,.+")) return null;
        try {
            return java.util.Base64.getDecoder().decode(dataUrl.substring(dataUrl.indexOf(',') + 1));
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private static String nz(String v) {
        return v == null ? "" : v;
    }
}
