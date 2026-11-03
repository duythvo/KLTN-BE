package fit.iuh.innovation.service;

import fit.iuh.innovation.service.innovation.impl.InnovationServiceImpl;
import fit.iuh.shared.entity.Department;

import fit.iuh.innovation.dto.request.innovation.InnovationCreateRequest;
import fit.iuh.innovation.entity.Innovation;
import fit.iuh.shared.entity.User;
import fit.iuh.innovation.entity.enums.InnovationStatus;
import fit.iuh.shared.exception.AppException;
import fit.iuh.shared.exception.ErrorCode;
import fit.iuh.innovation.repository.AttachmentRepository;
import fit.iuh.innovation.repository.CoInnovationRepository;
import fit.iuh.shared.repository.department.DepartmentRepository;
import fit.iuh.innovation.repository.form.FormDataRepository;
import fit.iuh.innovation.repository.innovation.InnovationRepository;
import fit.iuh.innovation.repository.innovation.InnovationRoundRepository;
import fit.iuh.shared.repository.user.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class InnovationServiceTest {

    @Mock
    private InnovationRepository innovationRepository;

    @Mock
    private FormDataRepository formDataRepository;

    @Mock
    private AttachmentRepository attachmentRepository;

    @Mock
    private CoInnovationRepository coInnovationRepository;

    @Mock
    private InnovationRoundRepository innovationRoundRepository;

    @Mock
    private DepartmentRepository departmentRepository;

    @Mock
    private UserRepository userRepository;

    @InjectMocks
    private InnovationServiceImpl innovationService;

    @BeforeEach
    void setUp() {
        SecurityContextHolder.getContext().setAuthentication(new TestingAuthenticationToken("teacher", "password"));
    }

    @Test
    void createInnovation_shouldRejectInvalidAction() {
        User user = new User();
        user.setId("user-1");
        user.setPersonalId("teacher");
        when(userRepository.findByPersonalId("teacher")).thenReturn(Optional.of(user));

        InnovationCreateRequest request = new InnovationCreateRequest(
                "Sáng kiến A", "Mô tả", "APPROVE", false, null, List.of(), List.of(), List.of());

        AppException ex = assertThrows(AppException.class,
                () -> innovationService.createInnovation(request));
        assertEquals(ErrorCode.INVALID_KEY, ex.getErrorCode());
    }

    @Test
    void submitInnovation_shouldRejectWhenNotOwner() {
        User owner = new User();
        owner.setId("user-2");
        owner.setPersonalId("other-teacher");

        Innovation innovation = new Innovation();
        innovation.setId("inn-1");
        innovation.setCreatedBy("other-teacher");
        innovation.setStatus(InnovationStatus.DRAFT);

        User currentUser = new User();
        currentUser.setId("user-1");
        currentUser.setPersonalId("teacher");

        when(innovationRepository.findById("inn-1")).thenReturn(Optional.of(innovation));
        when(userRepository.findByPersonalId("teacher")).thenReturn(Optional.of(currentUser));

        AppException ex = assertThrows(AppException.class,
                () -> innovationService.submitInnovation("inn-1"));
        assertEquals(ErrorCode.UNAUTHORIZED, ex.getErrorCode());
        assertEquals(InnovationStatus.DRAFT, innovation.getStatus());
    }

    @Test
    void submitInnovation_shouldRejectWhenNotInDraftStatus() {
        User currentUser = new User();
        currentUser.setId("user-1");
        currentUser.setPersonalId("teacher");

        Innovation innovation = new Innovation();
        innovation.setId("inn-1");
        innovation.setCreatedBy("teacher");
        innovation.setStatus(InnovationStatus.SUBMITTED);

        when(innovationRepository.findById("inn-1")).thenReturn(Optional.of(innovation));
        when(userRepository.findByPersonalId("teacher")).thenReturn(Optional.of(currentUser));

        AppException ex = assertThrows(AppException.class,
                () -> innovationService.submitInnovation("inn-1"));
        assertEquals(ErrorCode.INVALID_KEY, ex.getErrorCode());
    }
}
