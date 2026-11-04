package fit.iuh.evaluation.service;

import fit.iuh.evaluation.audit.AuditLogRepository;
import fit.iuh.evaluation.dto.UnitEvaluationRequestDto;
import fit.iuh.evaluation.dto.UnitEvaluationResponseDto;
import fit.iuh.evaluation.engine.enums.AnnualEvaluationRating;
import fit.iuh.evaluation.engine.enums.DisciplineSeverity;
import fit.iuh.evaluation.entity.DisciplineRecord;
import fit.iuh.evaluation.entity.EvaluationPeriod;
import fit.iuh.evaluation.entity.UnitEvaluation;
import fit.iuh.evaluation.entity.enums.PeriodStatus;
import fit.iuh.evaluation.entity.enums.UnitEvaluationStatus;
import fit.iuh.evaluation.repository.DisciplineRecordRepository;
import fit.iuh.evaluation.repository.EvaluationPeriodRepository;
import fit.iuh.evaluation.repository.PersonalEvaluationRepository;
import fit.iuh.evaluation.repository.UnitEvaluationRepository;
import fit.iuh.evaluation.service.impl.UnitEvaluationServiceImpl;
import fit.iuh.shared.entity.Department;
import fit.iuh.shared.entity.User;
import fit.iuh.shared.exception.AppException;
import fit.iuh.shared.exception.ErrorCode;
import fit.iuh.shared.repository.department.DepartmentRepository;
import fit.iuh.shared.repository.user.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("Kiểm thử Nghiệp vụ Đánh giá Đơn vị (UnitEvaluationService - Module 2)")
class UnitEvaluationServiceImplTest {

    @Mock UnitEvaluationRepository unitEvaluationRepository;
    @Mock EvaluationPeriodRepository periodRepository;
    @Mock DepartmentRepository departmentRepository;
    @Mock UserRepository userRepository;
    @Mock PersonalEvaluationRepository personalEvaluationRepository;
    @Mock DisciplineRecordRepository disciplineRecordRepository;
    @Mock AuditLogRepository auditLogRepository;

    @InjectMocks
    UnitEvaluationServiceImpl unitEvaluationService;

    EvaluationPeriod openPeriod;
    Department testDept;
    User staff1;

    @BeforeEach
    void setUp() {
        openPeriod = EvaluationPeriod.builder()
                .id("period-01")
                .academicYear("2026-2027")
                .name("Đợt đánh giá 2026-2027")
                .startDate(new Date(System.currentTimeMillis() - 86400000L * 30))
                .personalDeadline(new Date(System.currentTimeMillis() + 86400000L * 5))
                .unitDeadline(new Date(System.currentTimeMillis() + 86400000L * 10))
                .endDate(new Date(System.currentTimeMillis() + 86400000L * 20))
                .status(PeriodStatus.OPEN)
                .build();

        testDept = Department.builder()
                .id("dept-01")
                .departmentName("Khoa Công nghệ Thông tin")
                .departmentCode("FIT")
                .build();

        staff1 = User.builder()
                .id("user-01")
                .personalId("CB001")
                .fullName("TS. Nguyễn Văn A")
                .build();
    }

    @Test
    @DisplayName("Lưu nháp đánh giá đơn vị (Mẫu 06, 07, 08) thành công")
    void testSaveDraft_Success() {
        when(periodRepository.findById("period-01")).thenReturn(Optional.of(openPeriod));
        when(departmentRepository.findById("dept-01")).thenReturn(Optional.of(testDept));
        when(unitEvaluationRepository.findByPeriodIdAndDepartmentId("period-01", "dept-01"))
                .thenReturn(Optional.empty());
        when(userRepository.findByDepartment_Id("dept-01")).thenReturn(List.of(staff1));
        when(unitEvaluationRepository.save(any(UnitEvaluation.class))).thenAnswer(i -> {
            UnitEvaluation u = i.getArgument(0);
            u.setId("eval-01");
            return u;
        });

        UnitEvaluationRequestDto req = UnitEvaluationRequestDto.builder()
                .periodId("period-01")
                .departmentId("dept-01")
                .workReportSummary("Báo cáo công tác năm học...")
                .totalSelfScore(95.5)
                .proposedRating(AnnualEvaluationRating.HOAN_THANH_TOT_NHIEM_VU)
                .attendeeCount(40)
                .totalStaffCount(42)
                .voteRatio(95.2)
                .build();

        UnitEvaluationResponseDto res = unitEvaluationService.saveDraft(req, "TRUONG_KHOA_01");
        assertNotNull(res);
        assertEquals(UnitEvaluationStatus.DRAFT, res.getStatus());
        assertEquals(95.5, res.getTotalSelfScore());
    }

