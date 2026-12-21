package fit.iuh.innovation.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import fit.iuh.innovation.entity.Innovation;
import fit.iuh.innovation.entity.InnovationRound;
import fit.iuh.innovation.entity.RecognitionDecision;
import fit.iuh.innovation.entity.enums.InnovationStatus;
import fit.iuh.innovation.repository.innovation.InnovationRepository;
import fit.iuh.innovation.repository.innovation.InnovationRoundRepository;
import fit.iuh.innovation.repository.innovation.RecognitionDecisionRepository;
import fit.iuh.innovation.service.innovation.RecognitionDecisionService;
import fit.iuh.innovation.service.innovation.impl.RecognitionDecisionServiceImpl;
import fit.iuh.innovation.service.innovation.support.InnovationSchedule;
import fit.iuh.notification.service.NotificationService;
import fit.iuh.shared.configuration.StorageProperties;
import fit.iuh.shared.exception.AppException;
import fit.iuh.shared.service.storage.FileStorageService;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

class RecognitionDecisionServiceTest {
    private final RecognitionDecisionRepository decisions =
            mock(RecognitionDecisionRepository.class);
    private final InnovationRepository innovations = mock(InnovationRepository.class);
    private final InnovationRoundRepository rounds = mock(InnovationRoundRepository.class);
    private final FileStorageService storage = mock(FileStorageService.class);
    private final NotificationService notifications = mock(NotificationService.class);
    private final RecognitionDecisionService service =
            new RecognitionDecisionServiceImpl(
                    decisions,
                    innovations,
                    rounds,
                    storage,
                    new StorageProperties(),
                    notifications);
    private final InnovationRound round = InnovationRound.builder().id("r1").name("Đợt 1").build();
    private final MockMultipartFile pdf =
            new MockMultipartFile(
                    "file",
                    "qd.pdf",
                    "application/pdf",
                    "%PDF-1.7 test".getBytes(StandardCharsets.US_ASCII));

    private Innovation idea(String id, InnovationStatus status) {
        return Innovation.builder()
                .id(id)
                .innovationName("SK " + id)
                .status(status)
                .innovationRound(round)
                .build();
    }

    @BeforeEach
    void setUp() {
        when(rounds.findById("r1")).thenReturn(Optional.of(round));
        when(storage.store(any(java.io.InputStream.class), anyString(), anyString()))
                .thenReturn("recognition-decisions/x/qd.pdf");
        when(decisions.save(any()))
                .thenAnswer(
                        inv -> {
                            RecognitionDecision d = inv.getArgument(0);
                            d.setId("d1");
                            return d;
                        });
    }

    @Test
    void publishRecognizesOnlyThePickedSchoolApprovedInnovations() {
        Innovation a = idea("a", InnovationStatus.TRUONG_APPROVED),
                b = idea("b", InnovationStatus.TRUONG_APPROVED);
        when(innovations.findAllById(any())).thenReturn(List.of(a, b));

        var view =
                service.publish(
                        "r1", " 123/QĐ-ĐHCN ", InnovationSchedule.today(), List.of("a", "b"), pdf);

        assertEquals("123/QĐ-ĐHCN", view.decisionNumber());
        assertEquals(2, view.innovations().size());
        for (Innovation i : List.of(a, b)) {
            assertEquals(InnovationStatus.FINAL_APPROVED, i.getStatus());
            assertEquals("d1", i.getRecognitionDecision().getId());
        }
    }

    @Test
    void publishRejectsInnovationsTheSchoolHasNotApproved() {
        Innovation pending = idea("a", InnovationStatus.PENDING_TRUONG_REVIEW);
        when(innovations.findAllById(any())).thenReturn(List.of(pending));

        assertThrows(
                AppException.class,
                () -> service.publish("r1", "1/QĐ", InnovationSchedule.today(), List.of("a"), pdf));
        assertEquals(InnovationStatus.PENDING_TRUONG_REVIEW, pending.getStatus());
        verify(decisions, never()).save(any());
    }

    @Test
    void publishNeedsANumberUnusedThisYearAPastDateAndAPdf() {
        when(innovations.findAllById(any()))
                .thenReturn(List.of(idea("a", InnovationStatus.TRUONG_APPROVED)));
        var today = InnovationSchedule.today();
        assertThrows(
                AppException.class, () -> service.publish("r1", " ", today, List.of("a"), pdf));
        assertThrows(
                AppException.class,
                () -> service.publish("r1", "1/QĐ", today.plusDays(1), List.of("a"), pdf));
        assertThrows(
                AppException.class, () -> service.publish("r1", "1/QĐ", today, List.of(), pdf));
        assertThrows(
                AppException.class,
                () ->
                        service.publish(
                                "r1",
                                "1/QĐ",
                                today,
                                List.of("a"),
                                new MockMultipartFile(
                                        "file",
                                        "qd.pdf",
                                        "application/pdf",
                                        "not a pdf".getBytes(StandardCharsets.US_ASCII))));
        when(decisions.existsNumberInYear("1/QĐ", today.getYear())).thenReturn(true);
        assertThrows(
                AppException.class, () -> service.publish("r1", "1/QĐ", today, List.of("a"), pdf));
        verify(decisions, never()).save(any());
    }

    @Test
    @SuppressWarnings("unchecked")
    void publishNotifiesTheAuthorAndEveryCoAuthorWithTheirOwnKey() {
        var author = fit.iuh.shared.entity.User.builder().id("u-author").build();
        var coAuthor = fit.iuh.shared.entity.User.builder().id("u-co").build();
        Innovation a = idea("a", InnovationStatus.TRUONG_APPROVED);
        a.setUser(author);
        a.setCoInnovation(
                new java.util.HashSet<>(
                        java.util.Set.of(
                                fit.iuh.innovation.entity.CoInnovation.builder()
                                        .user(coAuthor)
                                        .build())));
        when(innovations.findAllById(any())).thenReturn(List.of(a));

        service.publish("r1", "9/QĐ", InnovationSchedule.today(), List.of("a"), pdf);

        var sent = org.mockito.ArgumentCaptor.forClass(java.util.Collection.class);
        verify(notifications).send(sent.capture());
        List<NotificationService.Message> messages = List.copyOf(sent.getValue());
        assertEquals(
                java.util.Set.of("u-author", "u-co"),
                messages.stream()
                        .map(NotificationService.Message::userId)
                        .collect(java.util.stream.Collectors.toSet()));
        // khóa chống trùng là duy nhất toàn bảng: mỗi người nhận phải có khóa riêng
        assertEquals(
                messages.size(),
                messages.stream().map(NotificationService.Message::dedupKey).distinct().count());
    }
}
