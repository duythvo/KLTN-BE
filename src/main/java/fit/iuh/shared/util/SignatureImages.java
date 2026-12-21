package fit.iuh.shared.util;

import fit.iuh.shared.exception.AppException;
import fit.iuh.shared.exception.ErrorCode;
import java.util.Objects;
import java.util.regex.Pattern;

/**
 * Kiểm tra ảnh chữ ký do trình duyệt gửi lên (data URL base64). Chữ ký được lưu nguyên dạng data
 * URL vào Profile (users.signature_url) và vào từng biểu mẫu đã ký (bản sao riêng của biểu mẫu).
 */
public final class SignatureImages {

    /** ~300 KB ảnh gốc sau khi mã hóa base64 (×4/3) cộng phần đầu data URL. */
    public static final int MAX_DATA_URL_LENGTH = 410_000;

    private static final Pattern DATA_URL =
            Pattern.compile("^data:image/(png|jpeg);base64,[A-Za-z0-9+/]+={0,2}$");

    private SignatureImages() {}

    /** Chữ ký mới phải là ảnh PNG / JPEG dạng data URL base64, tối đa ~300 KB. Rỗng = không ký. */
    public static void requireValid(String dataUrl) {
        if (dataUrl == null || dataUrl.isBlank()) return;
        if (dataUrl.length() > MAX_DATA_URL_LENGTH) {
            throw new AppException(
                    ErrorCode.INVALID_REQUEST, "Ảnh chữ ký quá lớn (tối đa 300 KB).");
        }
        if (!DATA_URL.matcher(dataUrl).matches()) {
            throw new AppException(ErrorCode.INVALID_REQUEST, "Chữ ký phải là ảnh PNG hoặc JPEG.");
        }
    }

    /**
     * Chữ ký gửi kèm biểu mẫu: chữ ký đã có (bản của biểu mẫu hoặc chữ ký Profile — có thể là dữ
     * liệu cũ) được nhận nguyên trạng; chữ ký mới thì phải hợp lệ.
     */
    public static void requireValidOrKnown(String dataUrl, String... known) {
        for (String k : known) {
            if (k != null && Objects.equals(k, dataUrl)) return;
        }
        requireValid(dataUrl);
    }
}
