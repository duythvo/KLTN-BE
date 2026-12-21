package fit.iuh.innovation.service.form.marker;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import fit.iuh.innovation.dto.request.form.MarkerFieldSchema;
import fit.iuh.innovation.dto.request.form.MarkerTemplateUploadRequest;
import fit.iuh.innovation.entity.*;
import fit.iuh.innovation.repository.form.*;
import fit.iuh.innovation.repository.innovation.InnovationRoundRepository;
import fit.iuh.innovation.service.form.MarkerTemplateService;
import fit.iuh.innovation.service.form.impl.MarkerTemplateServiceImpl;
import fit.iuh.innovation.service.form.sdt.SdtInspector;
import fit.iuh.innovation.service.form.sdt.SdtTemplateValidator;
import fit.iuh.shared.configuration.StorageProperties;
import fit.iuh.shared.exception.*;
import fit.iuh.shared.service.storage.FileStorageService;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.*;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.support.*;
import tools.jackson.databind.ObjectMapper;

/**
 * Saving v3 templates: files first, one short transaction, cleanup on failure; templates of removed
 * engines are refused.
 */
class MarkerTemplateServiceTest {
    final FormTemplateRepository templates = mock(FormTemplateRepository.class);
    final TemplateVersionRepository versions = mock(TemplateVersionRepository.class);
    final FileStorageService storage = mock(FileStorageService.class);
    final List<TemplateVersion> saved = new ArrayList<>();
    final Map<String, byte[]> objects = new HashMap<>();
    final MarkerTemplateService service =
            new MarkerTemplateServiceImpl(
                    templates,
                    versions,
                    mock(InnovationRoundRepository.class),
                    storage,
                    new StorageProperties(),
                    new ObjectMapper(),
                    new SdtTemplateValidator(new MarkerTemplateValidator(), new SdtInspector()));
    FormTemplate template;

    @BeforeEach
    void setup() {
        SecurityContextHolder.getContext()
                .setAuthentication(
                        new UsernamePasswordAuthenticationToken(
                                "admin",
                                "unused",
                                org.springframework.security.core.authority.AuthorityUtils
                                        .createAuthorityList("ROLE_ADMIN")));
        when(templates.save(any()))
                .thenAnswer(
                        i -> {
                            template = i.getArgument(0);
                            if (template.getId() == null) template.setId("template-1");
                            return template;
                        });
        when(templates.findForMarkerUpdate("template-1"))
                .thenAnswer(i -> Optional.ofNullable(template));
        when(templates.existsById("template-1")).thenReturn(true);
        when(versions.saveAndFlush(any()))
                .thenAnswer(
                        i -> {
                            TemplateVersion v = i.getArgument(0);
                            v.setId("version-" + (saved.size() + 1));
                            saved.add(v);
                            return v;
                        });
        when(versions.findTopByFormTemplateIdOrderByVersionNumberDesc("template-1"))
                .thenAnswer(i -> saved.isEmpty() ? Optional.empty() : Optional.of(saved.getLast()));
        when(versions.findByFormTemplateIdOrderByVersionNumberDesc("template-1"))
                .thenAnswer(i -> saved.reversed());
        when(versions.findById(anyString()))
                .thenAnswer(
                        i ->
                                saved.stream()
                                        .filter(v -> v.getId().equals(i.getArgument(0)))
                                        .findFirst());
        when(storage.store(any(InputStream.class), eq(""), anyString()))
                .thenAnswer(
                        i -> {
                            String key = i.getArgument(2);
                            objects.put(key, ((InputStream) i.getArgument(0)).readAllBytes());
                            return key;
                        });
        when(storage.loadAsResource(anyString()))
                .thenAnswer(i -> new ByteArrayResource(objects.get(i.getArgument(0))));
        doAnswer(
                        i -> {
                            objects.remove(i.getArgument(0));
                            return null;
                        })
                .when(storage)
                .delete(anyString());
    }

    @AfterEach
    void cleanup() {
        SecurityContextHolder.clearContext();
        if (TransactionSynchronizationManager.isSynchronizationActive())
            TransactionSynchronizationManager.clearSynchronization();
    }

    // ---- a small v3 template: "Họ và tên" and "Đơn vị" as Word content controls

    static String control(String key) {
        return "<w:sdt><w:sdtPr><w:alias w:val=\""
                + key
                + "\"/><w:tag w:val=\"kltn:"
                + key
                + "\"/><w:text/></w:sdtPr>"
                + "<w:sdtContent><w:r><w:t>["
                + key
                + "]</w:t></w:r></w:sdtContent></w:sdt>";
    }

