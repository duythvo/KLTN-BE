package fit.iuh.evaluation.service;

import fit.iuh.evaluation.dto.MonthlyRatingBatchDto;
import fit.iuh.evaluation.dto.MonthlyRatingImportResultDto;
import fit.iuh.evaluation.dto.MonthlyRatingResponseDto;
import fit.iuh.evaluation.engine.enums.MonthlyRatingGrade;
import fit.iuh.evaluation.entity.EvaluationPeriod;
import fit.iuh.evaluation.entity.MonthlyRating;
import fit.iuh.evaluation.entity.MonthlyRatingBatch;
import fit.iuh.evaluation.entity.MonthlyRatingBatchItem;
import fit.iuh.evaluation.entity.enums.PeriodStatus;
import fit.iuh.evaluation.event.MonthlyRatingsPublishedEvent;
import fit.iuh.evaluation.repository.EvaluationPeriodRepository;
import fit.iuh.evaluation.repository.MonthlyRatingBatchRepository;
import fit.iuh.evaluation.repository.MonthlyRatingRepository;
import fit.iuh.evaluation.service.impl.MonthlyRatingServiceImpl;
import fit.iuh.shared.entity.Department;
import fit.iuh.shared.entity.User;
import fit.iuh.shared.exception.AppException;
import fit.iuh.shared.repository.department.DepartmentRepository;
import fit.iuh.shared.repository.user.UserRepository;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.time.Instant;
import java.util.Collection;
import java.util.Date;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("Điểm xếp loại tháng: nạp Excel, lô chờ duyệt, ban hành (MonthlyRatingService)")
class MonthlyRatingServiceImplTest {

    @Mock private EvaluationPeriodRepository periodRepository;
    @Mock private MonthlyRatingRepository monthlyRatingRepository;
    @Mock private MonthlyRatingBatchRepository batchRepository;
    @Mock private UserRepository userRepository;
    @Mock private DepartmentRepository departmentRepository;
    @Mock private ApplicationEventPublisher eventPublisher;

    @InjectMocks
    private MonthlyRatingServiceImpl monthlyRatingService;

    private EvaluationPeriod samplePeriod;
    private final Department cntt = Department.builder().id("cntt").departmentName("Khoa CNTT").build();
    private final Department kt = Department.builder().id("kt").departmentName("Khoa Kế toán").build();
    private User sampleUser;
    private User otherDeptUser;
    private User secretary;

    @BeforeEach
    void setUp() {
        samplePeriod = EvaluationPeriod.builder()
                .id("period-2024-2025").academicYear("2024-2025").name("Đợt đánh giá 2024-2025")
                .startDate(new Date(System.currentTimeMillis() - 30L * 86_400_000)).personalDeadline(new Date(System.currentTimeMillis() + 10L * 86_400_000))
                .reviewDeadline(new Date(System.currentTimeMillis() + 20L * 86_400_000)).unitDeadline(new Date(System.currentTimeMillis() + 30L * 86_400_000))
                .endDate(new Date(System.currentTimeMillis() + 40L * 86_400_000))
                .status(PeriodStatus.OPEN).build();
        sampleUser = User.builder().id("user-uuid-1").personalId("CB001").fullName("Nguyễn Văn A").department(cntt).build();
        otherDeptUser = User.builder().id("user-uuid-2").personalId("CB002").fullName("Trần Thị B").department(kt).build();
        secretary = User.builder().id("sec-uuid").personalId("TK001").fullName("Thư ký CNTT").department(cntt).build();

        lenient().when(batchRepository.save(any())).thenAnswer(inv -> {
            MonthlyRatingBatch b = inv.getArgument(0);
            if (b.getId() == null) b.setId("batch-new");
            return b;
        });
        signIn("tchc", "ROLE_ADMIN_TCHC");
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    private void signIn(String personalId, String... roles) {
        SecurityContextHolder.getContext().setAuthentication(new TestingAuthenticationToken(personalId, "x", roles));
    }

    private void signInSecretary() {
        signIn("TK001", "ROLE_THU_KY");
        when(userRepository.findByPersonalId("TK001")).thenReturn(Optional.of(secretary));
    }

    /** Excel dạng 1 dòng = 1 tháng: {personalId, month, grade}. */
    private static ByteArrayInputStream rowPerMonth(Object[]... rows) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (Workbook wb = new XSSFWorkbook()) {
            Sheet sheet = wb.createSheet("Ratings");
            Row header = sheet.createRow(0);
            header.createCell(0).setCellValue("Mã nhân sự");
            header.createCell(1).setCellValue("Tháng");
            header.createCell(2).setCellValue("Xếp loại");
            for (int i = 0; i < rows.length; i++) {
                Row r = sheet.createRow(i + 1);
                r.createCell(0).setCellValue((String) rows[i][0]);
                r.createCell(1).setCellValue((Integer) rows[i][1]);
                r.createCell(2).setCellValue((String) rows[i][2]);
            }
            wb.write(out);
        }
        return new ByteArrayInputStream(out.toByteArray());
    }

