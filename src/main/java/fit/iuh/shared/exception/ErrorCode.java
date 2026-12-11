package fit.iuh.shared.exception;

import lombok.Getter;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;

@Getter
public enum ErrorCode {

    ADMIN_SELF_MODIFICATION(4001, "Không thể khóa hoặc thay đổi quyền quản trị của chính mình", HttpStatus.CONFLICT),
    ADMIN_INVALID_ROLE(4002, "Vai trò không hợp lệ hoặc danh sách vai trò trống", HttpStatus.BAD_REQUEST),
    BACKUP_FAILED(4003, "Sao lưu thất bại. Kiểm tra cấu hình và nhật ký máy chủ", HttpStatus.SERVICE_UNAVAILABLE),
    BACKUP_NOT_FOUND(4004, "Bản sao lưu không tồn tại", HttpStatus.NOT_FOUND),
    BACKUP_BUSY(4005, "Đang có tác vụ sao lưu, vui lòng thử lại sau", HttpStatus.CONFLICT),
    UNIT_ADMIN_EXISTED(4006, "Khoa đã có Quản trị viên khoa. Gỡ vai trò của người cũ trước khi gán người mới", HttpStatus.CONFLICT),
    UNIT_ADMIN_NEEDS_DEPARTMENT(4007, "Quản trị viên khoa phải thuộc một khoa", HttpStatus.BAD_REQUEST),
    RESTORE_UPLOAD_INVALID(4008, "Tệp tải lên không hợp lệ hoặc bị gián đoạn. Vui lòng chọn lại tệp ZIP sao lưu", HttpStatus.BAD_REQUEST),
    RESTORE_EMPTY(4009, "Tệp ZIP không chứa kho tệp (thư mục storage/). Hãy dùng bản sao lưu loại Kho tệp hoặc CSDL và kho tệp", HttpStatus.BAD_REQUEST),
    RESTORE_UNSUPPORTED(4010, "Chỉ hỗ trợ khôi phục khi máy chủ dùng MinIO", HttpStatus.CONFLICT),
    RESTORE_FAILED(4011, "Khôi phục kho tệp thất bại. Kiểm tra nhật ký máy chủ", HttpStatus.SERVICE_UNAVAILABLE),

