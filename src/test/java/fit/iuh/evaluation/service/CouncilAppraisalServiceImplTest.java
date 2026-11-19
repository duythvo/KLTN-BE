package fit.iuh.evaluation.service;

import fit.iuh.evaluation.dto.CouncilAppraisalSummaryDto;
import fit.iuh.evaluation.dto.CouncilReviewRequestDto;
import fit.iuh.evaluation.dto.CouncilReviewResponseDto;
import fit.iuh.evaluation.dto.EmulationDecisionRequestDto;
import fit.iuh.evaluation.dto.EmulationDecisionResponseDto;
import fit.iuh.evaluation.entity.EmulationDecision;
import fit.iuh.evaluation.entity.EmulationDossier;
import fit.iuh.evaluation.entity.EmulationNomination;
import fit.iuh.evaluation.entity.EvaluationPeriod;
import fit.iuh.evaluation.entity.enums.CouncilReviewStatus;
import fit.iuh.evaluation.entity.enums.EmulationDecisionStatus;
import fit.iuh.evaluation.entity.enums.EmulationDossierStatus;
import fit.iuh.evaluation.entity.enums.NominationType;
import fit.iuh.evaluation.entity.enums.PeriodStatus;
import fit.iuh.evaluation.repository.*;
import fit.iuh.evaluation.service.impl.CouncilAppraisalServiceImpl;
import fit.iuh.shared.entity.Department;
import fit.iuh.shared.entity.User;
import fit.iuh.shared.exception.AppException;
import fit.iuh.shared.repository.department.DepartmentRepository;
import fit.iuh.shared.repository.user.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("Kiểm thử Nghiệp vụ Thẩm định Toàn trường & Ra Quyết định (CouncilAppraisalService - Module 4)")
class CouncilAppraisalServiceImplTest {

    @Mock EvaluationPeriodRepository periodRepository;
    @Mock EmulationDossierRepository dossierRepository;
    @Mock EmulationNominationRepository nominationRepository;
    @Mock CouncilReviewRepository councilReviewRepository;
    @Mock PaperBallotResultRepository paperBallotRepository;
    @Mock EmulationDecisionRepository decisionRepository;
    @Mock UserRepository userRepository;
    @Mock DepartmentRepository departmentRepository;
    @Mock fit.iuh.evaluation.repository.PersonalEvaluationRepository personalEvaluationRepository;

    @InjectMocks
    CouncilAppraisalServiceImpl appraisalService;

    EvaluationPeriod period;
    Department deptCntt;
    EmulationDossier dossierCntt;
    User adminUser;

    @BeforeEach
    void setUp() {
        period = EvaluationPeriod.builder()
                .id("period-2026-2027")
                .academicYear("2026-2027")
                .name("Đợt Đánh giá & Thi đua 2026-2027")
                .status(PeriodStatus.OPEN)
                .build();

        deptCntt = Department.builder()
                .id("dept-cntt-uuid")
                .departmentName("Khoa Công nghệ Thông tin")
                .departmentCode("CNTT")
                .build();

        dossierCntt = EmulationDossier.builder()
                .id("dossier-cntt-001")
                .period(period)
                .departmentId("dept-cntt-uuid")
                .status(EmulationDossierStatus.SUBMITTED)
                .totalEligibleLdtt(20)
                .cstdcsQuota(3) // 15% của 20 = 3
                .cstdcsNominatedCount(3)
                .isCeilingExceeded(false)
                .build();

        adminUser = User.builder()
                .id("usr-admin")
                .personalId("admin")
                .fullName("Quản trị viên TC-HC")
                .build();
    }

