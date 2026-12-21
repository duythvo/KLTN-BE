package fit.iuh.shared.util;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import fit.iuh.shared.exception.AppException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("Kiểm tra ảnh chữ ký (Profile / biểu mẫu)")
class SignatureImagesTest {

    private static final String PNG =
            "data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mNkYAAAAAYAAjCB0C8AAAAASUVORK5CYII=";

    @Test
    @DisplayName("Nhận PNG / JPEG dạng data URL; rỗng = không ký")
    void acceptsPngJpegAndBlank() {
        assertThatCode(() -> SignatureImages.requireValid(PNG)).doesNotThrowAnyException();
        assertThatCode(
                        () ->
                                SignatureImages.requireValid(
                                        "data:image/jpeg;base64,/9j/4AAQSkZJRg=="))
                .doesNotThrowAnyException();
        assertThatCode(() -> SignatureImages.requireValid(null)).doesNotThrowAnyException();
        assertThatCode(() -> SignatureImages.requireValid("  ")).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("Từ chối SVG, URL ngoài, chuỗi lạ và ảnh quá 300 KB")
    void rejectsOtherFormatsAndOversize() {
        assertThatThrownBy(() -> SignatureImages.requireValid("data:image/svg+xml;base64,PHN2Zz4="))
                .isInstanceOf(AppException.class)
                .hasMessageContaining("PNG hoặc JPEG");
        assertThatThrownBy(() -> SignatureImages.requireValid("https://evil.example/sig.png"))
                .isInstanceOf(AppException.class);
        assertThatThrownBy(() -> SignatureImages.requireValid("data:image/png;base64,<script>"))
                .isInstanceOf(AppException.class);
        String huge = "data:image/png;base64," + "A".repeat(SignatureImages.MAX_DATA_URL_LENGTH);
        assertThatThrownBy(() -> SignatureImages.requireValid(huge))
                .isInstanceOf(AppException.class)
                .hasMessageContaining("quá lớn");
    }

    @Test
    @DisplayName("Chữ ký đã có (Profile / biểu mẫu, kể cả dữ liệu cũ) được nhận nguyên trạng")
    void knownSignatureAccepted() {
        String legacy = "https://storage.iuh.edu.vn/old-signature.svg";
        assertThatCode(() -> SignatureImages.requireValidOrKnown(legacy, null, legacy))
                .doesNotThrowAnyException();
        assertThatThrownBy(() -> SignatureImages.requireValidOrKnown(legacy, PNG))
                .isInstanceOf(AppException.class);
    }
}
