package fit.iuh.evaluation.service.impl;

import fit.iuh.evaluation.entity.EvaluationPeriod;
import fit.iuh.evaluation.entity.enums.PeriodStatus;
import fit.iuh.shared.exception.AppException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Date;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("Điều phối giai đoạn: các mốc hạn luôn đúng thứ tự")
class EvaluationPeriodStageTest {

    private static final long DAY = 24L * 3600 * 1000;

    private static EvaluationPeriod period(long now) {
        return EvaluationPeriod.builder().id("p1")
                .startDate(new Date(now - 30 * DAY))
                .personalDeadline(new Date(now + 2 * DAY))
                .reviewDeadline(new Date(now + 5 * DAY))
                .unitDeadline(new Date(now + 9 * DAY))
                .endDate(new Date(now + 12 * DAY))
                .status(PeriodStatus.OPEN).activeStage("STAGE_1_INDIVIDUAL").build();
    }

    private static void assertOrdered(EvaluationPeriod p) {
        assertThat(p.getPersonalDeadline()).isAfter(p.getStartDate());
        assertThat(p.getReviewDeadline()).isAfter(p.getPersonalDeadline());
        assertThat(p.getUnitDeadline()).isAfter(p.getReviewDeadline());
        assertThat(p.getEndDate()).isAfterOrEqualTo(p.getUnitDeadline());
    }

    @Test
    @DisplayName("Kết thúc sớm GĐ1: chốt hạn cá nhân, GĐ2 mở với hạn duyệt trong tương lai")
    void endStage1() {
        long now = System.currentTimeMillis();
        EvaluationPeriod p = period(now);
        EvaluationPeriodServiceImpl.moveToStage(p, "STAGE_2_PARTY_REVIEW", now, now + 5 * DAY);

        assertThat(p.getPersonalDeadline().getTime()).isLessThan(now);
        assertThat(p.getReviewDeadline().getTime()).isGreaterThan(now);
        assertThat(p.getActiveStage()).isEqualTo("STAGE_2_PARTY_REVIEW");
        assertOrdered(p);
    }

    @Test
    @DisplayName("Kết thúc sớm GĐ2: chốt danh sách bình xét (hạn duyệt về quá khứ), hạn đơn vị còn")
    void endStage2FreezesList() {
        long now = System.currentTimeMillis();
        EvaluationPeriod p = period(now);
        p.setPersonalDeadline(new Date(now - DAY));
        EvaluationPeriodServiceImpl.moveToStage(p, "STAGE_3_UNIT_MEETING", now, now + 7 * DAY);

        assertThat(p.getPersonalDeadline().getTime()).isEqualTo(now - DAY); // mốc đã qua giữ nguyên
        assertThat(p.getReviewDeadline().getTime()).isLessThan(now);
        assertThat(p.getUnitDeadline().getTime()).isGreaterThan(now);
        assertOrdered(p);
    }

    @Test
    @DisplayName("Mở lại GĐ1 từ GĐ4: mọi mốc sau được đẩy lùi để giữ thứ tự")
    void reopenStage1FromCouncil() {
        long now = System.currentTimeMillis();
        EvaluationPeriod p = period(now);
        p.setPersonalDeadline(new Date(now - 10 * DAY));
        p.setReviewDeadline(new Date(now - 8 * DAY));
        p.setUnitDeadline(new Date(now - 5 * DAY));
        p.setEndDate(new Date(now + DAY));
        EvaluationPeriodServiceImpl.moveToStage(p, "STAGE_1_INDIVIDUAL", now, now + 7 * DAY);

        assertThat(p.getPersonalDeadline().getTime()).isEqualTo(now + 7 * DAY);
        assertThat(p.getStatus()).isEqualTo(PeriodStatus.OPEN);
        assertOrdered(p);
    }

