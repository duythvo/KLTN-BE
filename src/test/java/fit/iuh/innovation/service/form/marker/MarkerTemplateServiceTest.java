package fit.iuh.innovation.service.form.marker;

import fit.iuh.shared.configuration.StorageProperties;
import fit.iuh.innovation.dto.request.form.MarkerTemplateUploadRequest;
import fit.iuh.innovation.entity.*;
import fit.iuh.shared.entity.*;
import fit.iuh.shared.exception.*;
import fit.iuh.innovation.repository.form.*;
import fit.iuh.innovation.repository.innovation.InnovationRoundRepository;
import fit.iuh.shared.service.storage.FileStorageService;
import org.junit.jupiter.api.*;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.support.*;
import tools.jackson.databind.ObjectMapper;

import java.io.InputStream;
import java.security.MessageDigest;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class MarkerTemplateServiceTest {
    final FormTemplateRepository templates = mock(FormTemplateRepository.class);
    final TemplateVersionRepository versions = mock(TemplateVersionRepository.class);
    final FileStorageService storage = mock(FileStorageService.class);
    final List<TemplateVersion> saved = new ArrayList<>();
    final Map<String, byte[]> objects = new HashMap<>();
    final TemplateFieldRepository legacyFields=mock(TemplateFieldRepository.class);
    final MarkerTemplateService service = new MarkerTemplateService(templates, versions, mock(InnovationRoundRepository.class), storage, new StorageProperties(), new ObjectMapper(), new MarkerTemplateValidator(), legacyFields, new fit.iuh.innovation.service.form.sdt.SdtTemplateValidator(new MarkerTemplateValidator(), new fit.iuh.innovation.service.form.sdt.SdtInspector()), new fit.iuh.innovation.service.form.sdt.MarkerToSdtMigrator());
    FormTemplate template;

    @BeforeEach void setup() throws Exception {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken("admin", "unused"));
        when(templates.save(any())).thenAnswer(i -> { template = i.getArgument(0); if (template.getId() == null) template.setId("template-1"); return template; });
        when(templates.saveAndFlush(any())).thenAnswer(i -> i.getArgument(0));
        when(templates.findForMarkerUpdate("template-1")).thenAnswer(i -> Optional.ofNullable(template));
        when(templates.existsById("template-1")).thenReturn(true);
        when(versions.saveAndFlush(any())).thenAnswer(i -> { TemplateVersion v = i.getArgument(0); v.setId("version-" + (saved.size() + 1)); saved.add(v); return v; });
        when(versions.findTopByFormTemplateIdOrderByVersionNumberDesc("template-1")).thenAnswer(i -> saved.isEmpty() ? Optional.empty() : Optional.of(saved.getLast()));
        when(versions.findByFormTemplateIdOrderByVersionNumberDesc("template-1")).thenAnswer(i -> saved.reversed());
        when(versions.findById(anyString())).thenAnswer(i -> saved.stream().filter(v -> v.getId().equals(i.getArgument(0))).findFirst());
        when(storage.store(any(InputStream.class), eq(""), anyString())).thenAnswer(i -> { String key=i.getArgument(2); objects.put(key, ((InputStream)i.getArgument(0)).readAllBytes()); return key; });
        when(storage.loadAsResource(anyString())).thenAnswer(i -> new ByteArrayResource(objects.get(i.getArgument(0))));
        doAnswer(i -> { objects.remove(i.getArgument(0)); return null; }).when(storage).delete(anyString());
    }
    @AfterEach void cleanup() {
        SecurityContextHolder.clearContext();
        if (TransactionSynchronizationManager.isSynchronizationActive()) TransactionSynchronizationManager.clearSynchronization();
    }
    MarkerTemplateUploadRequest metadata() throws Exception {
        return new MarkerTemplateUploadRequest("Two signatures", null, null, null, null, "v2", 1, MarkerTemplateValidatorTest.fields("two-signatures"));
    }
    MockMultipartFile file(String name, String kind) throws Exception {
        return new MockMultipartFile(kind, name + ".docx", "application/vnd.openxmlformats-officedocument.wordprocessingml.document", MarkerTemplateValidatorTest.fixture("two-signatures", kind + ".docx"));
    }
    @Test void savesOriginalBytesHashesSchemaAndBothImmutableVersions() throws Exception {
        var first = service.create(metadata(), file("source", "original"), file("compiled", "compiled"));
        assertEquals("v2", first.version().engineVersion());
        byte[] original = file("source", "original").getBytes();
        assertArrayEquals(original, objects.get(first.version().originalFilePath()));
        assertEquals(HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(original)), first.version().originalSha256());
        assertEquals("signature", first.version().fieldsV2Json().get(0).path("type").asText());
        var second = service.addVersion("template-1", metadata(), file("source", "original"), file("compiled", "compiled"));
        assertEquals(2, second.version().versionNumber());
        assertNotEquals(first.version().originalFilePath(), second.version().originalFilePath());
        assertEquals(4, objects.size());
        assertArrayEquals(original, service.download("template-1", first.version().id(), "original").getInputStream().readAllBytes());
        assertEquals(2, service.listVersions("template-1").size());
    }
    /** A v3 template (v2 created, then upgraded): the state "Lưu" in the v3 editor starts from. */
    TemplateVersion v3Template() throws Exception {
        service.create(metadata(), file("source", "original"), file("compiled", "compiled"));
        when(templates.findById("template-1")).thenAnswer(i -> Optional.ofNullable(template));
        service.upgradeToV3("template-1", false);
        return saved.getLast();
    }
    MarkerTemplateUploadRequest v3Metadata(TemplateVersion from, String originalSha256) throws Exception {
        var fields = Arrays.asList(new ObjectMapper().readValue(from.getFieldsV2Json(), fit.iuh.innovation.dto.request.form.MarkerFieldSchema[].class));
        return new MarkerTemplateUploadRequest("Two signatures", null, null, null, null, "v3", 2, fields, originalSha256);
    }
    MockMultipartFile stored(String key, String part) {
        return new MockMultipartFile(part, part + ".docx", "application/vnd.openxmlformats-officedocument.wordprocessingml.document", objects.get(key));
    }
    @Test void v3SaveWithoutTheUnchangedOriginalReusesItAndUploadsOnlyTheCompiledFile() throws Exception {
        var v3 = v3Template();
        int before = objects.size();
        var next = service.addVersion("template-1", v3Metadata(v3, v3.getOriginalSha256()), null, stored(v3.getCompiledFilePath(), "compiled"));
        assertEquals(v3.getOriginalFilePath(), next.version().originalFilePath(), "file gốc dùng lại, không tải lên lần nữa");
        assertEquals(v3.getOriginalSha256(), next.version().originalSha256());
        assertEquals(before + 1, objects.size(), "chỉ thêm file compiled");
        assertNotNull(objects.get(next.version().compiledFilePath()));
    }
    @Test void v3SaveWithAnotherOriginalHashIsRefusedBeforeAnyUpload() throws Exception {
        var v3 = v3Template();
        int before = objects.size();
        clearInvocations(storage);
        var ex = assertThrows(MarkerTemplateValidationException.class, () -> service.addVersion("template-1", v3Metadata(v3, "0".repeat(64)), null, stored(v3.getCompiledFilePath(), "compiled")));
        assertTrue(ex.getMessage().contains("gửi lại file gốc"));
        verify(storage, never()).store(any(InputStream.class), anyString(), anyString());
        assertEquals(before, objects.size());
    }
    @Test void aFailingDatabaseWriteDeletesTheFilesItWouldHaveReferenced() throws Exception {
        doThrow(new IllegalStateException("insert failed")).when(versions).saveAndFlush(any());
        assertThrows(IllegalStateException.class, () -> service.create(metadata(), file("source", "original"), file("compiled", "compiled")));
        assertTrue(objects.isEmpty(), "không còn file mồ côi: " + objects.keySet());
    }
    @Test void etagIsTheStoredHashOfTheVersionFile() throws Exception {
        var created = service.create(metadata(), file("source", "original"), file("compiled", "compiled"));
        assertEquals("\"" + created.version().originalSha256() + "\"", service.etag("template-1", created.version().id(), "original"));
        assertNull(service.etag("other-template", created.version().id(), "original"));
    }
    @Test void upgradesV2ToV3AsANewVersionAndKeepsTheV2History() throws Exception {
        service.create(metadata(), file("source", "original"), file("compiled", "compiled"));
        when(templates.findById("template-1")).thenAnswer(i -> Optional.ofNullable(template));
        var report = service.upgradeToV3("template-1", true);
        assertNull(report.version(), "chạy thử không lưu");
        assertEquals(1, saved.size());
        assertTrue(report.convertedMarkers() >= 2);
        var upgraded = service.upgradeToV3("template-1", false);
        assertEquals("v3", upgraded.version().engineVersion());
        assertEquals(2, upgraded.version().versionNumber());
        assertTrue(saved.getFirst().getArchived(), "phiên bản v2 vẫn còn trong lịch sử");
        assertArrayEquals(objects.get(saved.getFirst().getOriginalFilePath()), objects.get(saved.getLast().getOriginalFilePath()), "giữ nguyên file Word gốc");
        String compiled = documentXml(objects.get(saved.getLast().getCompiledFilePath()));
        assertTrue(compiled.contains("w:val=\"kltn:") && !compiled.contains("{{"));
        assertThrows(MarkerTemplateValidationException.class, () -> service.upgradeToV3("template-1", false), "đã là v3");
    }
    static String documentXml(byte[] docx) throws Exception {
        try (var zip = new java.util.zip.ZipInputStream(new java.io.ByteArrayInputStream(docx))) {
            for (var e = zip.getNextEntry(); e != null; e = zip.getNextEntry())
                if (e.getName().equals("word/document.xml")) return new String(zip.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
        }
        return "";
    }
    @Test void rejectsSchemaBeforeCreatingRowsOrObjects() throws Exception {
        var invalid = new MarkerTemplateUploadRequest("Invalid", null, null, null, null, "v2", 1, List.of(MarkerTemplateValidatorTest.field("missing", "text")));
        assertThrows(MarkerTemplateValidationException.class, () -> service.create(invalid, file("source", "original"), file("compiled", "compiled")));
        verifyNoInteractions(templates, storage);
    }
    @Test void removesBothNewObjectsOnStorageFailure() throws Exception {
        when(storage.store(any(InputStream.class), eq(""), endsWith("/compiled.docx"))).thenThrow(new AppException(ErrorCode.MINIO_UPLOAD_FAILED));
        assertThrows(AppException.class, () -> service.create(metadata(), file("source", "original"), file("compiled", "compiled")));
        assertTrue(objects.isEmpty()); verify(versions, never()).saveAndFlush(any());
    }
    @Test void rollbackCleansFilesButCommitKeepsThem() throws Exception {
        TransactionSynchronizationManager.initSynchronization();
        service.create(metadata(), file("source", "original"), file("compiled", "compiled"));
        assertEquals(2, objects.size());
        var rollback = TransactionSynchronizationManager.getSynchronizations();
        rollback.forEach(s -> s.afterCompletion(TransactionSynchronization.STATUS_ROLLED_BACK));
        assertTrue(objects.isEmpty());
        TransactionSynchronizationManager.clearSynchronization();
        TransactionSynchronizationManager.initSynchronization();
        service.create(metadata(), file("source", "original"), file("compiled", "compiled"));
        TransactionSynchronizationManager.getSynchronizations().forEach(s -> s.afterCompletion(TransactionSynchronization.STATUS_COMMITTED));
        assertEquals(2, objects.size());
    }
    @Test void versionDownloadCannotCrossTemplateBoundary() throws Exception {
        var created = service.create(metadata(), file("source", "original"), file("compiled", "compiled"));
        assertThrows(AppException.class, () -> service.download("other-template", created.version().id(), "original"));
        assertThrows(MarkerTemplateValidationException.class, () -> service.download("template-1", created.version().id(), "other"));
    }
    @Test void historicalNullEngineRemainsV1AndCannotBeUpgradedImplicitly() throws Exception {
        var historical = TemplateVersion.builder().engineVersion(null).build();
        assertEquals("v1", TemplateEngines.resolve(historical));
        assertDoesNotThrow(() -> TemplateEngines.requireLegacy(historical));
        template = FormTemplate.builder().id("template-1").build();
        saved.add(historical);
        assertThrows(MarkerTemplateValidationException.class, () -> service.addVersion("template-1", metadata(), file("source", "original"), file("compiled", "compiled")));
        verifyNoInteractions(storage);
    }
    @Test void explicitUpgradePreservesOldFileFieldsAndRecordsIgnoredNames()throws Exception{
        template=FormTemplate.builder().id("template-1").name("Legacy").build();
        template.getFields().add(FormField.builder().fieldKey("nguoi_lap").label("Người lập").build());
        template.getFields().add(FormField.builder().fieldKey("old_unused").label("Old").build());
        var old=TemplateVersion.builder().id("legacy-version").versionNumber(1).formTemplate(template).fileKey("legacy.docx").engineVersion(null).build();saved.add(old);
        byte[] legacy=file("source","original").getBytes();objects.put("legacy.docx",legacy);
        assertThrows(MarkerTemplateValidationException.class,()->service.upgrade("template-1",metadata(),file("source","original"),file("compiled","compiled"),false,List.of()));
        assertThrows(MarkerTemplateValidationException.class,()->service.upgrade("template-1",metadata(),file("source","original"),file("compiled","compiled"),true,List.of()));
        var result=service.upgrade("template-1",metadata(),file("source","original"),file("compiled","compiled"),true,List.of("old_unused"));
        assertEquals(2,result.version().versionNumber());assertTrue(old.getArchived());assertEquals("legacy.docx",old.getFileKey());assertArrayEquals(legacy,objects.get("legacy.docx"));
        assertEquals(2,template.getFields().size());assertEquals("nguoi_lap",result.version().migrationReport().path("preservedNames").get(0).asText());
        assertEquals("old_unused",result.version().migrationReport().path("ignoredNames").get(0).asText());
        assertArrayEquals(legacy,service.download("template-1","legacy-version","legacy").getInputStream().readAllBytes());
    }
}
