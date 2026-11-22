package fit.iuh.notification;

import fit.iuh.evaluation.entity.EvaluationPeriod;
import fit.iuh.evaluation.entity.PersonalEvaluation;
import fit.iuh.evaluation.entity.enums.PeriodStatus;
import fit.iuh.evaluation.entity.enums.PersonalEvaluationStatus;
import fit.iuh.evaluation.repository.EvaluationPeriodRepository;
import fit.iuh.evaluation.repository.PersonalEvaluationRepository;
import fit.iuh.shared.entity.Department;
import fit.iuh.shared.entity.User;
import fit.iuh.shared.repository.user.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.Collection;
import java.util.Date;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("Nhắc hạn nộp hồ sơ cá nhân (TC-08)")
class NotificationSchedulerTest {
    @Mock EvaluationPeriodRepository periods;
    @Mock PersonalEvaluationRepository evaluations;
    @Mock UserRepository users;
    @Mock NotificationService notifications;
    NotificationScheduler scheduler;

    private final LocalDate deadline = LocalDate.of(2027, 7, 10);
    private final Department cntt = Department.builder().id("cntt").build();

    @BeforeEach
    void setUp() {
        scheduler = new NotificationScheduler(periods, evaluations, users, notifications, List.of(1, 3));
    }

    private void givenOpenPeriod() {
        EvaluationPeriod p = EvaluationPeriod.builder().id("p1").name("Năm học 2026-2027").status(PeriodStatus.OPEN)
                .personalDeadline(Date.from(deadline.atTime(23, 59).atZone(NotificationScheduler.VN).toInstant())).build();
        when(periods.findByStatus(PeriodStatus.OPEN)).thenReturn(List.of(p));
    }

    @Test
    @DisplayName("Mốc nhắc: còn ≤ 3 ngày → D3, còn ≤ 1 ngày → D1, quá hạn hoặc còn xa → không nhắc")
    void milestones() {
        assertEquals(3, scheduler.milestoneFor(3));
        assertEquals(3, scheduler.milestoneFor(2)); // máy chủ tắt hôm còn 3 ngày → hôm sau nhắc bù mốc D3
        assertEquals(1, scheduler.milestoneFor(1));
        assertEquals(1, scheduler.milestoneFor(0));
        assertNull(scheduler.milestoneFor(4));
        assertNull(scheduler.milestoneFor(-1));
    }

    @Test
    @DisplayName("Chỉ nhắc cán bộ chưa nộp (chưa có hồ sơ, DRAFT, RETURNED); bỏ tài khoản bị khóa / không thuộc đơn vị")
    @SuppressWarnings("unchecked")
    void remindsOnlyPendingStaff() {
        givenOpenPeriod();
        User noDossier = User.builder().id("u-none").department(cntt).build();
        User draft = User.builder().id("u-draft").department(cntt).build();
        User returned = User.builder().id("u-returned").department(cntt).build();
        User submitted = User.builder().id("u-submitted").department(cntt).build();
        User locked = User.builder().id("u-locked").department(cntt).disabled(true).build();
        User noDept = User.builder().id("u-admin").build();
        // the repository query drops locked accounts and users without a department (locked, noDept)
        when(users.findEvaluatedStaffIds()).thenReturn(List.of(noDossier.getId(), draft.getId(), returned.getId(), submitted.getId()));
        when(evaluations.findByPeriodId("p1")).thenReturn(List.of(
                PersonalEvaluation.builder().userId("u-draft").status(PersonalEvaluationStatus.DRAFT).build(),
                PersonalEvaluation.builder().userId("u-returned").status(PersonalEvaluationStatus.RETURNED).build(),
                PersonalEvaluation.builder().userId("u-submitted").status(PersonalEvaluationStatus.SUBMITTED).build()));

        scheduler.remindPersonalDeadlines(deadline.minusDays(3));

        ArgumentCaptor<Collection<NotificationService.Message>> sent = ArgumentCaptor.forClass(Collection.class);
        verify(notifications).send(sent.capture());
        assertEquals(List.of("u-none", "u-draft", "u-returned"),
                sent.getValue().stream().map(NotificationService.Message::userId).toList());
        NotificationService.Message first = sent.getValue().iterator().next();
        assertEquals("REMIND:p1:u-none:D3", first.dedupKey());
        assertTrue(first.title().contains("còn 3 ngày"));
        assertTrue(first.content().contains("10/07/2027"));
    }

