package fit.iuh.shared.exception;

import lombok.Getter;

/** Lỗi giá trị trường biểu mẫu không hợp lệ. */
@Getter
public class InvalidFieldValueException extends RuntimeException {
    private final String fieldKey;
    private final Object invalidValue;

    public InvalidFieldValueException(String fieldKey, Object invalidValue, String message) {
        super(message);
        this.fieldKey = fieldKey;
        this.invalidValue = invalidValue;
    }
}
