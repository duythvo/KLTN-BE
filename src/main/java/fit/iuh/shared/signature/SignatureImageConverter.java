package fit.iuh.shared.signature;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

/** Cột ảnh chữ ký: DB giữ khoá file, entity vẫn là data URL (xem {@link SignatureStore}). */
@Converter
public class SignatureImageConverter implements AttributeConverter<String, String> {

    @Override
    public String convertToDatabaseColumn(String value) {
        return SignatureStore.toStored(value);
    }

    @Override
    public String convertToEntityAttribute(String value) {
        return SignatureStore.toDataUrl(value);
    }
}
