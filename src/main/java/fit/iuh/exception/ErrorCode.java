package fit.iuh.exception;

import lombok.Getter;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;

@Getter
public enum ErrorCode {

    UNCATEGORIZED_EXCEPTION(9999, "Lỗi không xác định", HttpStatus.INTERNAL_SERVER_ERROR),
    INVALID_KEY(1001, "Lỗi không xác định", HttpStatus.BAD_REQUEST),
    USER_EXISTED(1002, "Người dùng đã tồn tại", HttpStatus.BAD_REQUEST),
    USERNAME_INVALID(1003, "Tên người dùng phải có ít nhất {min} ký tự", HttpStatus.BAD_REQUEST),
    INVALID_PASSWORD(1004, "Mật khẩu phải có ít nhất {min} ký tự", HttpStatus.BAD_REQUEST),
    USER_NOT_EXISTED(1005, "Người dùng không tồn tại", HttpStatus.NOT_FOUND),
    UNAUTHENTICATED(1006, "Chưa xác thực", HttpStatus.UNAUTHORIZED),
    UNAUTHORIZED(1007, "Bạn không có quyền truy cập", HttpStatus.FORBIDDEN),
    INVALID_DOB(1008, "Tuổi của bạn phải ít nhất {min}", HttpStatus.BAD_REQUEST),
    INVALID_CREDENTIALS(1009, "Thông tin đăng nhập không hợp lệ, vui lòng thử lại", HttpStatus.BAD_REQUEST),
    PASSWORD_EXISTED(1010, "Mật khẩu đã tồn tại", HttpStatus.BAD_REQUEST),
    INVALID_SERIALIZED_TOKEN(1011, "Token không hợp lệ (unsecured/JWS/JWE)", HttpStatus.BAD_REQUEST),
    DEPARTMENT_EXISTED(1012, "Phòng ban/khoa đã tồn tại", HttpStatus.BAD_REQUEST),
    DEPARTMENT_NOT_EXISTED(1013, "Phòng ban/khoa không tồn tại", HttpStatus.NOT_FOUND),
    COUNCIL_NOT_EXISTED(1014, "Hội đồng không tồn tại", HttpStatus.NOT_FOUND),
    COUNCIL_MEMBER_NOT_EXISTED(1015, "Thành viên hội đồng không tồn tại", HttpStatus.NOT_FOUND),
    INNOVATION_NOT_EXISTED(1016, "Sáng kiến không tồn tại", HttpStatus.NOT_FOUND),
    ROLE_NOT_ALLOWED(1017, "Vai trò không phù hợp cho thao tác này", HttpStatus.BAD_REQUEST),
    DUPLICATE_COUNCIL_MEMBER(1018, "Thành viên đã tồn tại trong hội đồng", HttpStatus.BAD_REQUEST),
    INNOVATION_ALREADY_SCORING(1019, "Sáng kiến đã được chấm điểm bởi thành viên này", HttpStatus.BAD_REQUEST),
    COUNCIL_EXISTED(1020, "Hội đồng đã tồn tại", HttpStatus.BAD_REQUEST),
    INNOVATION_ROUND_NOT_ACTIVE(1021, "Chỉ được tạo hội đồng khi đang có đợt sáng kiến", HttpStatus.BAD_REQUEST),

    // ── Template Management error codes (2xxx) ──────────────────────────────
    TEMPLATE_NOT_FOUND(2001, "Mẫu biểu không tồn tại", HttpStatus.NOT_FOUND),
    TEMPLATE_INVALID_FILE(2002, "File template phải có định dạng .docx", HttpStatus.BAD_REQUEST),
    TEMPLATE_NO_PLACEHOLDERS(2003, "Không tìm thấy placeholder nào trong template", HttpStatus.BAD_REQUEST),
    TEMPLATE_FIELD_NOT_FOUND(2004, "Trường biểu mẫu không tồn tại", HttpStatus.NOT_FOUND),
    TEMPLATE_ALREADY_ACTIVE(2005, "Template đã được kích hoạt", HttpStatus.BAD_REQUEST),
    TEMPLATE_FILE_UPLOAD_FAILED(2006, "Lỗi upload file template", HttpStatus.INTERNAL_SERVER_ERROR),
    DOCUMENT_GENERATION_FAILED(2007, "Lỗi tạo tài liệu", HttpStatus.INTERNAL_SERVER_ERROR),
    DOCUMENT_NOT_FOUND(2008, "Tài liệu không tồn tại", HttpStatus.NOT_FOUND),
    TEMPLATE_FIELD_REQUIRED(2009, "Trường bắt buộc chưa được điền", HttpStatus.BAD_REQUEST),
    INNOVATION_ROUND_NOT_FOUND(2010, "Đợt sáng kiến không tồn tại", HttpStatus.NOT_FOUND),
    INNOVATION_NOT_FOUND(2011, "Sáng kiến không tồn tại", HttpStatus.NOT_FOUND),

    // ── MinIO / Storage error codes (2050+) ─────────────────────────────────
    MINIO_UPLOAD_FAILED(2050, "Lỗi lưu file lên MinIO", HttpStatus.INTERNAL_SERVER_ERROR),
    MINIO_OBJECT_NOT_FOUND(2051, "File không tìm thấy trong object storage", HttpStatus.NOT_FOUND),
    MINIO_PRESIGN_FAILED(2052, "Không thể tạo presigned URL", HttpStatus.INTERNAL_SERVER_ERROR),

    // ── Template versioning & run-level field errors (2060+) ─────────────────
    TEMPLATE_VERSION_NOT_FOUND(2060, "Phiên bản template không tồn tại", HttpStatus.NOT_FOUND),
    TEMPLATE_FIELD_INVALID_OFFSET(2061, "Offset trường vượt quá độ dài văn bản trong run", HttpStatus.BAD_REQUEST),
    TEMPLATE_FIELD_OVERLAP(2062, "Trường mới chồng lấp với trường đã tồn tại", HttpStatus.BAD_REQUEST),
    TEMPLATE_RUN_NOT_FOUND(2063, "Run hoặc đoạn văn bản không tồn tại tại vị trí đã chỉ định", HttpStatus.BAD_REQUEST);



    private final int code;
    private final String message;
    private final HttpStatusCode statusCode;

    ErrorCode (int code, String message, HttpStatusCode statusCode) {
        this.code = code;
        this.message = message;
        this.statusCode = statusCode;
    }
}
