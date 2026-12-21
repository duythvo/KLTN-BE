package fit.iuh.shared.exception;

import fit.iuh.shared.dto.response.ApiResponse;
import java.util.Map;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.TypeMismatchException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AuthenticationServiceException;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;

/** Chuyển mọi exception thành ApiResponse lỗi với mã HTTP phù hợp. */
@ControllerAdvice
@Slf4j
public class GlobalExceptionHandler {
    @ExceptionHandler(MarkerTemplateValidationException.class)
    ResponseEntity<ApiResponse<?>> handleMarkerTemplateValidation(
            MarkerTemplateValidationException exception) {
        return ResponseEntity.unprocessableEntity()
                .body(
                        ApiResponse.builder()
                                .code(422)
                                .message(exception.getMessage())
                                .result(Map.of("issues", exception.getIssues()))
                                .build());
    }

    private static final String MIN_ATTRIBUTE = "min";

    @org.springframework.beans.factory.annotation.Value("${app.test-tools.enabled:false}")
    private boolean testTools;

    /**
     * 5 dòng stack đầu tiên thuộc code dự án (fit.iuh.*), vd
     * "VotingServiceImpl.pickTiedCstdcs:1083".
     */
    static java.util.List<String> firstAppFrames(Throwable t) {
        java.util.List<String> out = new java.util.ArrayList<>();
        for (Throwable c = t;
                c != null && out.size() < 5;
                c = c.getCause() == c ? null : c.getCause())
            for (StackTraceElement f : c.getStackTrace())
                if (f.getClassName().startsWith("fit.iuh.") && out.size() < 5)
                    out.add(
                            f.getClassName().substring(f.getClassName().lastIndexOf('.') + 1)
                                    + "."
                                    + f.getMethodName()
                                    + ":"
                                    + f.getLineNumber());
        return out;
    }

    @ExceptionHandler(value = Exception.class)
    ResponseEntity<ApiResponse> handlingRunTimeException(Exception exception) {
        // Lỗi request của framework (sai đường dẫn 404, thiếu tham số, sai method,
        // file quá lớn, sai enum/kiểu) giữ mã 4xx của chúng.
        HttpStatusCode clientStatus =
                exception instanceof ErrorResponse er
                        ? er.getStatusCode()
                        : exception instanceof TypeMismatchException
                                ? HttpStatus.BAD_REQUEST
                                : null;
        if (clientStatus != null && clientStatus.is4xxClientError()) {
            log.warn("Client request error: {}", exception.getMessage());
            String message =
                    clientStatus.value() == 404
                            ? "Không tìm thấy đường dẫn yêu cầu"
                            : clientStatus.value() == 413
                                    ? "Tệp vượt quá dung lượng cho phép"
                                    : "Yêu cầu không hợp lệ";
            return ResponseEntity.status(clientStatus)
                    .body(
                            ApiResponse.builder()
                                    .code(ErrorCode.INVALID_KEY.getCode())
                                    .message(message)
                                    .result(null)
                                    .build());
        }
        log.error("Exception: ", exception);

        ApiResponse<?> apiResponse =
                ApiResponse.builder()
                        .code(ErrorCode.UNCATEGORIZED_EXCEPTION.getCode())
                        // chỉ kèm tên lỗi (vd. LazyInitializationException)
                        // để biết loại lỗi; chi tiết vẫn chỉ nằm trong log server
                        .message(
                                ErrorCode.UNCATEGORIZED_EXCEPTION.getMessage()
                                        + " ("
                                        + exception.getClass().getSimpleName()
                                        + ")")
                        // server test (APP_TEST_TOOLS_ENABLED):
                        // kèm vị trí trong code của dự án để tìm lỗi mà không cần mở log
                        .result(testTools ? Map.of("at", firstAppFrames(exception)) : null)
                        .build();

        return ResponseEntity.status(ErrorCode.UNCATEGORIZED_EXCEPTION.getStatusCode())
                .body(apiResponse);
    }

    // Xử lý exception tự định nghĩa
    @ExceptionHandler(value = InvalidFieldValueException.class)
    ResponseEntity<ApiResponse<?>> handlingInvalidFieldValueException(
            InvalidFieldValueException exception) {
        log.warn(
                "Invalid field value for key '{}': {}",
                exception.getFieldKey(),
                exception.getMessage());
        ApiResponse<?> apiResponse =
                ApiResponse.builder()
                        .code(400)
                        .message(
                                "Giá trị không hợp lệ cho trường '"
                                        + exception.getFieldKey()
                                        + "': "
                                        + exception.getMessage())
                        .result(
                                Map.of(
                                        "field",
                                        exception.getFieldKey(),
                                        "invalidValue",
                                        String.valueOf(exception.getInvalidValue())))
                        .build();
        return ResponseEntity.badRequest().body(apiResponse);
    }