    @Test
    @DisplayName("Còn 5 ngày hoặc đã quá hạn → không gửi")
    void noReminderOutsideWindow() {
        givenOpenPeriod();
        assertEquals(0, scheduler.remindPersonalDeadlines(deadline.minusDays(5)));
        assertEquals(0, scheduler.remindPersonalDeadlines(deadline.plusDays(1)));
        verify(notifications, never()).send(any());
    }

    @Test
    @DisplayName("Nhắc người duyệt trước hạn duyệt: bí thư (quản lý là Đảng viên chờ nhận xét) và trưởng đơn vị (hồ sơ chờ duyệt)")
    @SuppressWarnings("unchecked")
    void remindsReviewersBeforeReviewDeadline() {
        LocalDate review = LocalDate.of(2027, 7, 15);
        EvaluationPeriod p = EvaluationPeriod.builder().id("p1").name("Năm học 2026-2027").status(PeriodStatus.OPEN)
                .reviewDeadline(Date.from(review.atTime(17, 0).atZone(NotificationScheduler.VN).toInstant())).build();
        when(periods.findByStatus(PeriodStatus.OPEN)).thenReturn(List.of(p));
        Department dept = Department.builder().id("cntt").headUserId("u-head").build();
        User head = User.builder().id("u-head").department(dept).build();
        User manager = User.builder().id("u-mgr").department(dept).build();
        User lecturer = User.builder().id("u-gv").department(dept).build();
        fit.iuh.shared.entity.Role bt = new fit.iuh.shared.entity.Role();
        bt.setName("BI_THU_CHI_BO");
        User secretary = User.builder().id("u-bt").department(dept).partyCellId("cell").roles(java.util.Set.of(bt)).build();
        when(evaluations.findByPeriodId("p1")).thenReturn(List.of(
                PersonalEvaluation.builder().userId("u-mgr").status(PersonalEvaluationStatus.SUBMITTED)
                        .isManager(true).isPartyMember(true).partyCellId("cell").build(),
                PersonalEvaluation.builder().userId("u-gv").status(PersonalEvaluationStatus.SUBMITTED).build(),
                PersonalEvaluation.builder().userId("u-ok").status(PersonalEvaluationStatus.UNIT_APPROVED).build()));
        when(users.findAllById(any())).thenReturn(List.of(manager, lecturer));
        when(users.findByRoles_Name("BI_THU_CHI_BO")).thenReturn(List.of(secretary));
        when(users.findByDepartment_Id("cntt")).thenReturn(List.of(head, manager, lecturer, secretary));

        scheduler.remindReviewDeadlines(review.minusDays(1));

        ArgumentCaptor<Collection<NotificationService.Message>> sent = ArgumentCaptor.forClass(Collection.class);
        verify(notifications).send(sent.capture());
        List<NotificationService.Message> msgs = List.copyOf(sent.getValue());
        assertEquals(List.of("u-bt", "u-head"), msgs.stream().map(NotificationService.Message::userId).toList());
        assertTrue(msgs.get(0).content().contains("1 hồ sơ viên chức quản lý là Đảng viên"));
        assertTrue(msgs.get(1).content().contains("còn 2 hồ sơ chưa duyệt"));
        assertEquals(NotificationScheduler.UNIT_REVIEW_LINK, msgs.get(1).link());
        assertEquals("REMIND_REVIEW:p1:UNIT:cntt:u-head:D1", msgs.get(1).dedupKey());
    }
}
