package fit.iuh.evaluation.service;

import fit.iuh.evaluation.dto.EmulationDossierRequestDto;
import fit.iuh.evaluation.dto.EmulationDossierResponseDto;
import fit.iuh.evaluation.dto.EmulationNominationDto;
import fit.iuh.evaluation.engine.enums.AnnualEvaluationRating;
import fit.iuh.evaluation.entity.EmulationDossier;
import fit.iuh.evaluation.entity.EvaluationPeriod;
import fit.iuh.evaluation.entity.PersonalEvaluation;
import fit.iuh.evaluation.entity.enums.EmulationDossierStatus;
import fit.iuh.evaluation.entity.enums.NominationType;
import fit.iuh.evaluation.entity.enums.PeriodStatus;
import fit.iuh.evaluation.repository.EmulationDossierRepository;
import fit.iuh.evaluation.repository.EmulationNominationRepository;
import fit.iuh.evaluation.repository.EvaluationPeriodRepository;
import fit.iuh.evaluation.repository.PersonalEvaluationRepository;
import fit.iuh.evaluation.service.impl.EmulationDossierServiceImpl;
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

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("Kiểm thử Nghiệp vụ Bình xét Thi đua & Trần 15% (EmulationDossierService - Module 3)")
class EmulationDossierServiceImplTest {

    @Mock EmulationDossierRepository dossierRepository;
    @Mock fit.iuh.evaluation.policy.EvaluationAccessPolicy access;
    @Mock EmulationNominationRepository nominationRepository;
    @Mock EvaluationPeriodRepository periodRepository;
    @Mock DepartmentRepository departmentRepository;
    @Mock UserRepository userRepository;
    @Mock PersonalEvaluationRepository personalEvaluationRepository;
    @Mock fit.iuh.evaluation.voting.repository.VoteSessionRepository voteSessionRepository;
    @Mock fit.iuh.evaluation.voting.repository.VoteCandidateRepository voteCandidateRepository;

    @InjectMocks
    EmulationDossierServiceImpl emulationDossierService;

    EvaluationPeriod openPeriod;
    Department testDept;
    List<User> staffList;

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

