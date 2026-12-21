package fit.iuh.innovation.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import fit.iuh.innovation.dto.request.form.DocumentGenerateRequest;
import fit.iuh.innovation.entity.*;
import fit.iuh.innovation.entity.enums.InnovationStatus;
import fit.iuh.innovation.entity.enums.ReviewCouncilLevelEnum;
import fit.iuh.innovation.repository.form.FormTemplateRepository;
import fit.iuh.innovation.repository.form.GeneratedDocumentRepository;
import fit.iuh.innovation.repository.form.TemplateVersionRepository;
import fit.iuh.innovation.repository.innovation.InnovationRepository;
import fit.iuh.innovation.service.form.MarkerDocumentService;
import fit.iuh.innovation.service.form.impl.DocumentGenerationServiceImpl;
import fit.iuh.shared.exception.AppException;
import fit.iuh.shared.exception.ErrorCode;
import fit.iuh.shared.service.storage.FileStorageService;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

/**
 * Mẫu 1 / Mẫu 2 files of an innovation: filled again while submissions are open, read only by who
 * may see them.
 */
@ExtendWith(MockitoExtension.class)
class InnovationDocumentsTest {
    @Mock InnovationRepository innovations;
    @Mock FormTemplateRepository templates;
    @Mock TemplateVersionRepository versions;
    @Mock MarkerDocumentService markerDocuments;
    @Mock GeneratedDocumentRepository documents;
    @Mock FileStorageService storage;
    @Mock fit.iuh.innovation.service.innovation.support.InnovationAccess innovationAccess;
    @Mock fit.iuh.innovation.repository.council.CouncilInnovationRepository councilInnovations;
    @InjectMocks DocumentGenerationServiceImpl service;

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    static void login(String user, String... roles) {
        SecurityContextHolder.getContext()
                .setAuthentication(
                        new UsernamePasswordAuthenticationToken(
                                user,
                                "x",
                                java.util.Arrays.stream(roles)
                                        .map(r -> new SimpleGrantedAuthority("ROLE_" + r))
                                        .toList()));
    }

    FormTemplate template(String id) {
        return FormTemplate.builder()
                .id(id)
                .templateType("MAU_1")
                .status(fit.iuh.innovation.entity.enums.TemplateStatus.ACTIVE)
                .build();
    }

    Innovation innovation(InnovationStatus status, InnovationRound round) {
        return Innovation.builder()
                .id("i1")
                .createdBy("author")
                .status(status)
                .innovationRound(round)
                .build();
    }

    GeneratedDocument doc(String id, FormTemplate template, Innovation innovation) {
        return GeneratedDocument.builder()
                .id(id)
                .formTemplate(template)
                .innovation(innovation)
                .docxFilePath(id + ".docx")
                .generatedFileName(id + ".docx")
                .build();
    }

    void ready(Innovation innovation, FormTemplate template) {
        when(innovations.findById("i1")).thenReturn(Optional.of(innovation));
        when(templates.findById(template.getId())).thenReturn(Optional.of(template));
        when(versions.findTopByFormTemplateIdOrderByVersionNumberDesc(template.getId()))
                .thenReturn(
                        Optional.of(
                                TemplateVersion.builder()
                                        .id("v")
                                        .formTemplate(template)
                                        .engineVersion("v3")
                                        .build()));
    }

    DocumentGenerateRequest request(String templateId) {
        return DocumentGenerateRequest.builder()
                .innovationId("i1")
                .formTemplateId(templateId)
                .formData(Map.of())
                .build();
    }

    @Test
    void draftIsFilledAgainAndTheNewFileReplacesTheOldOne() {
        login("author", "GIANG_VIEN", "USER");
        var mau1 = template("t1");
        var mau2 = template("t2");
        var innovation =
                innovation(InnovationStatus.DRAFT, InnovationRoundTestFixtures.accepting());
        ready(innovation, mau1);
        var old = doc("old", mau1, innovation);
        var fresh = doc("new", mau1, innovation);
        var other = doc("mau2", mau2, innovation);
        when(markerDocuments.generate(
                        eq("t1"), eq("v"), any(), eq("blank"), eq(innovation), any(), eq(true)))
                .thenReturn(fresh);
        when(documents.findByInnovationId("i1")).thenReturn(List.of(old, fresh, other));

        assertEquals("new", service.generateDocument(request("t1")));
        verify(documents).delete(old);
        verify(documents, never()).delete(other);
        verify(storage).delete("old.docx");
        verify(storage, never()).delete("mau2.docx");
    }

    @Test
    void outsideTheSubmissionWindowFilesCannotBeChanged() {
        login("author", "GIANG_VIEN", "USER");
        var mau1 = template("t1");
        ready(
                innovation(
                        InnovationStatus.DRAFT,
                        InnovationRoundTestFixtures.scoring(ReviewCouncilLevelEnum.KHOA)),
                mau1);
        assertEquals(
                ErrorCode.SUBMISSION_WINDOW_CLOSED,
                assertThrows(AppException.class, () -> service.generateDocument(request("t1")))
                        .getErrorCode());
        verifyNoInteractions(markerDocuments);
    }