    @ExceptionHandler(value = AppException.class)
    ResponseEntity<ApiResponse<?>> handlingAppException(AppException exception) {
        ErrorCode errorCode = exception.getErrorCode();
        log.error(
                "AppException: code={}, message={}, exception={}",
                errorCode.getCode(),
                errorCode.getMessage(),
                exception.getMessage(),
                exception);

        String message =
                (exception.getMessage() != null && !exception.getMessage().isBlank())
                        ? exception.getMessage()
                        : errorCode.getMessage();

        ApiResponse<?> apiResponse =
                ApiResponse.builder()
                        .code(errorCode.getCode())
                        .message(message)
                        .result(null)
                        .build();

        return ResponseEntity.status(errorCode.getStatusCode()).body(apiResponse);
    }

    @ExceptionHandler(value = AccessDeniedException.class)
    ResponseEntity<ApiResponse<?>> handlingAccessDeniedException(AccessDeniedException exception) {
        ErrorCode errorCode = ErrorCode.UNAUTHORIZED;

        return ResponseEntity.status(errorCode.getStatusCode())
                .body(
                        ApiResponse.builder()
                                .code(errorCode.getCode())
                                .message(errorCode.getMessage())
                                .result(null)
                                .build());
    }

    @ExceptionHandler(value = AuthenticationServiceException.class)
    ResponseEntity<ApiResponse<?>> handlingAuthenticationServiceException(
            AuthenticationServiceException exception) {
        ErrorCode errorCode = ErrorCode.INVALID_SERIALIZED_TOKEN;

        return ResponseEntity.status(errorCode.getStatusCode())
                .body(
                        ApiResponse.builder()
                                .code(errorCode.getCode())
                                .message(errorCode.getMessage())
                                .result(null)
                                .build());
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<ApiResponse<?>> handleValidationExceptions(MethodArgumentNotValidException ex) {
        var fieldErrors = ex.getBindingResult().getFieldErrors();

        String errorMessage =
                fieldErrors.stream()
                        .map(
                                err -> {
                                    String field = err.getField();
                                    String message = err.getDefaultMessage();
                                    return String.format("%s: %s", field, message);
                                })
                        .reduce((first, second) -> first + "; " + second)
                        .orElse("Invalid request");

        log.error("Validation error - {} field(s) failed: {}", fieldErrors.size(), errorMessage);
        fieldErrors.forEach(
                err ->
                        log.error(
                                "  Field '{}': message: '{}'",
                                err.getField(),
                                err.getDefaultMessage()));

        String firstErrorMessage =
                fieldErrors.stream()
                        .findFirst()
                        .map(err -> err.getDefaultMessage())
                        .orElse("Invalid request");

        ApiResponse<?> apiResponse =
                ApiResponse.builder()
                        .code(ErrorCode.INVALID_KEY.getCode())
                        .message(firstErrorMessage)
                        .result(null)
                        .build();

        return ResponseEntity.badRequest().body(apiResponse);
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<ApiResponse<?>> handleHttpMessageNotReadableException(
            HttpMessageNotReadableException ex) {
        log.error("Invalid request body: ", ex);

        ApiResponse<?> apiResponse =
                ApiResponse.builder()
                        .code(ErrorCode.INVALID_KEY.getCode())
                        .message("Invalid request body format. Please check your request.")
                        .result(null)
                        .build();

        return ResponseEntity.badRequest().body(apiResponse);
    }

    @ExceptionHandler({
        OptimisticLockingFailureException.class,
        jakarta.persistence.OptimisticLockException.class
    })
    ResponseEntity<ApiResponse<?>> handleOptimisticLocking(Exception ex) {
        log.error("Optimistic locking failure: ", ex);

        ErrorCode errorCode = ErrorCode.CONCURRENT_MODIFICATION;

        return ResponseEntity.status(errorCode.getStatusCode())
                .body(
                        ApiResponse.builder()
                                .code(errorCode.getCode())
                                .message(errorCode.getMessage())
                                .result(null)
                                .build());
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    ResponseEntity<ApiResponse<?>> handlingDataIntegrityViolationException(
            DataIntegrityViolationException exception) {
        log.error("DataIntegrityViolationException: ", exception);
        String msg = ErrorCode.DATA_INTEGRITY_VIOLATION.getMessage();
        if (exception.getMessage() != null
                && exception.getMessage().contains("uk_review_score_member_innovation")) {
            // hai lần gửi đồng thời cùng vượt qua bước kiểm tra tồn tại
            msg = ErrorCode.INNOVATION_ALREADY_SCORING.getMessage();
        }
        ApiResponse<?> apiResponse =
                ApiResponse.builder()
                        .code(ErrorCode.DATA_INTEGRITY_VIOLATION.getCode())
                        .message(msg)
                        .result(null)
                        .build();
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(apiResponse);
    }

    private String mapAttribute(String message, Map<String, Object> attributes) {
        String minValue = String.valueOf(attributes.get(MIN_ATTRIBUTE));

        return message.replace("{" + MIN_ATTRIBUTE + "}", minValue);
    }
}
