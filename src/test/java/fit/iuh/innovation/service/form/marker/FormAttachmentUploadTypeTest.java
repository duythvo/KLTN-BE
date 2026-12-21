package fit.iuh.innovation.service.form.marker;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

import fit.iuh.innovation.service.form.impl.FormAttachmentServiceImpl;
import fit.iuh.shared.configuration.StorageProperties;
import fit.iuh.shared.exception.MarkerTemplateValidationException;
import fit.iuh.shared.service.storage.FileStorageService;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

/**
 * SK-16: chỉ nhận tệp minh chứng có định dạng tài liệu / ảnh / nén; tệp chạy được bị từ chối, không
 * lưu.
 */
class FormAttachmentUploadTypeTest {
    @Test
    void rejectsExecutableWithoutStoringIt() throws Exception {
        var storage = mock(FileStorageService.class);
        var properties = new StorageProperties();
        properties.setPublicAppUrl("https://kltn.example");
        var service =
                new FormAttachmentServiceImpl(
                        storage, properties, "test-signing-key-test-signing-key");

        var error =
                assertThrows(
                        MarkerTemplateValidationException.class,
                        () ->
                                service.upload(
                                        new MockMultipartFile(
                                                "file",
                                                "virus_e2e.exe",
                                                "application/octet-stream",
                                                new byte[] {1})));
        assertTrue(
                error.getMessage().contains("Định dạng tệp không được hỗ trợ (.exe)"),
                error.getMessage());
        assertThrows(
                MarkerTemplateValidationException.class,
                () ->
                        service.upload(
                                new MockMultipartFile(
                                        "file",
                                        "khong-duoi",
                                        "application/octet-stream",
                                        new byte[] {1})));
        verify(storage, never()).store(any(java.io.InputStream.class), anyString(), anyString());

        assertNotNull(
                service.upload(
                                new MockMultipartFile(
                                        "file",
                                        "Minh_Chung.PDF",
                                        "application/pdf",
                                        new byte[] {1}))
                        .get("fileToken"));
    }
}
