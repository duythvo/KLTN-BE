package fit.iuh.innovation.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import fit.iuh.innovation.entity.InnovationDecision;
import fit.iuh.innovation.repository.innovation.InnovationDecisionRepository;
import fit.iuh.innovation.service.innovation.DecisionFileService;
import fit.iuh.innovation.service.innovation.impl.DecisionFileServiceImpl;
import fit.iuh.shared.configuration.StorageProperties;
import fit.iuh.shared.exception.AppException;
import fit.iuh.shared.service.storage.FileStorageService;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

class DecisionFileServiceTest {
    final InnovationDecisionRepository repository = mock(InnovationDecisionRepository.class);
    final FileStorageService storage = mock(FileStorageService.class);
    final DecisionFileService service =
            new DecisionFileServiceImpl(repository, storage, new StorageProperties());
    final InnovationDecision decision = InnovationDecision.builder().id("d1").build();

    DecisionFileServiceTest() {
        when(repository.findById("d1")).thenReturn(Optional.of(decision));
        when(storage.store(any(java.io.InputStream.class), anyString(), anyString()))
                .thenAnswer(a -> a.getArgument(1) + "/" + a.getArgument(2));
    }

    @Test
    void storesPdfAndKeepsOldFileWhileARoundCopyStillUsesIt() {
        decision.setDecisionFilePath("decisions/old/a.pdf");
        when(repository.existsByDecisionFilePathAndIdNot("decisions/old/a.pdf", "d1"))
                .thenReturn(true);
        String name =
                service.upload(
                        "d1",
                        new MockMultipartFile(
                                "file", "QĐ 142.pdf", "application/pdf", "%PDF-1.7 x".getBytes()));
        assertEquals("QĐ 142.pdf", name);
        assertTrue(
                decision.getDecisionFilePath().startsWith("decisions/")
                        && decision.getDecisionFilePath().endsWith("/QĐ 142.pdf"));
        verify(storage, never()).delete(anyString());
    }

    @Test
    void deletesOldFileWhenNoOtherDecisionUsesIt() {
        decision.setDecisionFilePath("decisions/old/a.pdf");
        service.remove("d1");
        assertNull(decision.getDecisionFilePath());
        verify(storage).delete("decisions/old/a.pdf");
    }

    @Test
    void rejectsNonPdf() {
        assertThrows(
                AppException.class,
                () ->
                        service.upload(
                                "d1",
                                new MockMultipartFile(
                                        "file",
                                        "a.pdf",
                                        "application/pdf",
                                        "not a pdf".getBytes())));
        assertThrows(
                AppException.class,
                () ->
                        service.upload(
                                "d1",
                                new MockMultipartFile(
                                        "file",
                                        "a.docx",
                                        "application/pdf",
                                        "%PDF-1.7".getBytes())));
        verify(storage, never()).store(any(java.io.InputStream.class), anyString(), anyString());
    }
}
