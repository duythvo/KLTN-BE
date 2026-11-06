package fit.iuh.innovation.service.form.marker;

import fit.iuh.shared.configuration.StorageProperties;
import fit.iuh.innovation.controller.form.*;
import fit.iuh.innovation.entity.*;
import fit.iuh.shared.entity.*;
import fit.iuh.shared.exception.GlobalExceptionHandler;
import fit.iuh.innovation.repository.form.*;
import fit.iuh.innovation.repository.innovation.InnovationRoundRepository;
import fit.iuh.innovation.service.form.impl.FormTemplateServiceImpl;
import org.junit.jupiter.api.*;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class MarkerTemplateApiTest {
    MarkerTemplateServiceTest fixture;
    MockMvc mvc;

    @BeforeEach void setup() throws Exception {
        fixture = new MarkerTemplateServiceTest(); fixture.setup();
        when(fixture.templates.findById("template-1")).thenAnswer(i -> Optional.ofNullable(fixture.template));
        var legacy = new FormTemplateServiceImpl(fixture.templates, mock(FormFieldRepository.class), mock(InnovationRoundRepository.class), fixture.versions,
                mock(TemplateFieldRepository.class), mock(GeneratedDocumentRepository.class), mock(FormDataRepository.class), fixture.storage, new StorageProperties(), MarkerTemplateValidatorTest.JSON, fixture.service);
        mvc = MockMvcBuilders.standaloneSetup(new MarkerTemplateController(fixture.service),
                new FormTemplateController(legacy, fixture.storage, fixture.templates, mock(TemplateFieldRepository.class)))
                .setControllerAdvice(new GlobalExceptionHandler()).build();
    }
    @AfterEach void cleanup() { fixture.cleanup(); }

    @Test void multipartUploadDetailVersionsAndOriginalDownloadRoundTrip() throws Exception {
        var metadata = new MockMultipartFile("metadata", "metadata.json", "application/json", MarkerTemplateValidatorTest.JSON.writeValueAsBytes(fixture.metadata()));
        mvc.perform(multipart("/api/form-templates/marker").file(metadata).file(fixture.file("source", "original")).file(fixture.file("compiled", "compiled")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.result.version.engineVersion").value("v2"))
                .andExpect(jsonPath("$.result.version.fieldsV2Json[0].type").value("signature"));
        mvc.perform(get("/api/form-templates/template-1"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.result.engineVersion").value("v2"))
                .andExpect(jsonPath("$.result.version.id").value("version-1"));
        mvc.perform(get("/api/form-templates/template-1/marker-versions"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.result[0].originalSha256").isNotEmpty());
        byte[] response = mvc.perform(get("/api/form-templates/template-1/marker-versions/version-1/original"))
                .andExpect(status().isOk()).andExpect(content().contentType("application/vnd.openxmlformats-officedocument.wordprocessingml.document"))
                .andExpect(header().string("Content-Disposition", org.hamcrest.Matchers.containsString("original.docx")))
                .andReturn().getResponse().getContentAsByteArray();
        assertArrayEquals(MarkerTemplateValidatorTest.fixture("two-signatures", "original.docx"), response);
    }
    @Test void validationErrorReturnsFieldDetailsAndDoesNotWriteFiles() throws Exception {
        var metadata = new MockMultipartFile("metadata", "metadata.json", "application/json",
                "{\"name\":\"Bad\",\"engineVersion\":\"v2\",\"schemaVersion\":1,\"fields\":[{\"name\":\"missing\",\"label\":\"Missing\",\"type\":\"text\",\"confidence\":1}]}".getBytes());
        mvc.perform(multipart("/api/form-templates/marker").file(metadata).file(fixture.file("source", "original")).file(fixture.file("compiled", "compiled")))
                .andExpect(status().isUnprocessableEntity()).andExpect(jsonPath("$.result.issues").isArray())
                .andExpect(jsonPath("$.message", org.hamcrest.Matchers.containsString("missing")));
        verifyNoInteractions(fixture.storage);
    }
    @Test void existingV1DetailRemainsReadable() throws Exception {
        fixture.template = FormTemplate.builder().id("template-1").name("Legacy").build();
        fixture.saved.add(TemplateVersion.builder().id("old-version").formTemplate(fixture.template).fileKey("old.docx").engineVersion(null).build());
        mvc.perform(get("/api/form-templates/template-1")).andExpect(status().isOk())
                .andExpect(jsonPath("$.result.name").value("Legacy")).andExpect(jsonPath("$.result.engineVersion").value("v1"))
                .andExpect(jsonPath("$.result.fields").isArray());
    }
}
