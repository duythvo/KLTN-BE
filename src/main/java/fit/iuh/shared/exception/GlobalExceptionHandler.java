package fit.iuh.shared.exception;

import fit.iuh.shared.dto.response.ApiResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AuthenticationServiceException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;

import java.util.Map;

@ControllerAdvice
@Slf4j
public class GlobalExceptionHandler {
    private static final String MIN_ATTRIBUTE = "min";

    @ExceptionHandler(value = Exception.class)
    ResponseEntity<ApiResponse> handlingRunTimeException(Exception exception) {
        log.error("Exception: ", exception);

        ApiResponse<?> apiResponse = ApiResponse.builder()
                .code(ErrorCode.UNCATEGORIZED_EXCEPTION.getCode())
                .message(exception.getClass().getName() + ": " + exception.getMessage())
                .result(null)
                .build();

        return ResponseEntity.badRequest().body(apiResponse);
    }

    // Xu ly custom exception
    @ExceptionHandler(value = AppException.class)
    ResponseEntity<ApiResponse<?>> handlingAppException(AppException exception) {
        ErrorCode errorCode = exception.getErrorCode();
        log.error(
                "AppException: code={}, message={}, exception={}",
                errorCode.getCode(),
                errorCode.getMessage(),
                exception.getMessage(),
                exception);

        String message = (exception.getMessage() != null && !exception.getMessage().isBlank())
                ? exception.getMessage()
                : errorCode.getMessage();

        ApiResponse<?> apiResponse = ApiResponse.builder()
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
                .body(ApiResponse.builder()
                        .code(errorCode.getCode())
                        .message(errorCode.getMessage())
                        .result(null)
                        .build());
    }

    @ExceptionHandler(value = AuthenticationServiceException.class)
    ResponseEntity<ApiResponse<?>> handlingAuthenticationServiceException(AuthenticationServiceException exception) {
        ErrorCode errorCode = ErrorCode.INVALID_SERIALIZED_TOKEN;

        return ResponseEntity.status(errorCode.getStatusCode())
                .body(ApiResponse.builder()
                        .code(errorCode.getCode())
                        .message(errorCode.getMessage())
                        .result(null)
                        .build());
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<ApiResponse<?>> handleValidationExceptions(MethodArgumentNotValidException ex) {
        var fieldErrors = ex.getBindingResult().getFieldErrors();

        String errorMessage = fieldErrors.stream()
                .map(err -> {
                    String field = err.getField();
                    String message = err.getDefaultMessage();
                    Object rejectedValue = err.getRejectedValue();
                    return String.format("%s: %s (rejected value: %s)", field, message, rejectedValue);
                })
                .reduce((first, second) -> first + "; " + second)
                .orElse("Invalid request");

        log.error("Validation error - {} field(s) failed: {}", fieldErrors.size(), errorMessage);
        fieldErrors.forEach(err -> log.error(
                "  Field '{}': rejected value '{}', message: '{}'",
                err.getField(),
                err.getRejectedValue(),
                err.getDefaultMessage()));

        String firstErrorMessage = fieldErrors.stream()
                .findFirst()
                .map(err -> err.getDefaultMessage())
                .orElse("Invalid request");

        ApiResponse<?> apiResponse = ApiResponse.builder()
                .code(ErrorCode.INVALID_KEY.getCode())
                .message(firstErrorMessage)
                .result(null)
                .build();

        return ResponseEntity.badRequest().body(apiResponse);
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<ApiResponse<?>> handleHttpMessageNotReadableException(HttpMessageNotReadableException ex) {
        log.error("Invalid request body: ", ex);

        ApiResponse<?> apiResponse = ApiResponse.builder()
                .code(ErrorCode.INVALID_KEY.getCode())
                .message("Invalid request body format. Please check your request.")
                .result(null)
                .build();

        return ResponseEntity.badRequest().body(apiResponse);
    }

    @ExceptionHandler({OptimisticLockingFailureException.class,
            jakarta.persistence.OptimisticLockException.class})
    ResponseEntity<ApiResponse<?>> handleOptimisticLocking(Exception ex) {
        log.error("Optimistic locking failure: ", ex);

        ErrorCode errorCode = ErrorCode.CONCURRENT_MODIFICATION;

        return ResponseEntity.status(errorCode.getStatusCode())
                .body(ApiResponse.builder()
                        .code(errorCode.getCode())
                        .message(errorCode.getMessage())
                        .result(null)
                        .build());
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    ResponseEntity<ApiResponse<?>> handlingDataIntegrityViolationException(DataIntegrityViolationException exception) {
        log.error("DataIntegrityViolationException: ", exception);
        String msg = "Dữ liệu đã tồn tại hoặc vi phạm ràng buộc dữ liệu trên hệ thống";
        if (exception.getMessage() != null && (exception.getMessage().contains("academic_year") || exception.getMessage().contains("idx_period_academic_year"))) {
            msg = "Năm học này đã có đợt đánh giá tồn tại trên hệ thống, vui lòng kiểm tra lại";
        }
        ApiResponse<?> apiResponse = ApiResponse.builder()
                .code(ErrorCode.PERIOD_ACADEMIC_YEAR_EXISTED.getCode())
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