    @Test
    @DisplayName("Thống kê thẩm định toàn trường & Kiểm soát trần 20% CSTĐCS chuẩn xác")
    void testGetAppraisalSummaryCalculatesSchoolCeiling() {
        when(periodRepository.findById("period-2026-2027")).thenReturn(Optional.of(period));
        when(dossierRepository.findByPeriodId("period-2026-2027")).thenReturn(List.of(dossierCntt));
        when(departmentRepository.findAll()).thenReturn(List.of(deptCntt));
        when(councilReviewRepository.findByDossierId(dossierCntt.getId())).thenReturn(Optional.empty());
        when(nominationRepository.findByDossierId(dossierCntt.getId())).thenReturn(List.of());

        CouncilAppraisalSummaryDto summary = appraisalService.getAppraisalSummary("period-2026-2027");

        assertThat(summary).isNotNull();
        assertThat(summary.getTotalEligibleLdttAllSchool()).isEqualTo(20);
        // Trần 20% toàn trường của 20 LĐTT = 4
        assertThat(summary.getSchoolCstdcsCeiling()).isEqualTo(4);
        assertThat(summary.getTotalCstdcsNominatedAllSchool()).isEqualTo(3);
        assertThat(summary.getIsSchoolCeilingExceeded()).isFalse();
        assertThat(summary.getDepartments()).hasSize(1);
    }