    private MonthlyRatingBatch submittedBatch() {
        MonthlyRatingBatch batch = MonthlyRatingBatch.builder().id("b1").period(samplePeriod).departmentId("cntt")
                .status(MonthlyRatingBatch.Status.SUBMITTED).itemCount(2).submittedBy("TK001").submittedAt(Instant.now()).build();
        batch.getItems().add(MonthlyRatingBatchItem.builder().batch(batch).userId("user-uuid-1").month(8).year(2024).rating(MonthlyRatingGrade.A).build());
        batch.getItems().add(MonthlyRatingBatchItem.builder().batch(batch).userId("user-uuid-1").month(3).year(2025).rating(MonthlyRatingGrade.NGHI_THAI_SAN).build());
        return batch;
    }

    // ---- Đọc Excel (TC-HC: ban hành ngay) ----

    @Test
    @DisplayName("TC-HC nạp file 1 dòng 1 tháng → ban hành ngay vào bảng chính thức")
    void testImportRowPerMonthSuccess() throws Exception {
        when(periodRepository.findById("period-2024-2025")).thenReturn(Optional.of(samplePeriod));
        when(userRepository.findAll()).thenReturn(List.of(sampleUser));

        MonthlyRatingImportResultDto result = monthlyRatingService.importRatingsStream(
                rowPerMonth(new Object[]{"CB001", 8, "A"}), "period-2024-2025", "tchc");

        assertThat(result.getTotalRows()).isEqualTo(1);
        assertThat(result.getSuccessCount()).isEqualTo(1);
        assertThat(result.getErrorCount()).isZero();
        assertThat(result.getBatchStatus()).isEqualTo(MonthlyRatingBatch.Status.PUBLISHED);
        verify(monthlyRatingRepository).saveAll(org.mockito.ArgumentMatchers.argThat(list -> ((Collection<?>) list).size() == 1));
        verify(eventPublisher).publishEvent(any(MonthlyRatingsPublishedEvent.class));
    }

    @Test
    @DisplayName("Báo lỗi dòng khi Mã cán bộ không tồn tại trong hệ thống")
    void testImportUserNotFound() throws Exception {
        when(periodRepository.findById("period-2024-2025")).thenReturn(Optional.of(samplePeriod));

        MonthlyRatingImportResultDto result = monthlyRatingService.importRatingsStream(
                rowPerMonth(new Object[]{"UNKNOWN_CB", 9, "B"}), "period-2024-2025", "tchc");

        assertThat(result.getTotalRows()).isEqualTo(1);
        assertThat(result.getSuccessCount()).isZero();
        assertThat(result.getErrorCount()).isEqualTo(1);
        assertThat(result.getErrors().getFirst().getReason()).contains("không tồn tại");
        verify(monthlyRatingRepository, never()).saveAll(any());
        verify(batchRepository, never()).save(any());
    }

