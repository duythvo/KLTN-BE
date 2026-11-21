package fit.iuh.evaluation.storage;

import fit.iuh.shared.exception.AppException;
import fit.iuh.shared.exception.ErrorCode;
import fit.iuh.shared.service.storage.FileStorageService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;
import org.springframework.mock.web.MockMultipartFile;

import java.io.InputStream;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("Lưu trữ tệp module Đánh giá (MinIO)")
class EvaluationFileStorageTest {
    @Mock FileStorageService storage;
    @InjectMocks EvaluationFileStorage files;

    private static final byte[] PDF = "%PDF-1.7 rest".getBytes();
    private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A};
    private static final byte[] EXE = {'M', 'Z', (byte) 0x90, 0x00};

    @Test
    @DisplayName("PDF hợp lệ → lưu vào evaluations/{đợt}/proxy-signatures/{uuid}_{tên} và trả về object key")
    void storesValidPdf() {
        when(storage.store(any(org.springframework.web.multipart.MultipartFile.class), anyString(), anyString()))
                .thenAnswer(inv -> inv.getArgument(1) + "/" + inv.getArgument(2));
        String key = files.storeProxySignature(new MockMultipartFile("file", "Chữ ký Nguyễn A.pdf", "application/pdf", PDF), "period-1");

        assertTrue(key.startsWith("evaluations/period-1/proxy-signatures/"), key);
        assertTrue(EvaluationFileStorage.isProxySignatureKey(key), key);
        assertEquals("Chữ_ký_Nguyễn_A.pdf", EvaluationFileStorage.displayName(key));
    }

    @Test
    @DisplayName("TC-F1: tệp .exe đổi tên thành .pdf bị từ chối (sai chữ ký đầu tệp)")
    void rejectsRenamedExecutable() {
        AppException e = assertThrows(AppException.class, () ->
                files.storeProxySignature(new MockMultipartFile("file", "scan.pdf", "application/pdf", EXE), "period-1"));
        assertTrue(e.getMessage().contains("không đúng định dạng"), e.getMessage());
        verifyNoInteractions(storage);
    }

    @Test
    @DisplayName("Chỉ nhận PDF / JPG / PNG; PNG hợp lệ được nhận")
    void extensionWhitelist() {
        assertThrows(AppException.class, () -> EvaluationFileStorage.validate(new MockMultipartFile("file", "scan.docx", null, PDF)));
        assertThrows(AppException.class, () -> EvaluationFileStorage.validate(new MockMultipartFile("file", "noext", null, PDF)));
        assertEquals("scan.png", EvaluationFileStorage.validate(new MockMultipartFile("file", "scan.PNG", null, PNG)));
    }

    @Test
    @DisplayName("Tệp rỗng hoặc vượt 10 MB bị từ chối")
    void sizeLimits() {
        assertThrows(AppException.class, () -> EvaluationFileStorage.validate(new MockMultipartFile("file", "a.pdf", null, new byte[0])));
        byte[] big = new byte[(int) EvaluationFileStorage.MAX_SIGNATURE_BYTES + 1];
        System.arraycopy(PDF, 0, big, 0, PDF.length);
        assertThrows(AppException.class, () -> EvaluationFileStorage.validate(new MockMultipartFile("file", "a.pdf", null, big)));
    }

    @Test
    @DisplayName("Đường dẫn chứa ../ trong tên tệp bị làm sạch; đợt đánh giá không hợp lệ bị từ chối")
    void sanitizesNames() {
        assertEquals("evil.pdf", EvaluationFileStorage.validate(new MockMultipartFile("file", "../../etc/evil.pdf", null, PDF)));
        assertThrows(AppException.class, () ->
                files.storeProxySignature(new MockMultipartFile("file", "a.pdf", null, PDF), "../other"));
    }

    @Test
    @DisplayName("Chỉ chấp nhận object key do hệ thống cấp (không nhận URL hay đường dẫn khác)")
    void proxyKeyFormat() {
        assertTrue(EvaluationFileStorage.isProxySignatureKey(
                "evaluations/p1/proxy-signatures/123e4567-e89b-12d3-a456-426614174000_scan.pdf"));
        assertFalse(EvaluationFileStorage.isProxySignatureKey("https://storage.iuh.edu.vn/signatures/scan.pdf"));
        assertFalse(EvaluationFileStorage.isProxySignatureKey("templates/evaluation/danh_gia_thang_chuan.xlsx"));
        assertFalse(EvaluationFileStorage.isProxySignatureKey(
                "evaluations/p1/proxy-signatures/123e4567-e89b-12d3-a456-426614174000_../../x.pdf"));
        assertFalse(EvaluationFileStorage.isProxySignatureKey(null));
    }

    @Test
    @DisplayName("File mẫu: có trên MinIO thì trả về bản MinIO")
    void templateFromStorage() {
        Resource onMinio = new ByteArrayResource(new byte[]{1});
        when(storage.loadAsResource(EvaluationFileStorage.MONTHLY_TEMPLATE_KEY)).thenReturn(onMinio);
        assertSame(onMinio, files.monthlyRatingTemplate());
        verify(storage, never()).store(any(InputStream.class), anyString(), anyString());
    }

    @Test
    @DisplayName("File mẫu: chưa có trên MinIO → đưa bản classpath lên MinIO và trả bản classpath")
    void templateSeededFromClasspath() throws Exception {
        when(storage.loadAsResource(EvaluationFileStorage.MONTHLY_TEMPLATE_KEY)).thenThrow(new AppException(ErrorCode.MINIO_OBJECT_NOT_FOUND));
        Resource r = files.monthlyRatingTemplate();

        assertInstanceOf(ClassPathResource.class, r);
        assertTrue(r.exists(), "file mẫu phải có trong classpath");
        assertTrue(r.contentLength() > 0);
        verify(storage).store(any(InputStream.class), eq("templates/evaluation"), eq("danh_gia_thang_chuan.xlsx"));
    }

    @Test
    @DisplayName("File mẫu: MinIO lỗi cả khi ghi → vẫn trả bản classpath, không ném lỗi")
    void templateFallbackWhenStorageDown() {
        when(storage.loadAsResource(anyString())).thenThrow(new AppException(ErrorCode.MINIO_OBJECT_NOT_FOUND));
        when(storage.store(any(InputStream.class), anyString(), anyString())).thenThrow(new AppException(ErrorCode.MINIO_UPLOAD_FAILED));
        assertInstanceOf(ClassPathResource.class, files.monthlyRatingTemplate());
    }
}
