package fit.iuh.innovation.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import fit.iuh.innovation.dto.request.innovation.*;
import fit.iuh.innovation.entity.*;
import fit.iuh.innovation.entity.enums.*;
import fit.iuh.innovation.mapper.InnovationMapper;
import fit.iuh.innovation.repository.*;
import fit.iuh.innovation.repository.council.CouncilInnovationRepository;
import fit.iuh.innovation.repository.innovation.*;
import fit.iuh.innovation.service.innovation.impl.InnovationServiceImpl;
import fit.iuh.shared.entity.*;
import fit.iuh.shared.exception.MarkerTemplateValidationException;
import fit.iuh.shared.repository.department.DepartmentRepository;
import fit.iuh.shared.repository.user.UserRepository;
import java.util.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mapstruct.factory.Mappers;
import org.mockito.*;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

@ExtendWith(MockitoExtension.class)
class InnovationMetadataTest {
    @Mock InnovationRepository innovations;
    @Mock AttachmentRepository attachments;
    @Mock CoInnovationRepository coauthors;
    @Mock InnovationRoundRepository rounds;
    @Mock DepartmentRepository departments;
    @Mock UserRepository users;
    @Mock CouncilInnovationRepository councils;
    @Spy InnovationMapper mapper = Mappers.getMapper(InnovationMapper.class);
    @Mock fit.iuh.innovation.service.innovation.support.InnovationAccess innovationAccess;
    @InjectMocks InnovationServiceImpl service;
    User owner;
    InnovationRound round;
    Innovation idea;

    @BeforeEach
    void setup() {
        owner = User.builder().id("owner").personalId("owner").fullName("Owner").build();
        round = InnovationRoundTestFixtures.accepting();
        idea =
                Innovation.builder()
                        .id("idea")
                        .user(owner)
                        .createdBy("owner")
                        .status(InnovationStatus.DRAFT)
                        .innovationRound(round)
                        .isScore(true)
                        .build();
        SecurityContextHolder.getContext()
                .setAuthentication(new TestingAuthenticationToken("owner", "test"));
        when(users.findByPersonalId("owner")).thenReturn(Optional.of(owner));
        lenient().when(innovations.findById("idea")).thenReturn(Optional.of(idea));
        lenient().when(rounds.findById("round-1")).thenReturn(Optional.of(round));
        lenient().when(innovations.save(any())).thenAnswer(i -> i.getArgument(0));
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    InnovationCreateRequest request(Boolean scored, List<InnovationCoInnovationRequest> co) {
        return new InnovationCreateRequest(
                " Name ", null, "DRAFT", scored, null, null, null, co, "round-1");
    }

    @Test
    void creationRequiresScoreChoice() {
        assertThrows(
                MarkerTemplateValidationException.class,
                () -> service.createInnovation(request(null, List.of())));
        verify(innovations, never()).save(any());
    }

    @Test
    void createLinksInternalAccountsAndReturnsFlagsAndExternalAuthors() {
        var linked = User.builder().id("co").fullName("Canonical name").build();
        when(users.findById("co")).thenReturn(Optional.of(linked));
        var result =
                service.createInnovation(
                        request(
                                false,
                                List.of(
                                        new InnovationCoInnovationRequest(
                                                "Forged", null, null, "co"),
                                        new InnovationCoInnovationRequest(
                                                "External", "Outside", "mail"))));
        assertFalse(result.isScore());
        assertEquals("Name", result.innovationName());
        assertEquals(2, result.coAuthorCount());
        assertTrue(
                result.coInnovations().stream()
                        .anyMatch(
                                c ->
                                        "co".equals(c.userId())
                                                && "Canonical name"
                                                        .equals(c.coInnovatorFullName())));
    }

    @Test
    void updatingUnrelatedFieldsPreservesScoringAndAuthors() {
        idea.getCoInnovation().add(CoInnovation.builder().coInnovatorFullName("Kept").build());
        var result = service.updateInnovation("idea", request(null, null));
        assertTrue(result.isScore());
        assertEquals(1, result.coAuthorCount());
        verify(coauthors, never()).save(any());
    }

    @Test
    void updatingCanClearAuthorsAndSwitchToUnscored() {
        idea.getCoInnovation().add(CoInnovation.builder().coInnovatorFullName("Old").build());
        var result = service.updateInnovation("idea", request(false, List.of()));
        assertFalse(result.isScore());
        assertEquals(0, result.coAuthorCount());
        assertTrue(idea.getCoInnovation().isEmpty());
    }

    @Test
    void authorCannotAddThemselfOrDuplicateAnAccount() {
        when(users.findById("owner")).thenReturn(Optional.of(owner));
        assertThrows(
                MarkerTemplateValidationException.class,
                () ->
                        service.updateInnovation(
                                "idea",
                                request(
                                        true,
                                        List.of(
                                                new InnovationCoInnovationRequest(
                                                        "Owner", null, null, "owner")))));
    }
}