    UNCATEGORIZED_EXCEPTION(9999, "Lỗi không xác định", HttpStatus.INTERNAL_SERVER_ERROR),
    INVALID_KEY(1001, "Lỗi không xác định", HttpStatus.BAD_REQUEST),
    USER_EXISTED(1002, "Người dùng đã tồn tại", HttpStatus.BAD_REQUEST),
    USERNAME_INVALID(1003, "Tên người dùng phải có ít nhất {min} ký tự", HttpStatus.BAD_REQUEST),
    INVALID_PASSWORD(1004, "Mật khẩu phải có ít nhất {min} ký tự", HttpStatus.BAD_REQUEST),
    USER_NOT_EXISTED(1005, "Người dùng không tồn tại", HttpStatus.NOT_FOUND),
    UNAUTHENTICATED(1006, "Chưa xác thực", HttpStatus.UNAUTHORIZED),
    LOGIN_TOO_MANY_ATTEMPTS(1990, "Đăng nhập sai quá nhiều lần, vui lòng thử lại sau 15 phút", HttpStatus.TOO_MANY_REQUESTS),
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
    CONFLICT_OF_INTEREST(1022, "Tác giả và đồng tác giả không được chấm sáng kiến của mình", HttpStatus.BAD_REQUEST),
    COUNCIL_MEMBER_INVALID(1023, "Hội đồng phải có tối thiểu 3 thành viên bao gồm 1 Chủ tịch, 1 Thư ký và các Ủy viên", HttpStatus.BAD_REQUEST),
    INVALID_INNOVATION_STATUS(1024, "Sáng kiến không ở trạng thái hợp lệ để phân công vào hội đồng", HttpStatus.BAD_REQUEST),
    INVALID_INNOVATION_ROUND(1025, "Sáng kiến không thuộc đợt đăng ký của hội đồng", HttpStatus.BAD_REQUEST),
    INVALID_INNOVATION_DEPARTMENT(1026, "Sáng kiến không thuộc đơn vị/khoa của hội đồng cấp Khoa", HttpStatus.BAD_REQUEST),
    COUNCIL_CODE_EXISTED(1027, "Mã hội đồng đã tồn tại", HttpStatus.BAD_REQUEST),
    COUNCIL_INNOVATION_ALREADY_ASSIGNED(1028, "Sáng kiến đã được phân công vào hội đồng này", HttpStatus.BAD_REQUEST),
    COUNCIL_STATUS_INVALID(1029, "Trạng thái hội đồng không hợp lệ cho thao tác này", HttpStatus.BAD_REQUEST),
    INNOVATION_NOT_ASSIGNED_TO_COUNCIL(1030, "Sáng kiến chưa được phân công vào hội đồng này", HttpStatus.BAD_REQUEST),
    SCORE_OUT_OF_RANGE(1031, "Điểm thực tế phải nằm trong khoảng từ 0 đến 100", HttpStatus.BAD_REQUEST),
    COUNCIL_COMPLETED_CANNOT_MODIFY(1032, "Hội đồng đã kết thúc, không thể thực hiện thao tác này", HttpStatus.BAD_REQUEST),
    DUPLICATE_ROLE_IN_COUNCIL(1033, "Hội đồng đã có thành viên giữ vai trò này", HttpStatus.BAD_REQUEST),
    COUNCIL_MEMBER_HAS_SCORES(1034, "Thành viên đã có điểm chấm, không thể gỡ khỏi hội đồng", HttpStatus.BAD_REQUEST),
    COUNCIL_INNOVATION_ASSIGNED_ELSEWHERE(1035, "Sáng kiến đã được phân công vào hội đồng khác cùng cấp và cùng đợt", HttpStatus.BAD_REQUEST),
    DUPLICATE_INNOVATION_IN_REQUEST(1036, "Danh sách sáng kiến bị trùng lặp", HttpStatus.BAD_REQUEST),
    COUNCIL_MEMBER_ROLE_NOT_ALLOWED(1037, "Người dùng không có vai trò thành viên hội đồng", HttpStatus.BAD_REQUEST),
    COUNCIL_MEMBER_DEPARTMENT_MISMATCH(1038, "Thành viên hội đồng cấp Khoa phải thuộc cùng khoa với hội đồng", HttpStatus.BAD_REQUEST),
    COUNCIL_FINISH_AT_INVALID(1039, "Thời gian kết thúc hội đồng phải ở tương lai", HttpStatus.BAD_REQUEST),
    COUNCIL_STATUS_TRANSITION_INVALID(1040, "Không thể chuyển trạng thái hội đồng theo chuỗi này", HttpStatus.BAD_REQUEST),
    COUNCIL_INNOVATION_NOT_ALL_SCORED(1041, "Còn sáng kiến chưa được tất cả thành viên hội đồng chấm điểm", HttpStatus.BAD_REQUEST),
    COUNCIL_HAS_NO_INNOVATION(1042, "Hội đồng chưa được phân công sáng kiến nào", HttpStatus.BAD_REQUEST),
    INNOVATION_ALREADY_DECIDED(1043, "Sáng kiến đã được quyết định trước đó", HttpStatus.BAD_REQUEST),
    SCORE_NOT_EXISTED(1044, "Phiếu chấm điểm không tồn tại", HttpStatus.NOT_FOUND),
    SCORE_ACCESS_DENIED(1045, "Bạn không có quyền thao tác trên phiếu chấm này", HttpStatus.FORBIDDEN),
    COUNCIL_NOT_COMPLETED(1046, "Hội đồng phải ở trạng thái đã kết thúc mới được ra quyết định", HttpStatus.BAD_REQUEST),
    COUNCIL_ACCESS_DENIED(1047, "Bạn không có quyền truy cập hội đồng này", HttpStatus.FORBIDDEN),
    COUNCIL_MANAGE_DENIED(1048, "Bạn không có quyền quản lý hội đồng này", HttpStatus.FORBIDDEN),
    CONCURRENT_MODIFICATION(1049, "Dữ liệu vừa được người khác thay đổi, vui lòng thử lại", HttpStatus.CONFLICT),
    COUNCIL_DEPARTMENT_SCOPE_DENIED(1050, "Bạn chỉ được thao tác trong phạm vi khoa của mình", HttpStatus.FORBIDDEN),
    OLD_PASSWORD_INCORRECT(1051, "Mật khẩu hiện tại không chính xác", HttpStatus.BAD_REQUEST),
    PASSWORD_SAME_AS_OLD(1052, "Mật khẩu mới không được trùng với mật khẩu hiện tại", HttpStatus.BAD_REQUEST),
    COUNCIL_SCHEDULE_INVALID(1053, "Ngày bắt đầu làm việc của hội đồng phải trước hoặc bằng ngày kết thúc", HttpStatus.BAD_REQUEST),
    COUNCIL_SCHEDULE_OUT_OF_PHASE(1054, "Thời gian làm việc của hội đồng phải nằm trọn trong giai đoạn chấm điểm tương ứng của đợt sáng kiến", HttpStatus.BAD_REQUEST),
    COUNCIL_SCORING_PHASE_NOT_FOUND(1055, "Đợt sáng kiến chưa cấu hình giai đoạn chấm điểm cho cấp hội đồng này", HttpStatus.BAD_REQUEST),
    COUNCIL_OUTSIDE_WORKING_SCHEDULE(1056, "Hôm nay nằm ngoài thời gian làm việc của hội đồng", HttpStatus.BAD_REQUEST),
    COUNCIL_MEMBER_USER_DISABLED(1057, "Tài khoản đã bị khóa/vô hiệu hóa, không thể thêm vào hội đồng", HttpStatus.BAD_REQUEST),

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
    INNOVATION_ROUND_CANNOT_BE_EDITED(2012, "Chỉ đợt sáng kiến ở trạng thái Nháp mới được chỉnh sửa hoặc kích hoạt", HttpStatus.BAD_REQUEST),

