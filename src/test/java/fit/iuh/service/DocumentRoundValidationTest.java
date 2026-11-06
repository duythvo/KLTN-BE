package fit.iuh.service;

import fit.iuh.dto.request.form.DocumentGenerateRequest;
import fit.iuh.entity.FormTemplate;
import fit.iuh.entity.Innovation;
import fit.iuh.entity.enums.InnovationStatus;
import fit.iuh.entity.enums.ReviewCouncilLevelEnum;
import fit.iuh.exception.AppException;
import fit.iuh.exception.ErrorCode;
import fit.iuh.repository.form.FormDataRepository;
import fit.iuh.repository.form.FormTemplateRepository;
import fit.iuh.repository.innovation.InnovationRepository;
import fit.iuh.service.form.impl.DocumentGenerationServiceImpl;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import java.util.Map;
import java.util.Optional;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class DocumentRoundValidationTest {
    @Mock InnovationRepository innovations;
    @Mock FormTemplateRepository templates;
    @Mock FormDataRepository formData;
    @Mock fit.iuh.repository.form.TemplateVersionRepository versions;
    @InjectMocks DocumentGenerationServiceImpl service;
    DocumentGenerateRequest request() { return DocumentGenerateRequest.builder().innovationId("i1").formTemplateId("t1").formData(Map.of()).build(); }
    void fixture(Innovation innovation, FormTemplate template) {
        when(innovations.findById("i1")).thenReturn(Optional.of(innovation));
        when(templates.findById("t1")).thenReturn(Optional.of(template));
    }
    @Test void unknownInnovationNeverCreatesImplicitDraft() {
        when(innovations.findById("i1")).thenReturn(Optional.empty());
        assertEquals(ErrorCode.INNOVATION_NOT_FOUND, assertThrows(AppException.class, () -> service.generateDocument(request())).getErrorCode());
        verify(innovations, never()).save(any());
        verifyNoInteractions(formData, templates);
    }
    @Test void templateFromAnotherRoundCannotModifyInnovation() {
        var round = InnovationRoundTestFixtures.accepting();
        var other = InnovationRoundTestFixtures.accepting();
        other.setId("other");
        fixture(Innovation.builder().innovationRound(round).status(InnovationStatus.DRAFT).build(), FormTemplate.builder().innovationRound(other).build());
        assertEquals(ErrorCode.INVALID_INNOVATION_ROUND, assertThrows(AppException.class, () -> service.generateDocument(request())).getErrorCode());
        verifyNoInteractions(formData);
    }
    @Test void formDataCannotBeEditedDuringScoring() {
        fixture(Innovation.builder().innovationRound(InnovationRoundTestFixtures.scoring(ReviewCouncilLevelEnum.KHOA)).status(InnovationStatus.DRAFT).build(), new FormTemplate());
        assertEquals(ErrorCode.SUBMISSION_WINDOW_CLOSED, assertThrows(AppException.class, () -> service.generateDocument(request())).getErrorCode());
        verifyNoInteractions(formData);
    }
    @Test void globalTemplateStillWorksForBoundDraftDuringSubmission() {
        fixture(Innovation.builder().innovationRound(InnovationRoundTestFixtures.accepting()).status(InnovationStatus.DRAFT).build(), new FormTemplate());
        // Reaching the file check proves the round guards allow a shared template.
        assertEquals(ErrorCode.TEMPLATE_NOT_FOUND, assertThrows(AppException.class, () -> service.generateDocument(request())).getErrorCode());
        verifyNoInteractions(formData);
    }
}
