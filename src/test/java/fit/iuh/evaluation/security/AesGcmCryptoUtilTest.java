package fit.iuh.evaluation.security;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import javax.crypto.SecretKey;

import static org.junit.jupiter.api.Assertions.*;

class AesGcmCryptoUtilTest {

    private final SecretKey key = AesGcmCryptoUtil.deriveKey("test_secret_passphrase_for_testing_aes_256");

    @Test
    @DisplayName("Mã hóa và giải mã chuỗi bản rõ phải bảo toàn 100% nội dung gốc")
    void testEncryptAndDecrypt_Success() {
        String sensitiveData = "Cán bộ có tiền sử bệnh tim, hoàn cảnh kinh tế gia đình thuộc diện khó khăn";

        String cipherText = AesGcmCryptoUtil.encrypt(sensitiveData, key);

        assertNotNull(cipherText);
        assertNotEquals(sensitiveData, cipherText);
        assertFalse(cipherText.contains("bệnh tim"));

        String decryptedData = AesGcmCryptoUtil.decrypt(cipherText, key);
        assertEquals(sensitiveData, decryptedData);
    }

    @Test
    @DisplayName("Hai lần mã hóa cùng một chuỗi phải sinh ra hai ciphertext khác nhau nhờ random IV")
    void testRandomIv_DifferentCiphertext() {
        String data = "Dữ liệu nhạy cảm Mẫu 09";

        String cipher1 = AesGcmCryptoUtil.encrypt(data, key);
        String cipher2 = AesGcmCryptoUtil.encrypt(data, key);

        assertNotEquals(cipher1, cipher2);
        assertEquals(data, AesGcmCryptoUtil.decrypt(cipher1, key));
        assertEquals(data, AesGcmCryptoUtil.decrypt(cipher2, key));
    }

    @Test
    @DisplayName("Giải mã bằng sai khóa phải ném ngoại lệ bảo mật")
    void testDecrypt_WrongKey_ThrowsException() {
        String data = "Thông tin lương và thu nhập cá nhân";
        String cipherText = AesGcmCryptoUtil.encrypt(data, key);

        SecretKey wrongKey = AesGcmCryptoUtil.deriveKey("completely_wrong_passphrase_attacker");

        assertThrows(RuntimeException.class, () -> AesGcmCryptoUtil.decrypt(cipherText, wrongKey));
    }

    @Test
    @DisplayName("Xử lý an toàn với chuỗi null hoặc rỗng")
    void testNullAndEmptyHandling() {
        assertNull(AesGcmCryptoUtil.encrypt(null, key));
        assertNull(AesGcmCryptoUtil.decrypt(null, key));
        assertEquals("", AesGcmCryptoUtil.encrypt("", key));
        assertEquals("", AesGcmCryptoUtil.decrypt("", key));
    }
}

