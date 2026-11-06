package fit.iuh.shared.exception;

import lombok.Getter;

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
