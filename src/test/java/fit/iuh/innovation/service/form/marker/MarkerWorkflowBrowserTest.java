package fit.iuh.innovation.service.form.marker;

import fit.iuh.innovation.controller.form.*;
import fit.iuh.innovation.entity.FormTemplate;
import fit.iuh.innovation.entity.TemplateVersion;
import fit.iuh.innovation.entity.TemplateField;
import fit.iuh.innovation.entity.enums.TemplateFieldDataType;
import fit.iuh.innovation.service.form.impl.TemplateFieldServiceImpl;
import fit.iuh.shared.exception.GlobalExceptionHandler;
import fit.iuh.innovation.repository.form.*;
import fit.iuh.innovation.service.form.DocumentGenerationService;
import fit.iuh.innovation.service.form.impl.FormTemplateServiceImpl;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.*;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.AnonymousAuthenticationFilter;
import org.springframework.web.filter.OncePerRequestFilter;
import jakarta.servlet.*;
import jakarta.servlet.http.*;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;

/** Opt-in real HTTP + H2 + browser test. Never connects to application data or MinIO. */
@EnabledIfSystemProperty(named = "marker.browser", matches = "true")
@SpringBootTest(classes = MarkerWorkflowBrowserTest.Config.class,
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
    "spring.config.location=optional:classpath:/marker-browser-isolated.yml",
    "spring.datasource.url=jdbc:h2:mem:marker_browser;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;NON_KEYWORDS=VALUE,USER,YEAR",
    "spring.datasource.driver-class-name=org.h2.Driver", "spring.datasource.username=sa", "spring.datasource.password=",
    "spring.jpa.database-platform=org.hibernate.dialect.H2Dialect", "spring.jpa.hibernate.ddl-auto=create-drop",
    "spring.jpa.show-sql=false", "spring.servlet.multipart.max-file-size=10MB", "spring.servlet.multipart.max-request-size=10MB",
    "server.address=127.0.0.1", "spring.main.banner-mode=off" })
class MarkerWorkflowBrowserTest {
    @Configuration
    @EnableAutoConfiguration
    @EnableMethodSecurity
    @Import({MarkerTemplatePersistenceTest.Config.class, MarkerTemplateController.class, MarkerDocumentController.class,
        FormTemplateController.class, FormTemplateServiceImpl.class, TemplateFieldController.class,
        TemplateFieldServiceImpl.class, DocumentController.class, GlobalExceptionHandler.class})
    static class Config {
        @Bean DocumentGenerationService unusedLegacyGeneration() { return mock(DocumentGenerationService.class); }
        @Bean SecurityFilterChain security(HttpSecurity http) throws Exception {
            // Test-only actor on localhost, with production @PreAuthorize checks still enabled.
            return http.csrf(csrf -> csrf.disable()).authorizeHttpRequests(auth -> auth.anyRequest().authenticated())
                .addFilterBefore(new OncePerRequestFilter() {
                    @Override protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain)
                            throws ServletException, IOException {
                        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                            "browser-admin", "unused", List.of(new SimpleGrantedAuthority("ROLE_QUAN_TRI_VIEN_HE_THONG"))));
                        try { chain.doFilter(req, res); } finally { SecurityContextHolder.clearContext(); }
                    }
                }, AnonymousAuthenticationFilter.class).build();
        }
    }
    @Value("${local.server.port}") int port;
    @Autowired GeneratedDocumentRepository documents;
    @Autowired Map<String, byte[]> objects;
    @Autowired TemplateVersionRepository versions;
    @Autowired FormTemplateRepository templates;
    @Autowired TemplateFieldRepository legacyFields;

    @Test void uploadReviewSaveReloadFillAndDownloadThroughRealApi() throws Exception {
        Path frontend = Path.of("../KLTN-FE").toAbsolutePath().normalize();
        assertTrue(Files.exists(frontend.resolve("tests/docx-scan/workflow.browser.mjs")));
        byte[] historical = Files.readAllBytes(frontend.resolve("fixtures/docx/existing-images.docx"));
        objects.put("legacy-images.docx", historical);
        var oldTemplate = templates.saveAndFlush(FormTemplate.builder().name("Legacy with two images")
            .templateFilePath("legacy-images.docx").originalFileName("legacy.docx").build());
        var oldVersion = versions.saveAndFlush(TemplateVersion.builder().formTemplate(oldTemplate).versionNumber(1)
            .engineVersion(null).fileKey("legacy-images.docx").build());
        for (String name : List.of("chu_ky_trai", "chu_ky_phai")) legacyFields.saveAndFlush(TemplateField.builder()
            .templateVersion(oldVersion).fieldKey(name).label(name).dataType(TemplateFieldDataType.IMAGE).build());
        Path log = Path.of("target/marker-workflow-browser.log");
        var builder = new ProcessBuilder("node", "tests/docx-scan/workflow.browser.mjs").directory(frontend.toFile())
            .redirectErrorStream(true).redirectOutput(log.toFile());
        builder.environment().put("MARKER_API_ORIGIN", "http://127.0.0.1:" + port);
        builder.environment().put("MARKER_LEGACY_ID", oldTemplate.getId());
        var process = builder.start();
        boolean done = process.waitFor(3, java.util.concurrent.TimeUnit.MINUTES);
        if (!done) process.destroyForcibly();
        assertTrue(done, "Browser exceeded timeout; see " + log);
        assertEquals(0, process.exitValue(), () -> { try { return Files.readString(log); } catch(IOException e) { return e.toString(); } });
        assertEquals(4, versions.count(), "Append version and upgrade must retain historical versions");
        assertTrue(versions.findById(oldVersion.getId()).orElseThrow().getArchived());
        assertArrayEquals(historical, objects.get("legacy-images.docx"));
        assertEquals(2, legacyFields.count(), "Old field definitions must remain intact");
        assertEquals(1, documents.count());
        var generated = documents.findAll().getFirst();
        assertNotNull(generated.getTemplateVersion());
        assertTrue(generated.getInputValuesJson().contains("data:image/png;base64,"));
        byte[] output = objects.get(generated.getDocxFilePath());
        assertTrue(new DocxMarkerInspector().inspect(output).isEmpty());
        try (var doc = new org.apache.poi.xwpf.usermodel.XWPFDocument(new ByteArrayInputStream(output))) {
            assertEquals(2, doc.getAllPictures().size());
            for (var cell : doc.getTables().getLast().getRow(0).getTableCells()) {
                long inline = cell.getParagraphs().stream().flatMap(p -> p.getRuns().stream())
                    .flatMap(r -> r.getCTR().getDrawingList().stream()).mapToLong(d -> d.sizeOfInlineArray()).sum();
                assertEquals(1, inline, "Each signature must remain in its own cell");
            }
        }
        Files.createDirectories(Path.of("target/marker-fill"));
        Files.write(Path.of("target/marker-fill/browser-output.docx"), output);
    }
}