    ROUND_DATES_INVALID(2013, "Ngày bắt đầu và kết thúc đợt là bắt buộc; ngày kết thúc phải sau ngày bắt đầu", HttpStatus.BAD_REQUEST),
    ROUND_PHASES_REQUIRED(2014, "Đợt sáng kiến phải có đủ ba loại giai đoạn: nộp hồ sơ, chấm điểm và công bố", HttpStatus.BAD_REQUEST),
    PHASE_DETAILS_INVALID(2015, "Giai đoạn phải có tên, loại, thứ tự liên tiếp và cấp hội đồng khi chấm điểm", HttpStatus.BAD_REQUEST),
    PHASE_DATES_INVALID(2016, "Ngày giai đoạn phải đầy đủ, bắt đầu không sau kết thúc và nằm trong thời gian của đợt", HttpStatus.BAD_REQUEST),
    PHASE_DATES_OVERLAP(2017, "Giai đoạn kế tiếp phải bắt đầu sau ngày kết thúc giai đoạn trước", HttpStatus.BAD_REQUEST),
    PHASE_DEADLINE_INVALID(2018, "Chỉ giai đoạn nộp hồ sơ được đặt deadline hoặc cho nộp quá hạn; chỉ được có một deadline và deadline không cho phép nộp quá hạn", HttpStatus.BAD_REQUEST),
    SUBMISSION_WINDOW_CLOSED(2019, "Đợt chưa mở, chưa đến thời gian nộp hoặc đã hết hạn nộp hồ sơ", HttpStatus.BAD_REQUEST),
    SCORING_WINDOW_CLOSED(2020, "Chỉ được tạo, sửa hoặc xóa phiếu chấm trong giai đoạn chấm điểm đúng cấp hội đồng; giai đoạn công bố đã khóa chấm điểm", HttpStatus.BAD_REQUEST),
    PHASE_SEQUENCE_INVALID(2021, "Thứ tự giai đoạn phải là nộp hồ sơ, chấm Khoa, chấm Trường, sau đó công bố", HttpStatus.BAD_REQUEST),
    PUBLICATION_WINDOW_CLOSED(2025, "Chỉ được công bố kết quả trong giai đoạn công bố của đợt đang mở", HttpStatus.BAD_REQUEST),
    INNOVATION_ROUND_REQUIRED(2022, "Vui lòng chọn đợt sáng kiến trước khi tạo, lưu hoặc nộp hồ sơ", HttpStatus.BAD_REQUEST),
    INNOVATION_ROUND_AMBIGUOUS(2023, "Có nhiều đợt đang tiếp nhận sáng kiến, vui lòng chọn rõ đợt", HttpStatus.BAD_REQUEST),
    INNOVATION_ROUND_DUPLICATE_NAME(2027, "Đã có đợt cùng tên trong năm học này", HttpStatus.CONFLICT),
    INNOVATION_ROUND_DATES_OVERLAP(2028, "Thời gian đợt trùng với một đợt khác", HttpStatus.CONFLICT),
    INNOVATION_NOT_DRAFT(2026, "Sáng kiến đã được nộp — chỉ nộp được sáng kiến đang ở trạng thái Bản nháp", HttpStatus.BAD_REQUEST),
    ROUND_PHASE_CONFLICTS_WITH_COUNCIL(2024, "Không thể đổi giai đoạn chấm điểm: có hội đồng đang hoạt động sẽ nằm ngoài khoảng thời gian mới. Hãy điều chỉnh lịch hội đồng trước", HttpStatus.CONFLICT),

    // ── MinIO / Storage error codes (2050+) ─────────────────────────────────
    MINIO_UPLOAD_FAILED(2050, "Lỗi lưu file lên MinIO", HttpStatus.INTERNAL_SERVER_ERROR),
    MINIO_OBJECT_NOT_FOUND(2051, "File không tìm thấy trong object storage", HttpStatus.NOT_FOUND),
    MINIO_PRESIGN_FAILED(2052, "Không thể tạo presigned URL", HttpStatus.INTERNAL_SERVER_ERROR),

