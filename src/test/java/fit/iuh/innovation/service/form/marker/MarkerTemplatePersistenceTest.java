package fit.iuh.innovation.service.form.marker;

import fit.iuh.shared.configuration.StorageProperties;
import fit.iuh.innovation.dto.request.form.MarkerTemplateUploadRequest;
import fit.iuh.innovation.entity.*;
import fit.iuh.shared.entity.*;
import fit.iuh.innovation.repository.form.*;
import fit.iuh.innovation.repository.innovation.InnovationRoundRepository;
import fit.iuh.shared.service.storage.FileStorageService;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.persistence.autoconfigure.EntityScan;
import org.springframework.context.annotation.*;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.transaction.TestTransaction;
import tools.jackson.databind.ObjectMapper;

import java.io.InputStream;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@DataJpaTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:marker;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;NON_KEYWORDS=VALUE,USER,YEAR",
        "spring.datasource.driver-class-name=org.h2.Driver", "spring.datasource.username=sa", "spring.datasource.password=",
        "spring.jpa.database-platform=org.hibernate.dialect.H2Dialect", "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.jpa.show-sql=false" })
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@ContextConfiguration(classes = MarkerTemplatePersistenceTest.Config.class)
class MarkerTemplatePersistenceTest {
    @Configuration
    @EntityScan(basePackageClasses = {FormTemplate.class, fit.iuh.shared.entity.User.class})
    @EnableJpaRepositories(basePackageClasses = FormTemplateRepository.class)
    @Import({MarkerTemplateService.class, MarkerTemplateValidator.class, MarkerDocumentService.class, MarkerValueValidator.class, fit.iuh.innovation.service.form.impl.FormTemplateServiceImpl.class,
            fit.iuh.innovation.service.form.LegacyTemplateRows.class,
            fit.iuh.innovation.service.form.sdt.SdtTemplateValidator.class, fit.iuh.innovation.service.form.sdt.SdtFillService.class, fit.iuh.innovation.service.form.sdt.SdtInspector.class})
    static class Config {
        @Bean TemplateSourceResolver sourceResolver(EntityManager em,ObjectMapper mapper) { return new TemplateSourceResolver(em,mock(fit.iuh.shared.repository.user.UserRepository.class),mapper); }
        @Bean ObjectMapper mapper() { return new ObjectMapper(); }
        @Bean StorageProperties properties() { return new StorageProperties(); }
        @Bean FormAttachmentService attachments(FileStorageService storage, StorageProperties properties) {
            return new FormAttachmentService(storage, properties, "test-fixture-attachment-signing-key");
        }
        @Bean InnovationRoundRepository rounds() { return mock(InnovationRoundRepository.class); }
        @Bean Map<String, byte[]> objects() { return new ConcurrentHashMap<>(); }
        /** The tables of the removed v1 engine, as a database created before its removal still has them (no entity maps them). */
        @Bean org.springframework.jdbc.core.JdbcTemplate jdbcTemplate(javax.sql.DataSource dataSource, jakarta.persistence.EntityManagerFactory schemaCreated) {
            var jdbc = new org.springframework.jdbc.core.JdbcTemplate(dataSource);
            jdbc.execute("CREATE TABLE IF NOT EXISTS form_field (form_field_id VARCHAR(36) PRIMARY KEY, form_template_id VARCHAR(255) REFERENCES form_template(formt_template_id))");
            jdbc.execute("CREATE TABLE IF NOT EXISTS template_field (template_field_id VARCHAR(36) PRIMARY KEY, template_version_id VARCHAR(255) REFERENCES template_version(template_version_id))");
            jdbc.execute("CREATE TABLE IF NOT EXISTS form_data (form_data_id VARCHAR(36) PRIMARY KEY, form_template_id VARCHAR(255) REFERENCES form_template(formt_template_id), form_field_id VARCHAR(36) REFERENCES form_field(form_field_id))");
            return jdbc;
        }
        @Bean FileStorageService storage(Map<String, byte[]> objects) throws Exception {
            var storage = mock(FileStorageService.class);
            when(storage.store(any(InputStream.class), eq(""), anyString())).thenAnswer(i -> {
                objects.put(i.getArgument(2), ((InputStream)i.getArgument(0)).readAllBytes()); return i.getArgument(2);
            });
            doAnswer(i -> { objects.remove(i.getArgument(0)); return null; }).when(storage).delete(anyString());
            when(storage.loadAsResource(anyString())).thenAnswer(i -> new org.springframework.core.io.ByteArrayResource(objects.get(i.getArgument(0))));
            return storage;
        }
    }
    @Autowired MarkerTemplateService service;
    @Autowired TemplateVersionRepository versions;
    @Autowired FormTemplateRepository templates;
    @Autowired EntityManager entityManager;
    @Autowired Map<String, byte[]> objects;
    @Autowired MarkerDocumentService markerDocuments;
    @Autowired GeneratedDocumentRepository generatedDocuments;
    @Autowired fit.iuh.innovation.service.form.impl.FormTemplateServiceImpl templateManagement;
    @Autowired org.springframework.jdbc.core.JdbcTemplate jdbc;