    @Test
    @DisplayName("Đóng đợt: mọi mốc về quá khứ, trạng thái CLOSED")
    void closePeriod() {
        long now = System.currentTimeMillis();
        EvaluationPeriod p = period(now);
        EvaluationPeriodServiceImpl.moveToStage(p, "STAGE_5_DECISION_ARCHIVE", now, now);

        assertThat(p.getEndDate().getTime()).isLessThan(now);
        assertThat(p.getStatus()).isEqualTo(PeriodStatus.CLOSED);
        assertOrdered(p);
    }

    @Test
    @DisplayName("Tạo / sửa đợt: hạn duyệt phải nằm giữa hạn cá nhân và hạn đơn vị")
    void validatesMilestoneOrder() {
        Date start = new Date(0), personal = new Date(10 * DAY), unit = new Date(20 * DAY), end = new Date(30 * DAY);
        assertThatThrownBy(() -> EvaluationPeriodServiceImpl.validateMilestoneOrder(start, personal, new Date(5 * DAY), unit, end))
                .isInstanceOf(AppException.class).hasMessageContaining("Hạn duyệt hồ sơ phải sau hạn nộp hồ sơ cá nhân");
        assertThatThrownBy(() -> EvaluationPeriodServiceImpl.validateMilestoneOrder(start, personal, new Date(25 * DAY), unit, end))
                .isInstanceOf(AppException.class).hasMessageContaining("Hạn nộp hồ sơ đơn vị phải sau hạn duyệt hồ sơ");
        EvaluationPeriodServiceImpl.validateMilestoneOrder(start, personal, new Date(15 * DAY), unit, end);
    }

    private static EvaluationPeriodServiceImpl serviceWithOtherOpen(boolean otherOpen) {
        var repo = org.mockito.Mockito.mock(fit.iuh.evaluation.repository.EvaluationPeriodRepository.class);
        org.mockito.Mockito.when(repo.existsByStatusAndIdNot(org.mockito.ArgumentMatchers.eq(PeriodStatus.OPEN), org.mockito.ArgumentMatchers.any()))
                .thenReturn(otherOpen);
        return new EvaluationPeriodServiceImpl(repo, org.mockito.Mockito.mock(fit.iuh.evaluation.repository.RuleSetRepository.class));
    }

    @Test
    @DisplayName("Trạng thái đợt chỉ đi đúng chiều: Nháp → Mở → Đóng → Lưu trữ (Đóng → Mở để mở lại)")
    void statusTransitions() {
        EvaluationPeriodServiceImpl svc = serviceWithOtherOpen(false);
        EvaluationPeriod p = EvaluationPeriod.builder().id("p1").status(PeriodStatus.DRAFT).build();
        svc.changeStatus(p, PeriodStatus.OPEN);
        svc.changeStatus(p, PeriodStatus.CLOSED);
        svc.changeStatus(p, PeriodStatus.OPEN);
        svc.changeStatus(p, PeriodStatus.CLOSED);
        svc.changeStatus(p, PeriodStatus.ARCHIVED);
        assertThat(p.getStatus()).isEqualTo(PeriodStatus.ARCHIVED);
        assertThatThrownBy(() -> svc.changeStatus(p, PeriodStatus.OPEN)).isInstanceOf(AppException.class);

        EvaluationPeriod open = EvaluationPeriod.builder().id("p2").status(PeriodStatus.OPEN).build();
        assertThatThrownBy(() -> svc.changeStatus(open, PeriodStatus.DRAFT)).isInstanceOf(AppException.class);
    }

    @Test
    @DisplayName("Chỉ một đợt OPEN: không mở được khi đã có đợt khác đang mở")
    void singleOpenPeriod() {
        EvaluationPeriodServiceImpl svc = serviceWithOtherOpen(true);
        EvaluationPeriod p = EvaluationPeriod.builder().id("p1").status(PeriodStatus.DRAFT).build();
        assertThatThrownBy(() -> svc.changeStatus(p, PeriodStatus.OPEN))
                .isInstanceOf(AppException.class).hasMessageContaining("đợt đánh giá khác");
        assertThat(p.getStatus()).isEqualTo(PeriodStatus.DRAFT);
    }
}