    @Test
    @DisplayName("Thẩm định cuốn chiếu: Duyệt thông qua hồ sơ đơn vị")
    void testReviewDossierApproved() {
        when(dossierRepository.findById("dossier-cntt-001")).thenReturn(Optional.of(dossierCntt));
        when(userRepository.findByPersonalId("admin")).thenReturn(Optional.of(adminUser));
        when(councilReviewRepository.findByDossierId("dossier-cntt-001")).thenReturn(Optional.empty());
        when(councilReviewRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        CouncilReviewRequestDto req = CouncilReviewRequestDto.builder()
                .dossierId("dossier-cntt-001")
                .reviewStatus(CouncilReviewStatus.APPROVED)
                .comments("Hồ sơ hợp lệ, đủ biên bản và trong trần 15%")
                .build();

        CouncilReviewResponseDto res = appraisalService.reviewDossier(req, "admin");

        assertThat(res).isNotNull();
        assertThat(res.getReviewStatus()).isEqualTo(CouncilReviewStatus.APPROVED);
        assertThat(dossierCntt.getStatus()).isEqualTo(EmulationDossierStatus.COUNCIL_APPROVED);
        verify(dossierRepository).save(dossierCntt);
    }

    @Test
    @DisplayName("Thẩm định cuốn chiếu: Trả về yêu cầu đơn vị điều chỉnh")
    void testReviewDossierReturned() {
        when(dossierRepository.findById("dossier-cntt-001")).thenReturn(Optional.of(dossierCntt));
        when(userRepository.findByPersonalId("admin")).thenReturn(Optional.of(adminUser));
        when(councilReviewRepository.findByDossierId("dossier-cntt-001")).thenReturn(Optional.empty());
        when(councilReviewRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        CouncilReviewRequestDto req = CouncilReviewRequestDto.builder()
                .dossierId("dossier-cntt-001")
                .reviewStatus(CouncilReviewStatus.RETURNED)
                .comments("Biên bản họp thiếu chữ ký của Trưởng đơn vị")
                .build();

        CouncilReviewResponseDto res = appraisalService.reviewDossier(req, "admin");

        assertThat(res).isNotNull();
        assertThat(res.getReviewStatus()).isEqualTo(CouncilReviewStatus.RETURNED);
        assertThat(dossierCntt.getStatus()).isEqualTo(EmulationDossierStatus.RETURNED);
        assertThat(dossierCntt.getCouncilNote()).contains("Yêu cầu đơn vị điều chỉnh");
    }

    @Test
    @DisplayName("Quyết định bỏ qua hồ sơ bị trả về và ghi nhận kết quả chính thức cho cán bộ đơn vị được duyệt")
    void testDecisionSkipsReturnedDossiersAndFinalizesStaff() {
        EmulationDossier returned = EmulationDossier.builder().id("dossier-ret").period(period).departmentId("dept-other")
                .status(EmulationDossierStatus.RETURNED).build();
        when(decisionRepository.existsByPeriodId("period-2026-2027")).thenReturn(false);
        when(periodRepository.findById("period-2026-2027")).thenReturn(Optional.of(period));
        when(dossierRepository.findByPeriodId("period-2026-2027")).thenReturn(List.of(dossierCntt, returned));
        when(nominationRepository.findByDossierId(dossierCntt.getId())).thenReturn(List.of());
        when(decisionRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        User staff = User.builder().id("usr-gv").build();
        when(userRepository.findByDepartment_Id("dept-cntt-uuid")).thenReturn(List.of(staff));
        var eval = fit.iuh.evaluation.entity.PersonalEvaluation.builder().userId("usr-gv")
                .status(fit.iuh.evaluation.entity.enums.PersonalEvaluationStatus.UNIT_REVIEWED).build();
        when(personalEvaluationRepository.findByPeriodIdAndUserIdIn("period-2026-2027", List.of("usr-gv"))).thenReturn(List.of(eval));

        appraisalService.issueEmulationDecision(EmulationDecisionRequestDto.builder().periodId("period-2026-2027").decisionNumber("1/QĐ").build(), "admin");

        assertThat(returned.getStatus()).isEqualTo(EmulationDossierStatus.RETURNED);
        assertThat(dossierCntt.getStatus()).isEqualTo(EmulationDossierStatus.COUNCIL_APPROVED);
        assertThat(eval.getStatus()).isEqualTo(fit.iuh.evaluation.entity.enums.PersonalEvaluationStatus.FINAL_APPROVED);
        verify(nominationRepository, org.mockito.Mockito.never()).findByDossierId("dossier-ret");
    }

    @Test
    @DisplayName("Ban hành Quyết định khen thưởng thành công và chuyển đợt sang ARCHIVED")
    void testIssueEmulationDecisionSuccess() {
        when(decisionRepository.existsByPeriodId("period-2026-2027")).thenReturn(false);
        when(periodRepository.findById("period-2026-2027")).thenReturn(Optional.of(period));
        when(dossierRepository.findByPeriodId("period-2026-2027")).thenReturn(List.of(dossierCntt));

        EmulationNomination nom = EmulationNomination.builder()
                .id("nom-01")
                .dossier(dossierCntt)
                .userId(adminUser.getId())
                .nominationType(NominationType.INDIVIDUAL)
                .awardTitle("TITLE_CSTDCS")
                .isRecommended(true)
                .build();
        when(nominationRepository.findByDossierId(dossierCntt.getId())).thenReturn(List.of(nom));
        when(decisionRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        EmulationDecisionRequestDto req = EmulationDecisionRequestDto.builder()
                .periodId("period-2026-2027")
                .decisionNumber("1234/QĐ-ĐHCN")
                .signDate(new Date())
                .signerName("GS.TS. Phan Hồng Hải")
                .signerTitle("Hiệu trưởng")
                .documentUrl("https://storage.iuh.edu.vn/decisions/2026/qd_1234.pdf")
                .summary("Quyết định khen thưởng thi đua năm học 2026-2027")
                .build();

        EmulationDecisionResponseDto res = appraisalService.issueEmulationDecision(req, "admin");

        assertThat(res).isNotNull();
        assertThat(res.getDecisionNumber()).isEqualTo("1234/QĐ-ĐHCN");
        assertThat(res.getTotalCstdcsCount()).isEqualTo(1);
        assertThat(period.getStatus()).isEqualTo(PeriodStatus.ARCHIVED);
        verify(periodRepository).save(period);
    }

    @Test
    @DisplayName("Ban hành Quyết định thất bại khi đợt đã có quyết định trước đó")
    void testIssueDecisionFailsWhenAlreadyIssued() {
        when(decisionRepository.existsByPeriodId("period-2026-2027")).thenReturn(true);

        EmulationDecisionRequestDto req = EmulationDecisionRequestDto.builder()
                .periodId("period-2026-2027")
                .decisionNumber("1234/QĐ-ĐHCN")
                .signDate(new Date())
                .signerName("Hiệu trưởng")
                .build();

        assertThatThrownBy(() -> appraisalService.issueEmulationDecision(req, "admin"))
                .isInstanceOf(AppException.class)
                .hasMessageContaining("đã có quyết định khen thưởng");
    }
}

