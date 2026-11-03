package fit.iuh.evaluation.security;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;

/**
 * JPA Attribute Converter để tự động mã hóa AES-256-GCM các trường nhạy cảm 
 * khi lưu vào database và giải mã khi đọc lên Entity.
 */
@Component
@Converter
public class EncryptedStringConverter implements AttributeConverter<String, String> {

    private static SecretKey secretKey;

    public EncryptedStringConverter(
            @Value("${security.encryption.master-key:default_insecure_key_for_dev_must_override_2026}") String masterKey) {
        secretKey = AesGcmCryptoUtil.deriveKey(masterKey);
    }

    // Default constructor for JPA provider
    public EncryptedStringConverter() {
        if (secretKey == null) {
            secretKey = AesGcmCryptoUtil.deriveKey("default_insecure_key_for_dev_must_override_2026");
        }
    }

    @Override
    public String convertToDatabaseColumn(String attribute) {
        if (attribute == null) {
            return null;
        }
        return AesGcmCryptoUtil.encrypt(attribute, secretKey);
    }

    @Override
    public String convertToEntityAttribute(String dbData) {
        if (dbData == null) {
            return null;
        }
        return AesGcmCryptoUtil.decrypt(dbData, secretKey);
    }
}