    @Test
    @DisplayName("Nộp chính thức đánh giá đơn vị thành công trước hạn chót 20/7")
    void testSubmit_Success_BeforeDeadline() {
        when(periodRepository.findById("period-01")).thenReturn(Optional.of(openPeriod));
        when(departmentRepository.findById("dept-01")).thenReturn(Optional.of(testDept));
        when(unitEvaluationRepository.findByPeriodIdAndDepartmentIdWithLock("period-01", "dept-01"))
                .thenReturn(Optional.empty());
        when(userRepository.findByDepartment_Id("dept-01")).thenReturn(List.of(staff1));
        when(unitEvaluationRepository.save(any(UnitEvaluation.class))).thenAnswer(i -> {
            UnitEvaluation u = i.getArgument(0);
            u.setId("eval-01");
            return u;
        });

        UnitEvaluationRequestDto req = UnitEvaluationRequestDto.builder()
                .periodId("period-01")
                .departmentId("dept-01")
                .totalSelfScore(98.0)
                .proposedRating(AnnualEvaluationRating.HOAN_THANH_XUAT_SAC_NHIEM_VU)
                .build();

        UnitEvaluationResponseDto res = unitEvaluationService.submitUnitEvaluation(req, "TRUONG_KHOA_01");
        assertNotNull(res);
        assertEquals(UnitEvaluationStatus.SUBMITTED, res.getStatus());
        assertNotNull(res.getSubmittedAt());
    }

    @Test
    @DisplayName("Chặn nộp đánh giá đơn vị khi đã quá hạn chót 20/7")
    void testSubmit_DeadlineExceeded_ThrowsException() {
        openPeriod.setUnitDeadline(new Date(System.currentTimeMillis() - 1000L)); // Đã quá hạn

        when(periodRepository.findById("period-01")).thenReturn(Optional.of(openPeriod));
        when(departmentRepository.findById("dept-01")).thenReturn(Optional.of(testDept));

        UnitEvaluationRequestDto req = UnitEvaluationRequestDto.builder()
                .periodId("period-01")
                .departmentId("dept-01")
                .proposedRating(AnnualEvaluationRating.HOAN_THANH_TOT_NHIEM_VU)
                .build();

        AppException ex = assertThrows(AppException.class, () ->
                unitEvaluationService.submitUnitEvaluation(req, "TRUONG_KHOA_01")
        );
        assertEquals(ErrorCode.PERIOD_DEADLINE_EXCEEDED, ex.getErrorCode());
    }

    @Test
    @DisplayName("Bất biến Kỷ luật: Đơn vị có người bị Cảnh cáo không được tự xếp loại Xuất sắc/Tốt")
    void testSubmit_DisciplineRatingCapViolated_ThrowsException() {
        when(periodRepository.findById("period-01")).thenReturn(Optional.of(openPeriod));
        when(departmentRepository.findById("dept-01")).thenReturn(Optional.of(testDept));
        when(unitEvaluationRepository.findByPeriodIdAndDepartmentIdWithLock("period-01", "dept-01"))
                .thenReturn(Optional.empty());
        when(userRepository.findByDepartment_Id("dept-01")).thenReturn(List.of(staff1));

        // Giả lập staff1 bị kỷ luật CẢNH CÁO trong năm
        DisciplineRecord warningRecord = DisciplineRecord.builder()
                .id("disc-01")
                .userId(staff1.getId())
                .disciplineLevel(DisciplineSeverity.WARNING)
                .effectiveFrom(LocalDate.now().minusMonths(2))
                .build();
        when(disciplineRecordRepository.findActiveDisciplinesForUsersInPeriod(anyList(), any(), any()))
                .thenReturn(List.of(warningRecord));

        UnitEvaluationRequestDto req = UnitEvaluationRequestDto.builder()
                .periodId("period-01")
                .departmentId("dept-01")
                .proposedRating(AnnualEvaluationRating.HOAN_THANH_XUAT_SAC_NHIEM_VU) // Cố tình xin Xuất sắc
                .build();

        AppException ex = assertThrows(AppException.class, () ->
                unitEvaluationService.submitUnitEvaluation(req, "TRUONG_KHOA_01")
        );
        assertEquals(ErrorCode.RATING_CAP_VIOLATED, ex.getErrorCode());
    }

    @Test
    @DisplayName("Thẩm định cấp Trường thành công")
    void testAppraiseUnitEvaluation_Success() {
        UnitEvaluation eval = UnitEvaluation.builder()
                .id("eval-01")
                .period(openPeriod)
                .departmentId("dept-01")
                .status(UnitEvaluationStatus.SUBMITTED)
                .build();

        when(unitEvaluationRepository.findById("eval-01")).thenReturn(Optional.of(eval));
        when(departmentRepository.findById("dept-01")).thenReturn(Optional.of(testDept));
        when(unitEvaluationRepository.save(any())).thenReturn(eval);

        UnitEvaluationResponseDto res = unitEvaluationService.appraiseUnitEvaluation(
                "eval-01", 92.0, AnnualEvaluationRating.HOAN_THANH_TOT_NHIEM_VU, "Đạt chuẩn", "ADMIN_TCHC"
        );
        assertEquals(UnitEvaluationStatus.APPRAISED, res.getStatus());
        assertEquals(92.0, res.getAppraisalScore());
    }
}

