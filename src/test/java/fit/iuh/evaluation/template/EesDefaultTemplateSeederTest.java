package fit.iuh.evaluation.template;

import fit.iuh.innovation.entity.FormTemplate;
import fit.iuh.innovation.entity.TemplateVersion;
import fit.iuh.innovation.repository.form.FormTemplateRepository;
import fit.iuh.innovation.repository.form.TemplateVersionRepository;
import fit.iuh.innovation.service.form.FormTemplateService;
import fit.iuh.shared.exception.AppException;
import fit.iuh.shared.exception.ErrorCode;
import fit.iuh.shared.service.storage.FileStorageService;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** Mỗi lần khởi động: chức năng thiếu mẫu / mẫu thiếu file trên MinIO được dựng lại; mẫu dùng tốt và mẫu người dùng giữ nguyên. */
class EesDefaultTemplateSeederTest {
    final EesDefaultTemplates defaults = mock(EesDefaultTemplates.class);
    final FormTemplateRepository templates = mock(FormTemplateRepository.class);
    final TemplateVersionRepository versions = mock(TemplateVersionRepository.class);
    final FormTemplateService service = mock(FormTemplateService.class);
    final FileStorageService storage = mock(FileStorageService.class);
    final EesDefaultTemplateSeeder seeder = new EesDefaultTemplateSeeder(new EesDataCatalog(), defaults, templates, versions, service, storage);

    void bound(String id, String createdBy, boolean filesOnMinio) {
        when(defaults.boundId("MAU_01")).thenReturn(id);
        when(templates.findById(id)).thenReturn(Optional.of(FormTemplate.builder().id(id).createdBy(createdBy).build()));
        when(versions.findTopByFormTemplateIdOrderByVersionNumberDesc(id))
                .thenReturn(Optional.of(TemplateVersion.builder().compiledFilePath("c.docx").originalFilePath("o.docx").build()));
        if (filesOnMinio) when(storage.loadAsResource(anyString())).thenReturn(new ByteArrayResource(new byte[]{1}));
        else when(storage.loadAsResource(anyString())).thenThrow(new AppException(ErrorCode.MINIO_OBJECT_NOT_FOUND));
    }

    @Test void aFunctionWithoutTemplateGetsTheDefaultOne() {
        ReflectionTestUtils.setField(seeder, "mode", "auto"); ReflectionTestUtils.setField(seeder, "eesEnabled", true);
        assertTrue(seeder.ensure("MAU_01"));
        verify(defaults).create("MAU_01", true);
    }

    @Test void aUsableTemplateIsKeptEvenIfTheSystemMadeIt() {
        ReflectionTestUtils.setField(seeder, "mode", "auto"); ReflectionTestUtils.setField(seeder, "eesEnabled", true);
        bound("t1", "system", true);
        assertFalse(seeder.ensure("MAU_01"));
        verify(defaults, never()).create(anyString(), anyBoolean());
    }

    @Test void aSystemTemplateWithFilesMissingOnMinioIsRebuilt() {
        ReflectionTestUtils.setField(seeder, "mode", "auto"); ReflectionTestUtils.setField(seeder, "eesEnabled", true);
        bound("t1", "system", false);
        assertTrue(seeder.ensure("MAU_01"));
        verify(service).deleteTemplate("t1");
        verify(defaults).create("MAU_01", true);
    }

    @Test void aUserTemplateIsNeverDeleted() {
        ReflectionTestUtils.setField(seeder, "mode", "replace"); ReflectionTestUtils.setField(seeder, "eesEnabled", true);
        bound("t1", "admin", true);
        assertFalse(seeder.ensure("MAU_01"), "người dùng soạn, dùng tốt: giữ");
        bound("t2", "admin", false);
        assertTrue(seeder.ensure("MAU_01"), "thiếu file: gắn mẫu mặc định thay thế");
        verify(service, never()).deleteTemplate(anyString());
    }
}