    @Test
    @DisplayName("Nạp thành công file dạng ma trận 12 tháng")
    void testImportMatrixModeSuccess() throws Exception {
        when(periodRepository.findById("period-2024-2025")).thenReturn(Optional.of(samplePeriod));
        when(userRepository.findAll()).thenReturn(List.of(sampleUser));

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
                new ByteArrayInputStream(out.toByteArray()), "period-2024-2025", "tchc");

        assertThat(result.getTotalRows()).isEqualTo(1);
        assertThat(result.getSuccessCount()).isEqualTo(1);
        assertThat(result.getErrorCount()).isZero();
        verify(monthlyRatingRepository).saveAll(org.mockito.ArgumentMatchers.argThat(list -> ((Collection<?>) list).size() == 3));
    }

    // ---- Thư ký Khoa nạp → lô chờ duyệt ----

    @Test
    @DisplayName("TC-07: Thư ký nạp cho đơn vị mình → lô SUBMITTED, chưa ghi vào bảng chính thức, lô chờ cũ bị thay thế")
    void secretaryImportCreatesSubmittedBatch() throws Exception {
        signInSecretary();
        when(periodRepository.findById("period-2024-2025")).thenReturn(Optional.of(samplePeriod));
        when(userRepository.findAll()).thenReturn(List.of(sampleUser));
        MonthlyRatingBatch oldPending = MonthlyRatingBatch.builder().id("old").period(samplePeriod).departmentId("cntt")
                .status(MonthlyRatingBatch.Status.SUBMITTED).submittedAt(Instant.now()).build();
        when(batchRepository.findByPeriodIdAndDepartmentIdAndStatus("period-2024-2025", "cntt", MonthlyRatingBatch.Status.SUBMITTED))
                .thenReturn(List.of(oldPending));

        MonthlyRatingImportResultDto result = monthlyRatingService.importRatingsStream(
                rowPerMonth(new Object[]{"CB001", 8, "A"}, new Object[]{"CB001", 9, "A"}), "period-2024-2025", "TK001");

        assertThat(result.getBatchStatus()).isEqualTo(MonthlyRatingBatch.Status.SUBMITTED);
        assertThat(result.getMessage()).contains("chờ Phòng TC-HC duyệt");
        assertThat(oldPending.getStatus()).isEqualTo(MonthlyRatingBatch.Status.WITHDRAWN);
        verify(monthlyRatingRepository, never()).saveAll(any());
        verify(eventPublisher, never()).publishEvent(any());

        ArgumentCaptor<MonthlyRatingBatch> saved = ArgumentCaptor.forClass(MonthlyRatingBatch.class);
        verify(batchRepository, atLeastOnce()).save(saved.capture());
        MonthlyRatingBatch batch = saved.getAllValues().getLast();
        assertThat(batch.getDepartmentId()).isEqualTo("cntt");
        assertThat(batch.getItems()).hasSize(2);
    }

    @Test
    @DisplayName("TC-M1: Thư ký nạp file có cán bộ khoa khác → từ chối cả tệp, liệt kê dòng sai, không lưu gì")
    void secretaryImportWithOutsideStaffRejectsWholeFile() throws Exception {
        signInSecretary();
        when(periodRepository.findById("period-2024-2025")).thenReturn(Optional.of(samplePeriod));
        when(userRepository.findAll()).thenReturn(List.of(sampleUser, otherDeptUser));

        MonthlyRatingImportResultDto result = monthlyRatingService.importRatingsStream(
                rowPerMonth(new Object[]{"CB001", 8, "A"}, new Object[]{"CB002", 8, "A"}), "period-2024-2025", "TK001");

        assertThat(result.getBatchId()).isNull();
        assertThat(result.getSuccessCount()).isZero();
        assertThat(result.getMessage()).contains("Tệp bị từ chối");
        assertThat(result.getErrors()).anyMatch(e -> e.getRowNumber() == 3 && e.getReason().contains("không thuộc đơn vị"));
        verify(batchRepository, never()).save(any());
        verify(monthlyRatingRepository, never()).saveAll(any());
    }

    @Test
    @DisplayName("Người không có vai trò nạp điểm → bị từ chối")
    void importWithoutRoleIsUnauthorized() {
        signIn("gv", "ROLE_GIANG_VIEN");
        when(periodRepository.findById("period-2024-2025")).thenReturn(Optional.of(samplePeriod));
        assertThatThrownBy(() -> monthlyRatingService.importRatingsStream(
                rowPerMonth(new Object[]{"CB001", 8, "A"}), "period-2024-2025", "gv"))
                .isInstanceOf(AppException.class);
    }

    // ---- TC-HC ban hành / trả lại ----

    @Test
    @DisplayName("TC-HC ban hành lô → chép điểm vào bảng chính thức (ghi đè điểm cũ), phát sự kiện")
    void publishCopiesToOfficialTable() {
        MonthlyRatingBatch batch = submittedBatch();
        when(batchRepository.findById("b1")).thenReturn(Optional.of(batch));
        MonthlyRating existing = MonthlyRating.builder().id("r-old").userId("user-uuid-1").period(samplePeriod)
                .month(8).year(2024).rating(MonthlyRatingGrade.B).build();
        when(monthlyRatingRepository.findByPeriodId("period-2024-2025")).thenReturn(List.of(existing));

        MonthlyRatingBatchDto dto = monthlyRatingService.publishBatch("b1", "tchc");

        assertThat(dto.getStatus()).isEqualTo(MonthlyRatingBatch.Status.PUBLISHED);
        assertThat(dto.getReviewedBy()).isEqualTo("tchc");
        assertThat(existing.getRating()).isEqualTo(MonthlyRatingGrade.A);
        verify(monthlyRatingRepository).saveAll(org.mockito.ArgumentMatchers.argThat(list -> ((Collection<?>) list).size() == 2));
        ArgumentCaptor<MonthlyRatingsPublishedEvent> event = ArgumentCaptor.forClass(MonthlyRatingsPublishedEvent.class);
        verify(eventPublisher).publishEvent(event.capture());
        assertThat(event.getValue().departmentId()).isEqualTo("cntt");
        assertThat(event.getValue().userIds()).containsExactly("user-uuid-1");
    }

    @Test
    @DisplayName("Thư ký Khoa không được ban hành lô")
    void secretaryCannotPublish() {
        signInSecretary();
        assertThatThrownBy(() -> monthlyRatingService.publishBatch("b1", "TK001")).isInstanceOf(AppException.class);
        verify(monthlyRatingRepository, never()).saveAll(any());
    }

    @Test
    @DisplayName("Chỉ lô đang chờ duyệt mới được ban hành")
    void cannotPublishTwice() {
        MonthlyRatingBatch batch = submittedBatch();
        batch.setStatus(MonthlyRatingBatch.Status.PUBLISHED);
        when(batchRepository.findById("b1")).thenReturn(Optional.of(batch));
        assertThatThrownBy(() -> monthlyRatingService.publishBatch("b1", "tchc")).isInstanceOf(AppException.class);
    }

    @Test
    @DisplayName("Trả lại lô bắt buộc có lý do; trả lại không ghi vào bảng chính thức")
    void rejectRequiresReason() {
        assertThatThrownBy(() -> monthlyRatingService.rejectBatch("b1", " ", "tchc")).isInstanceOf(AppException.class);

        MonthlyRatingBatch batch = submittedBatch();
        when(batchRepository.findById("b1")).thenReturn(Optional.of(batch));
        MonthlyRatingBatchDto dto = monthlyRatingService.rejectBatch("b1", "Sai điểm tháng 3", "tchc");
        assertThat(dto.getStatus()).isEqualTo(MonthlyRatingBatch.Status.REJECTED);
        assertThat(dto.getRejectReason()).isEqualTo("Sai điểm tháng 3");
        verify(monthlyRatingRepository, never()).saveAll(any());
    }

    // ---- Phạm vi xem ----

    @Test
    @DisplayName("Thư ký Khoa chỉ xem điểm chính thức và lô của đơn vị mình")
    void secretaryReadsOnlyOwnUnit() {
        signInSecretary();
        when(userRepository.findByDepartment_Id("cntt")).thenReturn(List.of(sampleUser));
        when(monthlyRatingRepository.findByUserIdInAndPeriodIdOrderByMonthAsc(any(), eq("period-2024-2025")))
                .thenReturn(List.of(MonthlyRating.builder().id("r1").userId("user-uuid-1").month(8).year(2024).rating(MonthlyRatingGrade.A).build()));

        List<MonthlyRatingResponseDto> ratings = monthlyRatingService.getRatingsByPeriod("period-2024-2025");
        assertThat(ratings).hasSize(1);
        assertThat(ratings.getFirst().getPersonalId()).isEqualTo("CB001");
        verify(monthlyRatingRepository, never()).findByPeriodId(any());

        MonthlyRatingBatch otherUnit = submittedBatch();
        otherUnit.setDepartmentId("kt");
        when(batchRepository.findById("b-kt")).thenReturn(Optional.of(otherUnit));
        assertThatThrownBy(() -> monthlyRatingService.getBatch("b-kt")).isInstanceOf(AppException.class);
    }

    // ---- Khóa theo trạng thái đợt / chốt danh sách bình xét ----

    @Test
    @DisplayName("Đợt không mở (nháp / đã đóng): không nạp, không ban hành điểm tháng")
    void periodNotOpenBlocksImportAndPublish() throws Exception {
        samplePeriod.setStatus(PeriodStatus.CLOSED);
        when(periodRepository.findById("period-2024-2025")).thenReturn(Optional.of(samplePeriod));
        assertThatThrownBy(() -> monthlyRatingService.importRatingsStream(rowPerMonth(new Object[]{"CB001", 8, "A"}), "period-2024-2025", "tchc"))
                .isInstanceOf(AppException.class).hasMessageContaining("không ở trạng thái mở");
        MonthlyRatingBatch batch = submittedBatch();
        when(batchRepository.findById("b1")).thenReturn(Optional.of(batch));
        assertThatThrownBy(() -> monthlyRatingService.publishBatch("b1", "tchc", true))
                .isInstanceOf(AppException.class).hasMessageContaining("không ở trạng thái mở");
        verify(monthlyRatingRepository, never()).saveAll(any());
    }

    @Test
    @DisplayName("Sau khi chốt danh sách: thư ký bị chặn; TC-HC phải xác nhận (allowAfterFreeze) mới ban hành")
    void afterListFrozenOnlySchoolWithConfirmation() throws Exception {
        samplePeriod.setReviewDeadline(new Date(System.currentTimeMillis() - 1000));
        when(periodRepository.findById("period-2024-2025")).thenReturn(Optional.of(samplePeriod));

        signInSecretary();
        assertThatThrownBy(() -> monthlyRatingService.importRatingsStream(rowPerMonth(new Object[]{"CB001", 8, "A"}), "period-2024-2025", "TK001"))
                .isInstanceOf(AppException.class).hasMessageContaining("thư ký đơn vị không nạp");

        signIn("tchc", "ROLE_ADMIN_TCHC");
        MonthlyRatingBatch batch = submittedBatch();
        when(batchRepository.findById("b1")).thenReturn(Optional.of(batch));
        assertThatThrownBy(() -> monthlyRatingService.publishBatch("b1", "tchc"))
                .isInstanceOf(AppException.class)
                .satisfies(ex -> assertThat(((AppException) ex).getErrorCode()).isEqualTo(fit.iuh.shared.exception.ErrorCode.RATINGS_AFTER_LIST_FROZEN));
        verify(monthlyRatingRepository, never()).saveAll(any());

        when(monthlyRatingRepository.findByPeriodId("period-2024-2025")).thenReturn(List.of());
        assertThat(monthlyRatingService.publishBatch("b1", "tchc", true).getStatus()).isEqualTo(MonthlyRatingBatch.Status.PUBLISHED);
    }
}
