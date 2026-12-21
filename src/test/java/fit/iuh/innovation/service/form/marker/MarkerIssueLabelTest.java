package fit.iuh.innovation.service.form.marker;

import static org.junit.jupiter.api.Assertions.assertEquals;

import fit.iuh.innovation.dto.request.form.MarkerFieldSchema;
import java.util.List;
import org.junit.jupiter.api.Test;

/** SK-19: nộp bản nháp còn thiếu ô — thông báo dùng nhãn ô và số dòng, không dùng mã biến. */
class MarkerIssueLabelTest {
    static MarkerFieldSchema field(
            String name, String label, String type, List<MarkerFieldSchema> columns) {
        return new MarkerFieldSchema(
                name, label, type, true, null, null, columns, null, null, null, 1.0, null, null,
                null, null, null, null);
    }

    @Test
    void usesLabelsAndRowNumbers() {
        var fields =
                List.of(
                        field("kinh_gui", "Kính gửi", "text", null),
                        field(
                                "bang_2",
                                "Bảng 2",
                                "table",
                                List.of(
                                        field(
                                                "ngay_thang_nam_sinh",
                                                "Ngày tháng năm sinh",
                                                "text",
                                                null))));
        assertEquals(
                "Kính gửi: bắt buộc nhập",
                MarkerDocumentServiceImpl.labelled(fields, "kinh_gui: bắt buộc nhập"));
        assertEquals(
                "Bảng 2 – dòng 2: Ngày tháng năm sinh: bắt buộc nhập",
                MarkerDocumentServiceImpl.labelled(
                        fields, "bang_2.1.ngay_thang_nam_sinh: bắt buộc nhập"));
        assertEquals(
                "Chưa có dữ liệu đã nhập.",
                MarkerDocumentServiceImpl.labelled(fields, "Chưa có dữ liệu đã nhập."));
        assertEquals(
                "la: bắt buộc nhập",
                MarkerDocumentServiceImpl.labelled(fields, "la: bắt buộc nhập"));
    }
}
