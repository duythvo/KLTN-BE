package fit.iuh.innovation.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import fit.iuh.innovation.dto.request.form.DocumentGenerateRequest;
import fit.iuh.innovation.entity.FormTemplate;
import fit.iuh.innovation.entity.Innovation;
import fit.iuh.innovation.entity.enums.InnovationStatus;
import fit.iuh.innovation.entity.enums.ReviewCouncilLevelEnum;
import fit.iuh.innovation.repository.form.FormTemplateRepository;
import fit.iuh.innovation.repository.innovation.InnovationRepository;
import fit.iuh.innovation.service.form.impl.DocumentGenerationServiceImpl;
import fit.iuh.shared.exception.AppException;
import fit.iuh.shared.exception.ErrorCode;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class DocumentRoundValidationTest {
    @Mock InnovationRepository innovations;
    @Mock FormTemplateRepository templates;
    @Mock fit.iuh.innovation.repository.form.TemplateVersionRepository versions;
    @Mock fit.iuh.innovation.service.innovation.support.InnovationAccess innovationAccess;
    @InjectMocks DocumentGenerationServiceImpl service;

    DocumentGenerateRequest request() {
        return DocumentGenerateRequest.builder()
                .innovationId("i1")
                .formTemplateId("t1")
                .formData(Map.of())
                .build();
    }

    void fixture(Innovation innovation, FormTemplate template) {
        when(innovations.findById("i1")).thenReturn(Optional.of(innovation));
        when(templates.findById("t1")).thenReturn(Optional.of(template));
    }

    @Test
    void unknownInnovationNeverCreatesImplicitDraft() {
        when(innovations.findById("i1")).thenReturn(Optional.empty());
        assertEquals(
                ErrorCode.INNOVATION_NOT_FOUND,
                assertThrows(AppException.class, () -> service.generateDocument(request()))
                        .getErrorCode());
        verify(innovations, never()).save(any());
        verifyNoInteractions(templates);
    }

    @Test
    void templateFromAnotherRoundCannotModifyInnovation() {
        var round = InnovationRoundTestFixtures.accepting();
        var other = InnovationRoundTestFixtures.accepting();
        other.setId("other");
        fixture(
                Innovation.builder().innovationRound(round).status(InnovationStatus.DRAFT).build(),
                FormTemplate.builder()
                        .innovationRound(other)
                        .status(fit.iuh.innovation.entity.enums.TemplateStatus.ACTIVE)
                        .build());
        assertEquals(
                ErrorCode.INVALID_INNOVATION_ROUND,
                assertThrows(AppException.class, () -> service.generateDocument(request()))
                        .getErrorCode());
    }

    @Test
    void formDataCannotBeEditedDuringScoring() {
        fixture(
                Innovation.builder()
                        .innovationRound(
                                InnovationRoundTestFixtures.scoring(ReviewCouncilLevelEnum.KHOA))
                        .status(InnovationStatus.DRAFT)
                        .build(),
                FormTemplate.builder()
                        .status(fit.iuh.innovation.entity.enums.TemplateStatus.ACTIVE)
                        .build());
        assertEquals(
                ErrorCode.SUBMISSION_WINDOW_CLOSED,
                assertThrows(AppException.class, () -> service.generateDocument(request()))
                        .getErrorCode());
    }

    @Test
    void globalTemplateStillWorksForBoundDraftDuringSubmission() {
        fixture(
                Innovation.builder()
                        .innovationRound(InnovationRoundTestFixtures.accepting())
                        .status(InnovationStatus.DRAFT)
                        .build(),
                FormTemplate.builder()
                        .status(fit.iuh.innovation.entity.enums.TemplateStatus.ACTIVE)
                        .build());
        // Reaching the template check (no v3 version here)
        // proves the round guards allow a shared template.
        var ex =
                assertThrows(
                        fit.iuh.shared.exception.MarkerTemplateValidationException.class,
                        () -> service.generateDocument(request()));
        assertTrue(ex.getMessage().contains("v3"), ex.getMessage());
    }
}