    @BeforeEach void authenticate() { SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken("admin", "unused", org.springframework.security.core.authority.AuthorityUtils.createAuthorityList("ROLE_QUAN_TRI_VIEN_HE_THONG"))); }
    @AfterEach void clear() { SecurityContextHolder.clearContext(); }

    static final Map<String, Object> VALUES = Map.of("ho_va_ten", "Nguyễn Văn A", "don_vi", "Khoa CNTT");

    private MarkerTemplateUploadRequest metadata(String name) {
        return new MarkerTemplateUploadRequest(name, null, null, null, null, "v3", 2,
                List.of(MarkerTemplateServiceTest.field("ho_va_ten"), MarkerTemplateServiceTest.field("don_vi")));
    }

    private fit.iuh.innovation.dto.response.form.MarkerTemplateUploadResponse create() throws Exception {
        var t = new MarkerTemplateServiceTest();
        return service.create(metadata("Persisted template"), t.original(), t.compiled());
    }

    @Test void persistsJsonSchemaAndKeepsHistoricalRowsOfRemovedEngines() throws Exception {
        var legacy = templates.saveAndFlush(FormTemplate.builder().name("Historical").build());
        var oldVersion = versions.saveAndFlush(TemplateVersion.builder().formTemplate(legacy).versionNumber(1).fileKey("old.docx").engineVersion(null).build());
        var created = create();
        entityManager.clear();
        var loaded = versions.findById(created.version().id()).orElseThrow();
        assertEquals(created.version().fieldsV2Json(), MarkerTemplateValidatorTest.JSON.readTree(loaded.getFieldsV2Json()));
        assertEquals(created.version().originalSha256(), loaded.getOriginalSha256());
        assertArrayEquals(new MarkerTemplateServiceTest().original().getBytes(), objects.get(loaded.getOriginalFilePath()));
        assertEquals("v1", TemplateEngines.resolve(versions.findById(oldVersion.getId()).orElseThrow()));
        assertEquals("old.docx", versions.findById(oldVersion.getId()).orElseThrow().getFileKey());
    }
    @Test void realDatabaseRollbackDeletesUploadedObjects() throws Exception {
        var created = create();
        assertTrue(objects.containsKey(created.version().originalFilePath()));
        TestTransaction.flagForRollback();
        TestTransaction.end();
        assertFalse(objects.containsKey(created.version().originalFilePath()));
        assertFalse(objects.containsKey(created.version().compiledFilePath()));
        assertFalse(templates.existsById(created.id()));
    }
    @Test void generatedDocumentIsPinnedToItsSchemaAndInputVersion() throws Exception {
        var created=create();
        var response=markerDocuments.generateForTest(created.id(),created.version().id(),VALUES,"blank");
        entityManager.clear();
        var generated=generatedDocuments.findById(response.getGeneratedDocumentId()).orElseThrow();
        assertEquals(created.version().id(),generated.getTemplateVersion().getId());
        assertTrue(generated.getInputValuesJson().contains("ho_va_ten"));
        assertTrue(new fit.iuh.innovation.service.form.sdt.SdtInspector().inspect(objects.get(generated.getDocxFilePath())).isEmpty(), "biến đã được điền và gỡ khỏi văn bản");
        var t = new MarkerTemplateServiceTest();
        service.addVersion(created.id(), metadata("Updated template"), t.original(), t.compiled());
        var saved = markerDocuments.readInput(created.id(), generated.getId());
        assertEquals(created.version().id(), saved.version().id(), "Reopening must use the generated document's pinned schema, not the latest template");
        assertTrue(saved.values().containsKey("ho_va_ten"));
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken("another-user", "unused"));
        var forbidden = assertThrows(fit.iuh.shared.exception.AppException.class, () -> markerDocuments.readInput(created.id(), generated.getId()));
        assertEquals(fit.iuh.shared.exception.ErrorCode.UNAUTHORIZED, forbidden.getErrorCode());
    }
    @Test void previewFillsWithoutStoringAGeneratedDocument() throws Exception {
        var created=create();
        long before=generatedDocuments.count();int objectsBefore=objects.size();
        byte[] preview=markerDocuments.preview(created.id(),created.version().id(),VALUES);
        assertTrue(preview.length>0);
        assertTrue(new fit.iuh.innovation.service.form.sdt.SdtInspector().inspect(preview).isEmpty());
        assertEquals(before,generatedDocuments.count());
        assertEquals(objectsBefore,objects.size());
    }
    @Test void cloningCopiesOriginalCompiledAndSchemaIntoIndependentObjects()throws Exception{
        var created=create();var clone=service.cloneTemplate(created.id(),null);entityManager.clear();
        assertNotEquals(created.id(),clone.id());assertNotEquals(created.version().originalFilePath(),clone.version().originalFilePath());
        assertEquals(created.version().originalSha256(),clone.version().originalSha256());assertEquals(created.version().fieldsV2Json(),clone.version().fieldsV2Json());
        assertArrayEquals(objects.get(created.version().compiledFilePath()),objects.get(clone.version().compiledFilePath()));
    }
    @Test void deletingATemplateRemovesPinnedDocumentsVersionsAndTheirObjects()throws Exception{
        var created=create();markerDocuments.generateForTest(created.id(),created.version().id(),VALUES,"blank");
        templateManagement.deleteTemplate(created.id());entityManager.flush();entityManager.clear();
        assertFalse(templates.existsById(created.id()));assertEquals(0,versions.count());assertEquals(0,generatedDocuments.count());assertTrue(objects.isEmpty());
    }

    /** A database created before the v1 engine was removed still has its tables: their rows go with the template. */
    @Test void deletingATemplateAlsoRemovesRowsLeftByTheRemovedV1Engine() throws Exception {
        var created = create();
        jdbc.update("INSERT INTO form_field VALUES ('ff1', ?)", created.id());
        jdbc.update("INSERT INTO template_field VALUES ('tf1', ?)", created.version().id());
        jdbc.update("INSERT INTO form_data VALUES ('fd1', ?, 'ff1')", created.id());
        templateManagement.deleteTemplate(created.id());
        entityManager.flush();
        assertFalse(templates.existsById(created.id()));
        for (String table : List.of("form_field", "template_field", "form_data"))
            assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM " + table, Integer.class), table);
    }
}