    /**
     * Bài đã nộp chỉ sửa được khi còn hạn nộp và chưa gán hội đồng (2026-12-14): đã vào hội đồng
     * thì khoá.
     */
    @Test
    void submittedInnovationIsLockedOnceAssignedToACouncil() {
        login("author", "GIANG_VIEN", "USER");
        var mau1 = template("t1");
        var innovation =
                innovation(InnovationStatus.SUBMITTED, InnovationRoundTestFixtures.accepting());
        ready(innovation, mau1);
        org.springframework.test.util.ReflectionTestUtils.setField(
                service, "councilInnovations", councilInnovations);
        when(councilInnovations.existsByInnovation_Id(innovation.getId())).thenReturn(true);
        assertThrows(
                fit.iuh.shared.exception.MarkerTemplateValidationException.class,
                () -> service.generateDocument(request("t1")));
        verifyNoInteractions(markerDocuments);
    }

    @Test
    void onlyTheAuthorFillsTheFormsOfAnInnovation() {
        login("someone-else", "GIANG_VIEN", "USER");
        var mau1 = template("t1");
        ready(innovation(InnovationStatus.DRAFT, InnovationRoundTestFixtures.accepting()), mau1);
        assertEquals(
                ErrorCode.UNAUTHORIZED,
                assertThrows(AppException.class, () -> service.generateDocument(request("t1")))
                        .getErrorCode());
        verifyNoInteractions(markerDocuments);
    }

    @Test
    void documentsAreReadByTheAuthorAndStaffButNotByOtherLecturers() {
        var innovation =
                innovation(InnovationStatus.SUBMITTED, InnovationRoundTestFixtures.accepting());
        var file = doc("d1", template("t1"), innovation);
        file.setGeneratedBy("author");
        when(documents.findById("d1")).thenReturn(Optional.of(file));
        when(innovations.findById("i1")).thenReturn(Optional.of(innovation));
        when(documents.findByInnovationId("i1")).thenReturn(List.of(file));

        login("author", "GIANG_VIEN", "USER");
        assertSame(file, service.readable("d1"));
        assertEquals(1, service.listForInnovation("i1").size());

        login("council-member", "TV_HOI_DONG", "GIANG_VIEN", "USER");
        assertSame(file, service.readable("d1"));
        assertEquals("MAU_1", service.listForInnovation("i1").getFirst().templateType());

        doThrow(new AppException(ErrorCode.UNAUTHORIZED)).when(innovationAccess).requireRead(any());
        login("other-lecturer", "GIANG_VIEN", "USER");
        assertEquals(
                ErrorCode.UNAUTHORIZED,
                assertThrows(AppException.class, () -> service.readable("d1")).getErrorCode());
        assertEquals(
                ErrorCode.UNAUTHORIZED,
                assertThrows(AppException.class, () -> service.listForInnovation("i1"))
                        .getErrorCode());
    }

    @Test
    void savedFormUsesTheDocumentReadPermissionsAndSavedSnapshot() {
        var file =
                doc(
                        "d1",
                        template("t1"),
                        innovation(
                                InnovationStatus.SUBMITTED,
                                InnovationRoundTestFixtures.accepting()));
        file.setGeneratedBy("author");
        var saved =
                new MarkerDocumentService.SavedInput("t1", null, Map.of("notes", "Submitted text"));
        when(documents.findById("d1")).thenReturn(Optional.of(file));
        when(markerDocuments.savedInputOf(file)).thenReturn(saved);

        login("author", "GIANG_VIEN");
        assertSame(saved, service.readInput("d1"));
        login("council-member", "TV_HOI_DONG");
        assertSame(saved, service.readInput("d1"));
        verify(markerDocuments, times(2)).savedInputOf(file);

        doThrow(new AppException(ErrorCode.UNAUTHORIZED)).when(innovationAccess).requireRead(any());
        login("other-lecturer", "GIANG_VIEN");
        assertEquals(
                ErrorCode.UNAUTHORIZED,
                assertThrows(AppException.class, () -> service.readInput("d1")).getErrorCode());
        verifyNoMoreInteractions(markerDocuments);
    }

    @Test
    void sourceRowBindingsAreForwardedWhileInnovationIdentityIsBoundToTheAuthorizedDocument() {
        login("author", "GIANG_VIEN");
        var template = template("t1");
        var innovation =
                innovation(InnovationStatus.DRAFT, InnovationRoundTestFixtures.accepting());
        ready(innovation, template);
        var request = request("t1");
        var bindings = Map.of("ideas", List.of("i0", "i2"));
        request.setContext(
                new fit.iuh.innovation.dto.request.form.SourceContext(
                        "forged", null, null, bindings));
        var expected =
                new fit.iuh.innovation.dto.request.form.SourceContext("i1", null, null, bindings);
        when(markerDocuments.generate(
                        eq("t1"),
                        eq("v"),
                        any(),
                        eq("blank"),
                        eq(innovation),
                        eq(expected),
                        eq(true)))
                .thenReturn(doc("new", template, innovation));
        assertEquals("new", service.generateDocument(request));
        verify(markerDocuments)
                .generate(
                        eq("t1"),
                        eq("v"),
                        any(),
                        eq("blank"),
                        eq(innovation),
                        eq(expected),
                        eq(true));
    }
}
