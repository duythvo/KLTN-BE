package fit.iuh.innovation.service.form.marker;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import fit.iuh.innovation.dto.request.form.*;
import fit.iuh.innovation.entity.*;
import fit.iuh.innovation.repository.form.*;
import fit.iuh.innovation.service.form.FormAttachmentService;
import fit.iuh.innovation.service.form.SdtFillService;
import fit.iuh.innovation.service.form.impl.MarkerDocumentServiceImpl;
import fit.iuh.shared.configuration.StorageProperties;
import fit.iuh.shared.exception.MarkerTemplateValidationException;
import fit.iuh.shared.service.storage.FileStorageService;
import java.security.MessageDigest;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ByteArrayResource;
import tools.jackson.databind.ObjectMapper;

class MarkerDocumentSourcesTest {
    @Test
    void openingAndDownloadingResolveAgainWithPinnedVersionAndRequiredSourcesBlockOutput()
            throws Exception {
        var versions = mock(TemplateVersionRepository.class);
        var storage = mock(FileStorageService.class);
        var resolver = mock(TemplateSourceResolver.class);
        var fill = mock(SdtFillService.class);
        var attachments = mock(FormAttachmentService.class);
        var service =
                new MarkerDocumentServiceImpl(
                        versions,
                        mock(GeneratedDocumentRepository.class),
                        storage,
                        new StorageProperties(),
                        new ObjectMapper(),
                        fill,
                        attachments);
        service.setSourceResolver(resolver);
        var template = FormTemplate.builder().id("template").build();
        byte[] compiled = "compiled layout".getBytes();
        var version =
                TemplateVersion.builder()
                        .id("pinned-v1")
                        .formTemplate(template)
                        .engineVersion("v3")
                        .fieldsV2Json("[]")
                        .compiledFilePath("pinned.docx")
                        .compiledSha256(
                                HexFormat.of()
                                        .formatHex(
                                                MessageDigest.getInstance("SHA-256")
                                                        .digest(compiled)))
                        .build();
        var document =
                GeneratedDocument.builder()
                        .id("saved")
                        .formTemplate(template)
                        .templateVersion(version)
                        .inputValuesJson("{}")
                        .sourceContextJson("{\"roundId\":\"round\"}")
                        .docxFilePath("stale.docx")
                        .build();
        var context = new SourceContext(null, "round", null, Map.of());
        when(resolver.fields(version)).thenReturn(List.of());
        when(resolver.dynamic(anyList())).thenReturn(true);
        when(versions.findById("pinned-v1")).thenReturn(Optional.of(version));
        when(storage.loadAsResource("pinned.docx")).thenReturn(new ByteArrayResource(compiled));
        when(attachments.resolve(anyList(), anyMap())).thenAnswer(i -> i.getArgument(1));
        when(fill.fill(any(), anyList(), anyMap(), anyBoolean(), anyBoolean(), anyBoolean()))
                .thenAnswer(i -> i.getArgument(2).toString().getBytes());
        when(resolver.resolve(eq(version), anyMap(), any()))
                .thenReturn(
                        new TemplateSourceResolver.Resolved(
                                Map.of("name", "First"), context, List.of(), List.of()),
                        new TemplateSourceResolver.Resolved(
                                Map.of("name", "Updated"), context, List.of(), List.of()),
                        new TemplateSourceResolver.Resolved(
                                Map.of(),
                                context,
                                List.of(
                                        new TemplateSourceResolver.Issue(
                                                "score", "Missing score", true)),
                                List.of()));
        assertEquals("First", service.savedInputOf(document).values().get("name"));
        assertTrue(
                new String(service.currentOutput(document).getContentAsByteArray())
                        .contains("Updated"));
        assertThrows(
                MarkerTemplateValidationException.class, () -> service.currentOutput(document));
        verify(storage, never()).loadAsResource("stale.docx");
        verify(versions, times(2)).findById("pinned-v1");
    }
}
