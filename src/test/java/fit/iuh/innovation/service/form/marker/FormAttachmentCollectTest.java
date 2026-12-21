package fit.iuh.innovation.service.form.marker;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;

import fit.iuh.innovation.service.form.FormAttachmentService;
import fit.iuh.innovation.service.form.impl.FormAttachmentServiceImpl;
import fit.iuh.shared.configuration.StorageProperties;
import fit.iuh.shared.service.storage.FileStorageService;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

/** Tab "Tài liệu": files the author attached are read back from the saved form values. */
class FormAttachmentCollectTest {
    FormAttachmentService service() {
        var properties = new StorageProperties();
        properties.setPublicAppUrl("https://kltn.example");
        return new FormAttachmentServiceImpl(
                mock(FileStorageService.class), properties, "test-signing-key-test-signing-key");
    }

    @Test
    void collectsSignedFilesFromFieldsAndTablesOnce() {
        var service = service();
        var a =
                service.upload(
                        new MockMultipartFile(
                                "file", "minh-chung.pdf", "application/pdf", new byte[] {1}));
        var b =
                service.upload(
                        new MockMultipartFile("file", "anh.png", "image/png", new byte[] {2}));
        Map<String, Object> values =
                Map.of(
                        "ho_ten",
                        "Nguyễn Văn A",
                        "minh_chung",
                        List.of(a),
                        "bang",
                        List.of(Map.of("tep", List.of(b, a))));
        var files = service.collect(values);
        assertEquals(2, files.size());
        assertTrue(
                files.stream()
                        .anyMatch(
                                f ->
                                        f.get("fileName").equals("minh-chung.pdf")
                                                && f.get("fileToken").equals(a.get("fileToken"))));
        assertTrue(files.stream().anyMatch(f -> f.get("fileName").equals("anh.png")));
    }

    @Test
    void skipsAlteredLinks() {
        var service = service();
        var a =
                service.upload(
                        new MockMultipartFile("file", "x.pdf", "application/pdf", new byte[] {1}));
        var forged =
                Map.of(
                        "fileKey",
                        "attachments/00000000-0000-0000-0000-000000000000/khac.pdf",
                        "fileToken",
                        a.get("fileToken"));
        assertTrue(
                service.collect(List.of(forged, Map.of("fileToken", "abc.def", "fileKey", "k")))
                        .isEmpty());
    }
}
