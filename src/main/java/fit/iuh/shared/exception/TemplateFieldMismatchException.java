package fit.iuh.shared.exception;

import lombok.Getter;

@Getter
public class TemplateFieldMismatchException extends RuntimeException {
    private final String templateId;
    private final String fieldKey;

    public TemplateFieldMismatchException(String templateId, String fieldKey, String message) {
        super(message);
        this.templateId = templateId;
        this.fieldKey = fieldKey;
    }
}
