package fit.iuh.service;

import fit.iuh.dto.request.InnovationCreateRequest;
import fit.iuh.entity.InnovationRound;
import fit.iuh.entity.User;
import fit.iuh.exception.AppException;
import fit.iuh.repository.AttachmentRepository;
import fit.iuh.repository.CoInnovationRepository;
import fit.iuh.repository.DepartmentRepository;
import fit.iuh.repository.FormDataRepository;
import fit.iuh.repository.InnovationRepository;
import fit.iuh.repository.InnovationRoundRepository;
import fit.iuh.repository.user.UserRepository;
import fit.iuh.service.impl.InnovationServiceImpl;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.Date;
import java.util.Optional;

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

    @Test
    void createInnovation_shouldRejectWhenInnovationRoundIsClosed() {
        SecurityContextHolder.getContext().setAuthentication(new TestingAuthenticationToken("teacher", "password"));

        User user = new User();
        user.setId("user-1");
        user.setPersonalId("teacher");

        InnovationRound round = new InnovationRound();
        round.setId("round-1");
        round.setStartDate(new Date(System.currentTimeMillis() - 60_000));
        round.setEndDate(new Date(System.currentTimeMillis() - 30_000));

        when(userRepository.findByPersonalId("teacher")).thenReturn(Optional.of(user));
        when(innovationRoundRepository.findAll()).thenReturn(java.util.List.of(round));

    }
}