    static byte[] docx(String bodyXml) throws Exception {
        String document =
                "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
                        + "<w:document xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\"><w:body>"
                        + bodyXml
                        + "<w:p/></w:body></w:document>";
        String types =
                "<?xml version=\"1.0\" encoding=\"UTF-8\"?><Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\">"
                        + "<Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/>"
                        + "<Default Extension=\"xml\" ContentType=\"application/xml\"/>"
                        + "<Override PartName=\"/word/document.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml\"/></Types>";
        String rels =
                "<?xml version=\"1.0\" encoding=\"UTF-8\"?><Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">"
                        + "<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument\" Target=\"word/document.xml\"/></Relationships>";
        try (var out = new ByteArrayOutputStream();
                var zip = new ZipOutputStream(out)) {
            for (var e :
                    List.of(
                            new String[] {"[Content_Types].xml", types},
                            new String[] {"_rels/.rels", rels},
                            new String[] {"word/document.xml", document})) {
                zip.putNextEntry(new ZipEntry(e[0]));
                zip.write(e[1].getBytes(StandardCharsets.UTF_8));
                zip.closeEntry();
            }
            zip.finish();
            return out.toByteArray();
        }
    }

    static MarkerFieldSchema field(String name) {
        return new MarkerFieldSchema(
                name, name, "text", null, null, null, null, null, null, null, 1.0);
    }

    MarkerTemplateUploadRequest metadata(String originalSha256) {
        return new MarkerTemplateUploadRequest(
                "Phiếu đề nghị",
                null,
                null,
                null,
                null,
                "v3",
                2,
                List.of(field("ho_va_ten"), field("don_vi")),
                originalSha256);
    }

    MarkerTemplateUploadRequest metadata() {
        return metadata(null);
    }

    MockMultipartFile original() throws Exception {
        return new MockMultipartFile(
                "original",
                "phieu.docx",
                "application/octet-stream",
                docx(
                        "<w:p><w:r><w:t xml:space=\"preserve\">Họ và tên: ....</w:t></w:r></w:p><w:p><w:r><w:t xml:space=\"preserve\">Đơn vị: ....</w:t></w:r></w:p>"));
    }

    MockMultipartFile compiled() throws Exception {
        return new MockMultipartFile(
                "compiled",
                "compiled.docx",
                "application/octet-stream",
                docx(
                        "<w:p><w:r><w:t xml:space=\"preserve\">Họ và tên: </w:t></w:r>"
                                + control("ho_va_ten")
                                + "</w:p>"
                                + "<w:p><w:r><w:t xml:space=\"preserve\">Đơn vị: </w:t></w:r>"
                                + control("don_vi")
                                + "</w:p>"));
    }

    MockMultipartFile stored(String key) {
        return new MockMultipartFile(
                "compiled", "compiled.docx", "application/octet-stream", objects.get(key));
    }

    // ---- tests

    @Test
    void savesOriginalBytesHashesSchemaAndImmutableVersions() throws Exception {
        var first = service.create(metadata(), original(), compiled());
        assertEquals("v3", first.version().engineVersion());
        byte[] originalBytes = original().getBytes();
        assertArrayEquals(originalBytes, objects.get(first.version().originalFilePath()));
        assertEquals(
                HexFormat.of()
                        .formatHex(MessageDigest.getInstance("SHA-256").digest(originalBytes)),
                first.version().originalSha256());
        assertEquals("ho_va_ten", first.version().fieldsV2Json().get(0).path("name").asText());
        var second = service.addVersion("template-1", metadata(), original(), compiled());
        assertEquals(2, second.version().versionNumber());
        assertTrue(saved.getFirst().getArchived(), "phiên bản trước vẫn còn trong lịch sử");
        assertEquals(4, objects.size());
        assertArrayEquals(
                originalBytes,
                service.download("template-1", first.version().id(), "original")
                        .getInputStream()
                        .readAllBytes());
        assertEquals(2, service.listVersions("template-1").size());
    }

    @Test
    void saveWithoutTheUnchangedOriginalReusesItAndUploadsOnlyTheCompiledFile() throws Exception {
        var first = service.create(metadata(), original(), compiled());
        int before = objects.size();
        var next =
                service.addVersion(
                        "template-1",
                        metadata(first.version().originalSha256()),
                        null,
                        stored(first.version().compiledFilePath()));
        assertEquals(
                first.version().originalFilePath(),
                next.version().originalFilePath(),
                "file gốc dùng lại, không tải lên lần nữa");
        assertEquals(before + 1, objects.size(), "chỉ thêm file compiled");
    }

