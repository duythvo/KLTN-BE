package fit.iuh.evaluation.service;

import fit.iuh.evaluation.audit.AuditLogRepository;
import fit.iuh.evaluation.dto.MonthlyRatingImportResultDto;
import fit.iuh.evaluation.engine.enums.MonthlyRatingGrade;
import fit.iuh.evaluation.entity.EvaluationPeriod;
import fit.iuh.evaluation.entity.MonthlyRating;
import fit.iuh.evaluation.entity.enums.PeriodStatus;
import fit.iuh.evaluation.repository.EvaluationPeriodRepository;
import fit.iuh.evaluation.repository.MonthlyRatingRepository;
import fit.iuh.evaluation.service.impl.MonthlyRatingServiceImpl;
import fit.iuh.shared.entity.User;
import fit.iuh.shared.repository.user.UserRepository;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.Date;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("Kiểm thử Dịch vụ Import Xếp loại tháng (MonthlyRatingService)")
class MonthlyRatingServiceImplTest {

    @Mock
    private EvaluationPeriodRepository periodRepository;

    @Mock
    private MonthlyRatingRepository monthlyRatingRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private AuditLogRepository auditLogRepository;

    @InjectMocks
    private MonthlyRatingServiceImpl monthlyRatingService;

    private EvaluationPeriod samplePeriod;
    private User sampleUser;

    @BeforeEach
    void setUp() {
        samplePeriod = EvaluationPeriod.builder()
                .id("period-2024-2025")
                .academicYear("2024-2025")
                .name("Đợt đánh giá 2024-2025")
                .startDate(new Date())
                .personalDeadline(new Date())
                .unitDeadline(new Date())
                .endDate(new Date())
                .status(PeriodStatus.OPEN)
                .build();

        sampleUser = User.builder()
                .id("user-uuid-1")
                .personalId("CB001")
                .fullName("Nguyễn Văn A")
                .build();
    }

    @Test
    @DisplayName("Import thành công file Excel dạng 1 dòng 1 tháng")
    void testImportRowPerMonthSuccess() throws Exception {
        when(periodRepository.findById("period-2024-2025")).thenReturn(Optional.of(samplePeriod));
        when(userRepository.findByPersonalId("CB001")).thenReturn(Optional.of(sampleUser));
        when(monthlyRatingRepository.findByUserIdAndPeriodIdAndMonthAndYear(any(), any(), anyInt(), anyInt()))
                .thenReturn(Optional.empty());

        // Tạo Excel mock
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (Workbook wb = new XSSFWorkbook()) {
            Sheet sheet = wb.createSheet("Ratings");
            Row header = sheet.createRow(0);
            header.createCell(0).setCellValue("STT");
            header.createCell(1).setCellValue("Mã nhân sự");
            header.createCell(2).setCellValue("Họ tên");
            header.createCell(3).setCellValue("Tháng");
            header.createCell(4).setCellValue("Xếp loại");

            Row r1 = sheet.createRow(1);
            r1.createCell(0).setCellValue(1);
            r1.createCell(1).setCellValue("CB001");
            r1.createCell(2).setCellValue("Nguyễn Văn A");
            r1.createCell(3).setCellValue(8);
            r1.createCell(4).setCellValue("A");

            wb.write(out);
        }

        MonthlyRatingImportResultDto result = monthlyRatingService.importRatingsStream(
                new ByteArrayInputStream(out.toByteArray()), "period-2024-2025", "ADMIN_USER");

        assertThat(result.getTotalRows()).isEqualTo(1);
        assertThat(result.getSuccessCount()).isEqualTo(1);
        assertThat(result.getErrorCount()).isZero();
        verify(monthlyRatingRepository, times(1)).save(any(MonthlyRating.class));
    }

    @Test
    @DisplayName("Báo lỗi dòng khi Mã cán bộ không tồn tại trong hệ thống")
    void testImportUserNotFound() throws Exception {
        when(periodRepository.findById("period-2024-2025")).thenReturn(Optional.of(samplePeriod));
        when(userRepository.findByPersonalId("UNKNOWN_CB")).thenReturn(Optional.empty());

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (Workbook wb = new XSSFWorkbook()) {
            Sheet sheet = wb.createSheet("Ratings");
            Row header = sheet.createRow(0);
            header.createCell(0).setCellValue("Mã nhân sự");
            header.createCell(1).setCellValue("Tháng");
            header.createCell(2).setCellValue("Xếp loại");

            Row r1 = sheet.createRow(1);
            r1.createCell(0).setCellValue("UNKNOWN_CB");
            r1.createCell(1).setCellValue(9);
            r1.createCell(2).setCellValue("B");

            wb.write(out);
        }

        MonthlyRatingImportResultDto result = monthlyRatingService.importRatingsStream(
                new ByteArrayInputStream(out.toByteArray()), "period-2024-2025", "ADMIN_USER");

        assertThat(result.getTotalRows()).isEqualTo(1);
        assertThat(result.getSuccessCount()).isZero();
        assertThat(result.getErrorCount()).isEqualTo(1);
        assertThat(result.getErrors().getFirst().getReason()).contains("không tồn tại");
        verify(monthlyRatingRepository, never()).save(any());
    }

    @Test
    @DisplayName("Import thành công file dạng Matrix 12 tháng")
    void testImportMatrixModeSuccess() throws Exception {
        when(periodRepository.findById("period-2024-2025")).thenReturn(Optional.of(samplePeriod));
        when(userRepository.findByPersonalId("CB001")).thenReturn(Optional.of(sampleUser));
        when(monthlyRatingRepository.findByUserIdAndPeriodIdAndMonthAndYear(any(), any(), anyInt(), anyInt()))
                .thenReturn(Optional.empty());

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (Workbook wb = new XSSFWorkbook()) {
            Sheet sheet = wb.createSheet("MatrixRatings");
            Row header = sheet.createRow(0);
            header.createCell(0).setCellValue("Mã cán bộ");
            header.createCell(1).setCellValue("Họ tên");
            header.createCell(2).setCellValue("Tháng 8");
            header.createCell(3).setCellValue("Tháng 9");
            header.createCell(4).setCellValue("Tháng 10");

            Row r1 = sheet.createRow(1);
            r1.createCell(0).setCellValue("CB001");
            r1.createCell(1).setCellValue("Nguyễn Văn A");
            r1.createCell(2).setCellValue("A");
            r1.createCell(3).setCellValue("A");
            r1.createCell(4).setCellValue("B");

            wb.write(out);
        }

        MonthlyRatingImportResultDto result = monthlyRatingService.importRatingsStream(
                new ByteArrayInputStream(out.toByteArray()), "period-2024-2025", "ADMIN_USER");

        assertThat(result.getTotalRows()).isEqualTo(1);
        assertThat(result.getSuccessCount()).isEqualTo(1);
        assertThat(result.getErrorCount()).isZero();
        verify(monthlyRatingRepository, times(3)).save(any(MonthlyRating.class));
    }
}

