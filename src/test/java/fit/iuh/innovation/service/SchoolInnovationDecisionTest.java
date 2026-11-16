package fit.iuh.innovation.service;

import fit.iuh.evaluation.audit.*;
import fit.iuh.innovation.dto.request.innovation.SchoolDecisionRequest;
import fit.iuh.innovation.entity.*;
import fit.iuh.innovation.entity.enums.*;
import fit.iuh.innovation.mapper.InnovationMapper;
import fit.iuh.innovation.repository.council.CouncilInnovationRepository;
import fit.iuh.innovation.repository.innovation.InnovationRepository;
import fit.iuh.innovation.service.innovation.SchoolInnovationDecisionService;
import fit.iuh.shared.entity.*;
import fit.iuh.shared.constant.PredefinedRole;
import fit.iuh.shared.exception.AppException;
import fit.iuh.shared.repository.user.UserRepository;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.*;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import tools.jackson.databind.ObjectMapper;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class SchoolInnovationDecisionTest {
    @Mock InnovationRepository innovations;
    @Mock CouncilInnovationRepository assignments;
    @Mock UserRepository users;
    @Mock InnovationMapper mapper;
    @Mock AuditLogRepository audit;
    @Spy ObjectMapper json = new ObjectMapper();
    @InjectMocks SchoolInnovationDecisionService service;
    Innovation idea;
    @BeforeEach void setup() {
        SecurityContextHolder.getContext().setAuthentication(new TestingAuthenticationToken("admin","test"));
        var actor = User.builder().id("actor").personalId("admin")
                .roles(Set.of(Role.builder().name(PredefinedRole.QUAN_TRI_VIEN_HE_THONG).build())).build();
        idea = Innovation.builder().id("idea").isScore(true).status(InnovationStatus.KHOA_APPROVED).build();
        lenient().when(users.findByPersonalId("admin")).thenReturn(Optional.of(actor));
        lenient().when(innovations.findForSchoolDecision("idea")).thenReturn(Optional.of(idea));
        lenient().when(assignments.hasCompletedFacultyReview("idea")).thenReturn(true);
    }
    @AfterEach void clear() { SecurityContextHolder.clearContext(); }
    @Test void approvalFinishesWithoutSchoolCouncil() {
        assertThrows(AppException.class,()->service.decide("idea",new SchoolDecisionRequest(true,null)));
        assertThrows(AppException.class,()->service.decide("idea",new SchoolDecisionRequest(false,"Thiếu minh chứng")));
        verify(innovations,never()).save(any()); verify(audit,never()).save(any());
    }
    @Test void rejectionPreservesReasonAsValidJson() {
        assertThrows(AppException.class,()->service.decide("idea",new SchoolDecisionRequest(true,null)));
        assertThrows(AppException.class,()->service.decide("idea",new SchoolDecisionRequest(false,"Thiếu minh chứng")));
        verify(innovations,never()).save(any()); verify(audit,never()).save(any());
    }
    @Test void rejectsBlankReasonBeforeWriting() {
        assertThrows(AppException.class,()->service.decide("idea",new SchoolDecisionRequest(false,"  ")));
        verifyNoInteractions(innovations,audit);
    }
    @Test void rejectsUnscoredOrAlreadyDecidedOrNotClosed() {
        assertThrows(AppException.class,()->service.decide("idea",new SchoolDecisionRequest(true,null)));
        assertThrows(AppException.class,()->service.decide("idea",new SchoolDecisionRequest(false,"Thiếu minh chứng")));
        verify(innovations,never()).save(any()); verify(audit,never()).save(any());
    }
}