        // Tạo 20 cán bộ
        staffList = new ArrayList<>();
        for (int i = 1; i <= 20; i++) {
            staffList.add(User.builder()
                    .id("user-" + i)
                    .personalId("CB00" + i)
                    .fullName("Giảng viên " + i)
                    .build());
        }
    }

    private void mockEligibleLdtt(int count) {
        when(userRepository.findByDepartment_Id("dept-01")).thenReturn(staffList);
        List<PersonalEvaluation> evals = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            evals.add(PersonalEvaluation.builder()
                    .userId(staffList.get(i).getId())
                    .status(fit.iuh.evaluation.entity.enums.PersonalEvaluationStatus.UNIT_APPROVED) // only dossiers approved by the unit head count
                    .selfRating(AnnualEvaluationRating.HOAN_THANH_TOT_NHIEM_VU)
                    .registeredTitlesJson("[\"TITLE_LDTT_CN\"]")
                    .build());
        }
        when(personalEvaluationRepository.findByPeriodIdAndUserIdIn(eq("period-01"), anyList()))
                .thenReturn(evals);
    }

    @Test
    @DisplayName("Nộp hồ sơ thi đua thành công khi số CSTĐCS nằm trong chỉ tiêu trần 15%")
    void testSubmitDossier_Success_WithinCeiling() {
        // 20 người đạt LĐTT -> chỉ tiêu trần: floor(20 * 15 / 100) = 3 CSTĐCS
        mockEligibleLdtt(20);

        when(periodRepository.findById("period-01")).thenReturn(Optional.of(openPeriod));
        when(departmentRepository.findById("dept-01")).thenReturn(Optional.of(testDept));
        when(dossierRepository.findByPeriodIdAndDepartmentIdWithLock("period-01", "dept-01"))
                .thenReturn(Optional.empty());
        when(dossierRepository.save(any(EmulationDossier.class))).thenAnswer(i -> {
            EmulationDossier d = i.getArgument(0);
            d.setId("dossier-01");
            return d;
        });

        // Đề xuất đúng 3 CSTĐCS
        List<EmulationNominationDto> nominations = List.of(
                EmulationNominationDto.builder().userId("user-1").awardTitle("TITLE_CSTĐCS").isRecommended(true).build(),
                EmulationNominationDto.builder().userId("user-2").awardTitle("TITLE_CSTĐCS").isRecommended(true).build(),
                EmulationNominationDto.builder().userId("user-3").awardTitle("TITLE_CSTĐCS").isRecommended(true).build()
        );

        EmulationDossierRequestDto req = EmulationDossierRequestDto.builder()
                .periodId("period-01")
                .departmentId("dept-01")
                .proposalNumber("15/TTr-FIT")
                .meetingMinutesNumber("15/BB-FIT")
                .scannedMinutesUrl("https://storage.iuh.edu.vn/minutes.pdf")
                .nominations(nominations)
                .build();

        EmulationDossierResponseDto res = emulationDossierService.submitDossier(req, "TRUONG_KHOA_01");
        assertNotNull(res);
        assertEquals(EmulationDossierStatus.SUBMITTED, res.getStatus());
        assertEquals(20, res.getTotalEligibleLdtt());
        assertEquals(3, res.getCstdcsQuota());
        assertEquals(3, res.getCstdcsNominatedCount());
        assertFalse(res.getIsCeilingExceeded());
    }

    @Test
    @DisplayName("Đề cử bị gửi lặp (cùng người, CSTĐCS/CSTDCS) chỉ tính một lần và chỉ lưu một bản")
    void testSubmitDossier_DuplicateNominationsCountedOnce() {
        mockEligibleLdtt(20); // trần: 3 CSTĐCS

        when(periodRepository.findById("period-01")).thenReturn(Optional.of(openPeriod));
        when(departmentRepository.findById("dept-01")).thenReturn(Optional.of(testDept));
        when(dossierRepository.findByPeriodIdAndDepartmentIdWithLock("period-01", "dept-01"))
                .thenReturn(Optional.empty());
        when(dossierRepository.save(any(EmulationDossier.class))).thenAnswer(i -> {
            EmulationDossier d = i.getArgument(0);
            d.setId("dossier-01");
            return d;
        });

        List<EmulationNominationDto> nominations = List.of(
                EmulationNominationDto.builder().userId("user-1").awardTitle("TITLE_CSTĐCS").isRecommended(true).build(),
                EmulationNominationDto.builder().userId("user-1").awardTitle("TITLE_CSTDCS").isRecommended(true).build(),
                EmulationNominationDto.builder().userId("user-2").awardTitle("TITLE_CSTĐCS").isRecommended(true).build(),
                EmulationNominationDto.builder().userId("user-3").awardTitle("TITLE_CSTĐCS").isRecommended(true).build(),
                EmulationNominationDto.builder().userId("user-1").awardTitle("TITLE_LDTT_CN").isRecommended(true).build()
        );
        EmulationDossierRequestDto req = EmulationDossierRequestDto.builder()
                .periodId("period-01").departmentId("dept-01")
                .proposalNumber("15/TTr-FIT").meetingMinutesNumber("15/BB-FIT")
                .scannedMinutesUrl("https://storage.iuh.edu.vn/minutes.pdf")
                .nominations(nominations)
                .build();

        EmulationDossierResponseDto res = emulationDossierService.submitDossier(req, "TRUONG_KHOA_01");

        assertEquals(3, res.getCstdcsNominatedCount());
        assertFalse(res.getIsCeilingExceeded());
        // user-1: một bản CSTĐCS + một bản LĐTT (hai danh hiệu khác nhau vẫn giữ)
        assertEquals(4, res.getNominations().size());
    }

    @Test
    @DisplayName("Bị chặn khi số CSTĐCS vượt trần 15% mà không có văn bản giải trình")
    void testSubmitDossier_CeilingExceededWithoutExplanation_ThrowsException() {
        // 20 người LĐTT -> chỉ tiêu trần: 3 CSTĐCS
        mockEligibleLdtt(20);

        when(periodRepository.findById("period-01")).thenReturn(Optional.of(openPeriod));
        when(departmentRepository.findById("dept-01")).thenReturn(Optional.of(testDept));
        when(dossierRepository.findByPeriodIdAndDepartmentIdWithLock("period-01", "dept-01"))
                .thenReturn(Optional.empty());

        // Đề xuất 4 CSTĐCS (vượt quá 3)
        List<EmulationNominationDto> nominations = List.of(
                EmulationNominationDto.builder().userId("user-1").awardTitle("TITLE_CSTĐCS").isRecommended(true).build(),
                EmulationNominationDto.builder().userId("user-2").awardTitle("TITLE_CSTĐCS").isRecommended(true).build(),
                EmulationNominationDto.builder().userId("user-3").awardTitle("TITLE_CSTĐCS").isRecommended(true).build(),
                EmulationNominationDto.builder().userId("user-4").awardTitle("TITLE_CSTĐCS").isRecommended(true).build()
        );

        EmulationDossierRequestDto req = EmulationDossierRequestDto.builder()
                .periodId("period-01")
                .departmentId("dept-01")
                .scannedMinutesUrl("https://storage.iuh.edu.vn/minutes.pdf")
                .hasExceptionExplanation(false) // Không giải trình
                .nominations(nominations)
                .build();

        AppException ex = assertThrows(AppException.class, () ->
                emulationDossierService.submitDossier(req, "TRUONG_KHOA_01")
        );
        assertEquals(ErrorCode.CEILING_15_PERCENT_EXCEEDED, ex.getErrorCode());
    }

    @Test
    @DisplayName("Cơ chế Soft-block: Vượt trần có văn bản giải trình được duyệt chuyển PENDING_COUNCIL_EXCEPTION")
    void testSubmitDossier_CeilingExceededWithExplanation_SoftBlockSuccess() {
        // 20 người LĐTT -> chỉ tiêu trần: 3 CSTĐCS
        mockEligibleLdtt(20);

        when(periodRepository.findById("period-01")).thenReturn(Optional.of(openPeriod));
        when(departmentRepository.findById("dept-01")).thenReturn(Optional.of(testDept));
        when(dossierRepository.findByPeriodIdAndDepartmentIdWithLock("period-01", "dept-01"))
                .thenReturn(Optional.empty());
        when(dossierRepository.save(any(EmulationDossier.class))).thenAnswer(i -> {
            EmulationDossier d = i.getArgument(0);
            d.setId("dossier-01");
            return d;
        });

        // Đề xuất 4 CSTĐCS và CÓ GIẢI TRÌNH
        List<EmulationNominationDto> nominations = List.of(
                EmulationNominationDto.builder().userId("user-1").awardTitle("TITLE_CSTĐCS").isRecommended(true).build(),
                EmulationNominationDto.builder().userId("user-2").awardTitle("TITLE_CSTĐCS").isRecommended(true).build(),
                EmulationNominationDto.builder().userId("user-3").awardTitle("TITLE_CSTĐCS").isRecommended(true).build(),
                EmulationNominationDto.builder().userId("user-4").awardTitle("TITLE_CSTĐCS").isRecommended(true).build()
        );

        EmulationDossierRequestDto req = EmulationDossierRequestDto.builder()
                .periodId("period-01")
                .departmentId("dept-01")
                .scannedMinutesUrl("https://storage.iuh.edu.vn/minutes.pdf")
                .hasExceptionExplanation(true)
                .exceptionExplanationText("Đơn vị có cá nhân đạt giải thưởng khoa học cấp Quốc tế đột xuất...")
                .nominations(nominations)
                .build();

        EmulationDossierResponseDto res = emulationDossierService.submitDossier(req, "TRUONG_KHOA_01");
        assertNotNull(res);
        assertEquals(EmulationDossierStatus.PENDING_COUNCIL_EXCEPTION, res.getStatus());
        assertTrue(res.getIsCeilingExceeded());
        assertTrue(res.getHasExceptionExplanation());
    }

    @Test
    @DisplayName("Bắt buộc phải đính kèm bản scan Biên bản hoặc Tờ trình thi đua")
    void testSubmitDossier_WithoutScanAttachments_ThrowsException() {
        when(periodRepository.findById("period-01")).thenReturn(Optional.of(openPeriod));
        when(departmentRepository.findById("dept-01")).thenReturn(Optional.of(testDept));
        when(dossierRepository.findByPeriodIdAndDepartmentIdWithLock("period-01", "dept-01"))
                .thenReturn(Optional.empty());

        EmulationDossierRequestDto req = EmulationDossierRequestDto.builder()
                .periodId("period-01")
                .departmentId("dept-01")
                .scannedMinutesUrl("") // Trống
                .scannedProposalUrl("")
                .build();

        AppException ex = assertThrows(AppException.class, () ->
                emulationDossierService.submitDossier(req, "TRUONG_KHOA_01")
        );
        assertEquals(ErrorCode.INVALID_REQUEST, ex.getErrorCode());
    }
}

