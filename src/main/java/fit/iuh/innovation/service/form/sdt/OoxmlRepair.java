package fit.iuh.innovation.service.form.sdt;

import static fit.iuh.innovation.service.form.sdt.DocxXml.*;

import java.util.ArrayList;
import java.util.List;
import org.w3c.dom.Element;

/**
 * Sửa OOXML hiển thị được trong trình soạn web nhưng Microsoft Word không mở được ("Word
 * experienced an error trying to open the file").
 *
 * <p>Trường hợp đã biết: ảnh nổi có {@code wp:positionH}/{@code wp:positionV} chứa cả {@code
 * wp:align} lẫn {@code wp:posOffset}, trong khi schema chỉ cho một trong hai. Biểu mẫu v3 cũ bị
 * trình soạn ghi cả hai (khung ảnh chuyển sang nổi), nên việc sửa chạy khi lưu, khi tạo văn bản và
 * khi tải biểu mẫu đã lưu. Giữ lại offset vì đó là vị trí tác giả đặt (trong các file đó căn lề
 * luôn là "left" với offset 0).
 */
public final class OoxmlRepair {
    static final String WP =
            "http://schemas.openxmlformats.org/drawingml/2006/wordprocessingDrawing";

    private OoxmlRepair() {}

    /** Trả về gói đã sửa, hoặc đúng mảng cũ khi không cần đổi gì. */
    public static byte[] repair(byte[] docx) {
        var pkg = DocxXml.open(docx);
        return repair(pkg) ? pkg.write() : docx;
    }

    /** Sửa tại chỗ; true khi có phần bị đổi (người gọi tự ghi lại gói). */
    public static boolean repair(DocxXml pkg) {
        boolean any = false;
        for (String part : pkg.storyParts()) {
            var doc = pkg.doc(part);
            boolean changed = false;
            for (String axis : List.of("positionH", "positionV")) {
                var nodes = doc.getElementsByTagNameNS(WP, axis);
                List<Element> positions = new ArrayList<>();
                for (int i = 0; i < nodes.getLength(); i++) positions.add((Element) nodes.item(i));
                for (var position : positions) {
                    Element align = childNs(position, WP, "align"),
                            offset = childNs(position, WP, "posOffset");
                    if (align != null && offset != null) {
                        position.removeChild(align);
                        changed = true;
                    }
                }
            }
            if (changed) {
                pkg.markChanged(part);
                any = true;
            }
        }
        return any;
    }
}
