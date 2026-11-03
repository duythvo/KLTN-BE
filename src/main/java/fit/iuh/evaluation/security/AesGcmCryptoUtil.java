package fit.iuh.evaluation.security;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;

/**
 * Utility mã hóa đối xứng mức trường (Field-level Encryption) sử dụng thuật toán AES-256-GCM
 * Tuân thủ Nghị định 13/2023/NĐ-CP về Bảo vệ dữ liệu cá nhân.
 */
public final class AesGcmCryptoUtil {

    private static final Logger log = LoggerFactory.getLogger(AesGcmCryptoUtil.class);
    private static final String ALGORITHM = "AES/GCM/NoPadding";
    private static final int GCM_IV_LENGTH = 12; // 96 bits chuẩn cho GCM
    private static final int GCM_TAG_LENGTH = 128; // 128 bits authentication tag
    private static final SecureRandom secureRandom = new SecureRandom();

    private AesGcmCryptoUtil() {}

    /**
     * Tạo SecretKey 256-bit chuẩn từ passphrase chuỗi.
     */
    public static SecretKey deriveKey(String masterKeyPassphrase) {
        try {
            MessageDigest sha = MessageDigest.getInstance("SHA-256");
            byte[] keyBytes = sha.digest(masterKeyPassphrase.getBytes(StandardCharsets.UTF_8));
            return new SecretKeySpec(keyBytes, "AES");
        } catch (Exception e) {
            throw new IllegalStateException("Không thể khởi tạo khóa mã hóa AES-256", e);
        }
    }

    /**
     * Mã hóa chuỗi văn bản bản rõ thành chuỗi Base64 (chứa IV + Ciphertext + Tag)
     */
    public static String encrypt(String plainText, SecretKey key) {
        if (plainText == null || plainText.isEmpty()) {
            return plainText;
        }
        try {
            byte[] iv = new byte[GCM_IV_LENGTH];
            secureRandom.nextBytes(iv);

            Cipher cipher = Cipher.getInstance(ALGORITHM);
            GCMParameterSpec parameterSpec = new GCMParameterSpec(GCM_TAG_LENGTH, iv);
            cipher.init(Cipher.ENCRYPT_MODE, key, parameterSpec);

            byte[] cipherText = cipher.doFinal(plainText.getBytes(StandardCharsets.UTF_8));

            ByteBuffer byteBuffer = ByteBuffer.allocate(iv.length + cipherText.length);
            byteBuffer.put(iv);
            byteBuffer.put(cipherText);

            return Base64.getEncoder().encodeToString(byteBuffer.array());
        } catch (Exception e) {
            log.error("Lỗi mã hóa dữ liệu nhạy cảm AES-GCM", e);
            throw new RuntimeException("Mã hóa thất bại", e);
        }
    }

    /**
     * Giải mã chuỗi Base64 về bản rõ.
     */
    public static String decrypt(String cipherTextBase64, SecretKey key) {
        if (cipherTextBase64 == null || cipherTextBase64.isEmpty()) {
            return cipherTextBase64;
        }
        try {
            byte[] decoded = Base64.getDecoder().decode(cipherTextBase64);
            if (decoded.length < GCM_IV_LENGTH) {
                throw new IllegalArgumentException("Dữ liệu bản mã không hợp lệ (kích thước quá ngắn)");
            }

            ByteBuffer byteBuffer = ByteBuffer.wrap(decoded);
            byte[] iv = new byte[GCM_IV_LENGTH];
            byteBuffer.get(iv);

            byte[] cipherText = new byte[byteBuffer.remaining()];
            byteBuffer.get(cipherText);

            Cipher cipher = Cipher.getInstance(ALGORITHM);
            GCMParameterSpec parameterSpec = new GCMParameterSpec(GCM_TAG_LENGTH, iv);
            cipher.init(Cipher.DECRYPT_MODE, key, parameterSpec);

            byte[] plainTextBytes = cipher.doFinal(cipherText);
            return new String(plainTextBytes, StandardCharsets.UTF_8);
        } catch (Exception e) {
            log.error("Lỗi giải mã dữ liệu nhạy cảm AES-GCM", e);
            throw new RuntimeException("Giải mã thất bại (dữ liệu có thể đã bị sửa đổi)", e);
        }
    }
}