    @Test
    void saveWithAnotherOriginalHashIsRefusedBeforeAnyUpload() throws Exception {
        var first = service.create(metadata(), original(), compiled());
        int before = objects.size();
        clearInvocations(storage);
        var ex =
                assertThrows(
                        MarkerTemplateValidationException.class,
                        () ->
                                service.addVersion(
                                        "template-1",
                                        metadata("0".repeat(64)),
                                        null,
                                        stored(first.version().compiledFilePath())));
        assertTrue(ex.getMessage().contains("gửi lại file gốc"));
        verify(storage, never()).store(any(InputStream.class), anyString(), anyString());
        assertEquals(before, objects.size());
    }

    @Test
    void onlyV3TemplatesAreAccepted() {
        var v2 =
                new MarkerTemplateUploadRequest(
                        "Cũ", null, null, null, null, "v2", 1, List.of(field("ho_va_ten")));
        assertThrows(
                MarkerTemplateValidationException.class,
                () -> service.create(v2, original(), compiled()));
        verifyNoInteractions(templates, storage);
    }

    @Test
    void templatesOfRemovedEnginesAreRefusedWithAClearMessage() throws Exception {
        var historical =
                TemplateVersion.builder().id("old").versionNumber(1).engineVersion(null).build();
        assertEquals("v1", TemplateEngines.resolve(historical));
        template = FormTemplate.builder().id("template-1").build();
        historical.setFormTemplate(template);
        saved.add(historical);
        var ex =
                assertThrows(
                        MarkerTemplateValidationException.class,
                        () -> service.addVersion("template-1", metadata(), original(), compiled()));
        assertTrue(ex.getMessage().contains("không còn được hỗ trợ"), ex.getMessage());
        verify(storage, never()).store(any(InputStream.class), anyString(), anyString());
        assertThrows(
                MarkerTemplateValidationException.class,
                () -> service.download("template-1", "old", "original"));
        assertNull(service.etag("template-1", "old", "original"));
    }

    @Test
    void aFailingDatabaseWriteDeletesTheFilesItWouldHaveReferenced() {
        doThrow(new IllegalStateException("insert failed")).when(versions).saveAndFlush(any());
        assertThrows(
                IllegalStateException.class,
                () -> service.create(metadata(), original(), compiled()));
        assertTrue(objects.isEmpty(), "không còn file mồ côi: " + objects.keySet());
    }

    @Test
    void etagIsTheStoredHashOfTheVersionFile() throws Exception {
        var created = service.create(metadata(), original(), compiled());
        assertEquals(
                "\"" + created.version().originalSha256() + "\"",
                service.etag("template-1", created.version().id(), "original"));
        assertNull(service.etag("other-template", created.version().id(), "original"));
    }

    @Test
    void rejectsSchemaBeforeCreatingRowsOrObjects() {
        var invalid =
                new MarkerTemplateUploadRequest(
                        "Invalid", null, null, null, null, "v3", 2, List.of(field("missing")));
        assertThrows(
                MarkerTemplateValidationException.class,
                () -> service.create(invalid, original(), compiled()));
        verifyNoInteractions(templates, storage);
    }

    @Test
    void removesBothNewObjectsOnStorageFailure() {
        when(storage.store(any(InputStream.class), eq(""), endsWith("/compiled.docx")))
                .thenThrow(new AppException(ErrorCode.MINIO_UPLOAD_FAILED));
        assertThrows(AppException.class, () -> service.create(metadata(), original(), compiled()));
        assertTrue(objects.isEmpty());
        verify(versions, never()).saveAndFlush(any());
    }

    @Test
    void rollbackCleansFilesButCommitKeepsThem() throws Exception {
        TransactionSynchronizationManager.initSynchronization();
        service.create(metadata(), original(), compiled());
        assertEquals(2, objects.size());
        TransactionSynchronizationManager.getSynchronizations()
                .forEach(s -> s.afterCompletion(TransactionSynchronization.STATUS_ROLLED_BACK));
        assertTrue(objects.isEmpty());
        TransactionSynchronizationManager.clearSynchronization();
        TransactionSynchronizationManager.initSynchronization();
        service.create(metadata(), original(), compiled());
        TransactionSynchronizationManager.getSynchronizations()
                .forEach(s -> s.afterCompletion(TransactionSynchronization.STATUS_COMMITTED));
        assertEquals(2, objects.size());
    }

    @Test
    void versionDownloadCannotCrossTemplateBoundary() throws Exception {
        var created = service.create(metadata(), original(), compiled());
        assertThrows(
                AppException.class,
                () -> service.download("other-template", created.version().id(), "original"));
        assertThrows(
                MarkerTemplateValidationException.class,
                () -> service.download("template-1", created.version().id(), "other"));
    }
}