    // ── Template versioning & run-level field errors (2060+) ─────────────────
    TEMPLATE_VERSION_NOT_FOUND(2060, "Phiên bản template không tồn tại", HttpStatus.NOT_FOUND),
    TEMPLATE_FIELD_INVALID_OFFSET(2061, "Offset trường vượt quá độ dài văn bản trong run", HttpStatus.BAD_REQUEST),
    TEMPLATE_FIELD_OVERLAP(2062, "Trường mới chồng lấp với trường đã tồn tại", HttpStatus.BAD_REQUEST),
    TEMPLATE_RUN_NOT_FOUND(2063, "Run hoặc đoạn văn bản không tồn tại tại vị trí đã chỉ định", HttpStatus.BAD_REQUEST),

    // ── Evaluation & Emulation error codes (3000+) ───────────────────────────
    PERIOD_NOT_FOUND(3001, "Đợt đánh giá không tồn tại", HttpStatus.NOT_FOUND),
    PERIOD_ALREADY_OPEN(3002, "Đã có đợt đánh giá đang mở", HttpStatus.BAD_REQUEST),
    PERIOD_STATUS_INVALID(3003, "Chuyển trạng thái đợt đánh giá không hợp lệ", HttpStatus.BAD_REQUEST),
    PERIOD_DEADLINE_EXCEEDED(3004, "Đã quá hạn chót nộp hồ sơ đánh giá", HttpStatus.BAD_REQUEST),
    USER_NOT_FOUND(3005, "Không tìm thấy người dùng", HttpStatus.NOT_FOUND),
    INVALID_REQUEST(3006, "Yêu cầu không hợp lệ", HttpStatus.BAD_REQUEST),
    INTERNAL_SERVER_ERROR(3007, "Lỗi xử lý nội bộ hệ thống", HttpStatus.INTERNAL_SERVER_ERROR),
    RULE_SET_NOT_FOUND(3008, "Không tìm thấy bộ quy tắc của đợt đánh giá", HttpStatus.NOT_FOUND),
    UNIT_EVALUATION_NOT_FOUND(3009, "Không tìm thấy hồ sơ đánh giá chất lượng đơn vị", HttpStatus.NOT_FOUND),
    EMULATION_DOSSIER_NOT_FOUND(3010, "Không tìm thấy hồ sơ thi đua của đơn vị", HttpStatus.NOT_FOUND),
    CEILING_15_PERCENT_EXCEEDED(3011, "Vượt quá chỉ tiêu trần 15% CSTĐCS khi chưa có văn bản giải trình", HttpStatus.BAD_REQUEST),
    RATING_CAP_VIOLATED(3012, "Mức tự xếp loại của đơn vị vượt quá trần do có nhân sự bị kỷ luật", HttpStatus.BAD_REQUEST),
    PERIOD_ACADEMIC_YEAR_EXISTED(3013, "Năm học này đã có đợt đánh giá tồn tại trên hệ thống, vui lòng kiểm tra lại", HttpStatus.BAD_REQUEST),
    DECISION_ALREADY_ISSUED(3014, "Đợt đánh giá này đã có quyết định khen thưởng được ban hành", HttpStatus.BAD_REQUEST),
    COUNCIL_REVIEW_NOT_FOUND(3015, "Không tìm thấy kết quả thẩm định của Hội đồng cấp Trường", HttpStatus.NOT_FOUND),
    EMULATION_DECISION_NOT_FOUND(3016, "Không tìm thấy quyết định khen thưởng của đợt đánh giá", HttpStatus.NOT_FOUND),
    SCHOOL_CEILING_20_PERCENT_EXCEEDED(3017, "Tổng số lượng Chiến sĩ thi đua cơ sở vượt quá trần 20% toàn trường theo quy chế CV 882", HttpStatus.BAD_REQUEST),
    /** Danh sách bình xét đã chốt: thay đổi điểm tháng cần Phòng TC-HC xác nhận rõ ràng (giao diện hỏi lại rồi gửi allowAfterFreeze=true). */
    RATINGS_AFTER_LIST_FROZEN(3018, "Danh sách bình xét đã chốt — thay đổi điểm tháng cần xác nhận", HttpStatus.CONFLICT);



    private final int code;
    private final String message;
    private final HttpStatusCode statusCode;

    ErrorCode (int code, String message, HttpStatusCode statusCode) {
        this.code = code;
        this.message = message;
        this.statusCode = statusCode;
    }
}
