package fit.iuh.evaluation.history;

import fit.iuh.evaluation.history.AchievementHistoryService.Item;
import fit.iuh.evaluation.history.AchievementRecord.Kind;
import fit.iuh.evaluation.history.AchievementRecord.Source;
import fit.iuh.evaluation.history.AchievementRecord.Status;
import fit.iuh.evaluation.history.AchievementRecord.SubjectType;
import fit.iuh.shared.entity.Department;
import fit.iuh.shared.entity.User;
import fit.iuh.shared.exception.AppException;
import fit.iuh.shared.repository.user.UserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("Lịch sử thi đua hợp nhất (cá nhân + đơn vị)")
class AchievementHistoryServiceTest {
    @Mock AchievementRecordRepository records;
    @Mock UserRepository users;
    @InjectMocks AchievementHistoryServiceImpl service;

    private final Department cntt = Department.builder().id("cntt").build();
    private final Department kt = Department.builder().id("kt").build();
    private final User staff = User.builder().id("u1").personalId("gv1").fullName("GV Một").department(cntt).build();
    private final User leader = User.builder().id("u2").personalId("tk1").fullName("Trưởng khoa").department(cntt).build();
    private final User otherLeader = User.builder().id("u3").personalId("tk2").department(kt).build();

    private void signIn(User u, String... roles) {
        SecurityContextHolder.getContext().setAuthentication(new TestingAuthenticationToken(u.getPersonalId(), "x", roles));
        lenient().when(users.findByPersonalId(u.getPersonalId())).thenReturn(Optional.of(u));
    }

    @BeforeEach
    void defaults() {
        signIn(staff);
        lenient().when(records.save(any())).thenAnswer(inv -> inv.getArgument(0));
    }

    @AfterEach
    void signOut() {
        SecurityContextHolder.clearContext();
    }

    private static Item item(Kind kind, String year, AchievementCode code, String content) {
        return new Item(null, kind, year, code, content, "123/QĐ-ĐHCN", LocalDate.of(2024, 8, 12), "Trường ĐHCN TP.HCM",
                null, null, null, null, null, null, null, null, null);
    }

    private static AchievementRecord personal(String id, String userId, Status status) {
        return AchievementRecord.builder().id(id).subjectType(SubjectType.PERSON).userId(userId)
                .kind(Kind.TITLE).academicYear("2023-2024").code(AchievementCode.LAO_DONG_TIEN_TIEN)
                .content("Lao động tiên tiến").source(Source.SELF_DECLARED).status(status).build();
    }

    // ---- Nhập liệu cá nhân ----

    @Test
    @DisplayName("Năm học phải là hai năm liên tiếp dạng 2024-2025")
    void academicYearMustBeConsecutiveYears() {
        assertEquals("2024-2025", AchievementHistoryServiceImpl.year(" 2024-2025 "));
        assertThrows(AppException.class, () -> AchievementHistoryServiceImpl.year("2024-2026"));
        assertThrows(AppException.class, () -> AchievementHistoryServiceImpl.year("2024"));
    }

    @Test
    @DisplayName("Tự khai: lưu ngay ở trạng thái PENDING, nguồn SELF_DECLARED, đủ cột Mẫu 06")
    void createSavesPendingWithMau06Columns() {
        Item saved = service.create(item(Kind.TITLE, "2023-2024", AchievementCode.CHIEN_SI_THI_DUA_CO_SO, null));
        assertEquals(Status.PENDING, saved.status());
        assertEquals(Source.SELF_DECLARED, saved.source());
        assertEquals("Chiến sĩ thi đua cơ sở", saved.content());
        assertEquals(LocalDate.of(2024, 8, 12), saved.decisionDate());
        assertEquals("Trường ĐHCN TP.HCM", saved.issuingAuthority());
        assertEquals("u1", saved.userId());
    }

    @Test
    @DisplayName("Không gửi mã: nội dung trùng nhãn chuẩn → tự nhận mã; chữ tự do → OTHER giữ nguyên nội dung")
    void guessesCodeFromContent() {
        assertEquals(AchievementCode.LAO_DONG_TIEN_TIEN,
                service.create(item(Kind.TITLE, "2023-2024", null, "lao động tiên tiến")).code());
        Item other = service.create(item(Kind.AWARD, "2023-2024", null, "Giấy khen Công đoàn trường"));
        assertEquals(AchievementCode.OTHER, other.code());
        assertEquals("Giấy khen Công đoàn trường", other.content());
    }

    @Test
    @DisplayName("Mã không khớp loại dòng hoặc đối tượng bị từ chối")
    void rejectsMismatchedCode() {
        assertThrows(AppException.class, () -> service.create(item(Kind.RATING, "2023-2024", AchievementCode.LAO_DONG_TIEN_TIEN, null)));
        assertThrows(AppException.class, () -> service.create(item(Kind.TITLE, "2023-2024", AchievementCode.TAP_THE_LAO_DONG_XUAT_SAC, null)));
    }

    @Test
    @DisplayName("Ngày quyết định ở tương lai bị từ chối")
    void rejectsFutureDecisionDate() {
        Item future = new Item(null, Kind.TITLE, "2023-2024", AchievementCode.LAO_DONG_TIEN_TIEN, null, null,
                LocalDate.now().plusDays(1), null, null, null, null, null, null, null, null, null, null);
        assertThrows(AppException.class, () -> service.create(future));
    }

    @Test
    @DisplayName("Import Excel: bỏ qua dòng đã có, báo lỗi kèm số dòng")
    void importSkipsRowsAlreadyThereAndNamesTheBadLine() {
        when(records.findByUserIdOrderByAcademicYearDescCreatedAtAsc("u1")).thenReturn(List.of(personal("r0", "u1", Status.VERIFIED)));
        service.importRows(List.of(
                new Item(null, Kind.TITLE, "2023-2024", "Lao động tiên tiến", null),
                new Item(null, Kind.AWARD, "2023-2024", "Giấy khen của Hiệu trưởng", "123/QĐ")));
        verify(records).saveAll(argThat(list -> ((List<?>) list).size() == 1));

        AppException bad = assertThrows(AppException.class, () -> service.importRows(List.of(
                new Item(null, Kind.RATING, "2023", "Tốt", null))));
        assertTrue(bad.getMessage().startsWith("Dòng 2"), bad.getMessage());
    }

    @Test
    @DisplayName("Sửa dòng đã xác thực → quay về PENDING, xóa thông tin duyệt")
    void editingVerifiedRowResetsToPending() {
        AchievementRecord r = personal("r1", "u1", Status.VERIFIED);
        r.setReviewedBy("tk1");
        when(records.findById("r1")).thenReturn(Optional.of(r));
        Item updated = service.update("r1", item(Kind.TITLE, "2023-2024", AchievementCode.CHIEN_SI_THI_DUA_CO_SO, null));
        assertEquals(Status.PENDING, updated.status());
        assertNull(updated.reviewedBy());
    }

    @Test
    @DisplayName("Không xóa được dòng đã xác thực, dòng của người khác, dòng do hệ thống ghi")
    void deleteGuards() {
        when(records.findById("verified")).thenReturn(Optional.of(personal("verified", "u1", Status.VERIFIED)));
        when(records.findById("other")).thenReturn(Optional.of(personal("other", "someone", Status.PENDING)));
        AchievementRecord system = personal("sys", "u1", Status.VERIFIED);
        system.setSource(Source.SYSTEM);
        when(records.findById("sys")).thenReturn(Optional.of(system));

        assertThrows(AppException.class, () -> service.delete("verified"));
        assertThrows(AppException.class, () -> service.delete("other"));
        assertThrows(AppException.class, () -> service.delete("sys"));
        verify(records, never()).delete(any());
    }

    // ---- Đơn vị duyệt ----

    @Test
    @DisplayName("Trưởng khoa xác thực lịch sử của cán bộ trong khoa mình")
    void leaderVerifiesOwnUnitStaff() {
        signIn(leader, "ROLE_QUAN_TRI_VIEN_KHOA");
        when(records.findById("r1")).thenReturn(Optional.of(personal("r1", "u1", Status.PENDING)));
        when(users.findById("u1")).thenReturn(Optional.of(staff));

        Item verified = service.verify("r1");
        assertEquals(Status.VERIFIED, verified.status());
        assertEquals("tk1", verified.reviewedBy());
    }

    @Test
    @DisplayName("Trưởng khoa khác đơn vị không được xác thực")
    void leaderOfOtherUnitCannotVerify() {
        signIn(otherLeader, "ROLE_QUAN_TRI_VIEN_KHOA");
        when(records.findById("r1")).thenReturn(Optional.of(personal("r1", "u1", Status.PENDING)));
        when(users.findById("u1")).thenReturn(Optional.of(staff));
        assertThrows(AppException.class, () -> service.verify("r1"));
    }

    @Test
    @DisplayName("Không tự xác thực lịch sử của chính mình")
    void cannotVerifyOwnRecord() {
        signIn(leader, "ROLE_QUAN_TRI_VIEN_KHOA");
        when(records.findById("r2")).thenReturn(Optional.of(personal("r2", "u2", Status.PENDING)));
        assertThrows(AppException.class, () -> service.verify("r2"));
    }

    @Test
    @DisplayName("Từ chối bắt buộc có lý do")
    void rejectRequiresNote() {
        signIn(leader, "ROLE_QUAN_TRI_VIEN_KHOA");
        assertThrows(AppException.class, () -> service.reject("r1", " "));
    }

    @Test
    @DisplayName("Danh sách chờ duyệt chỉ gồm cán bộ trong đơn vị của lãnh đạo, kèm tên")
    void reviewListScopedToLeaderUnit() {
        signIn(leader, "ROLE_QUAN_TRI_VIEN_KHOA");
        when(users.findByDepartment_Id("cntt")).thenReturn(List.of(staff, leader));
        when(records.findBySubjectTypeAndUserIdInAndStatusOrderByAcademicYearDesc(eq(SubjectType.PERSON), anyCollection(), eq(Status.PENDING)))
                .thenReturn(List.of(personal("r1", "u1", Status.PENDING)));

        List<Item> list = service.personalForReview("kt", null); // tham số đơn vị khác bị bỏ qua với lãnh đạo đơn vị
        assertEquals(1, list.size());
        assertEquals("GV Một", list.get(0).ownerName());
        verify(users).findByDepartment_Id("cntt");
    }

    // ---- Lịch sử tập thể ----

    @Test
    @DisplayName("Thư ký khoa nhập lịch sử tập thể của khoa mình; khoa khác bị từ chối")
    void unitEditorScopedToOwnUnit() {
        User secretary = User.builder().id("u4").personalId("tky").department(cntt).build();
        signIn(secretary, "ROLE_THU_KY");
        Item saved = service.createUnit("cntt", item(Kind.TITLE, "2023-2024", AchievementCode.TAP_THE_LAO_DONG_XUAT_SAC, null));
        assertEquals(SubjectType.UNIT, saved.subjectType());
        assertEquals("cntt", saved.departmentId());
        assertEquals(Status.PENDING, saved.status());

        assertThrows(AppException.class, () -> service.createUnit("kt", item(Kind.TITLE, "2023-2024", AchievementCode.TAP_THE_LAO_DONG_TIEN_TIEN, null)));
    }

    @Test
    @DisplayName("Danh hiệu cá nhân không nhập được cho tập thể")
    void unitCannotUsePersonalTitle() {
        signIn(leader, "ROLE_QUAN_TRI_VIEN_KHOA");
        assertThrows(AppException.class, () -> service.createUnit("cntt", item(Kind.TITLE, "2023-2024", AchievementCode.CHIEN_SI_THI_DUA_CO_SO, null)));
    }

    @Test
    @DisplayName("Lịch sử tập thể do TC-HC xác thực: lãnh đạo đơn vị không tự xác thực được")
    void unitRecordVerifiedByTchcOnly() {
        AchievementRecord unit = AchievementRecord.builder().id("t1").subjectType(SubjectType.UNIT).departmentId("cntt")
                .kind(Kind.TITLE).academicYear("2023-2024").code(AchievementCode.TAP_THE_LAO_DONG_TIEN_TIEN)
                .content("Tập thể Lao động tiên tiến").source(Source.SELF_DECLARED).status(Status.PENDING).build();
        when(records.findById("t1")).thenReturn(Optional.of(unit));

        signIn(leader, "ROLE_QUAN_TRI_VIEN_KHOA");
        assertThrows(AppException.class, () -> service.verify("t1"));

        User tchc = User.builder().id("u9").personalId("tchc").build();
        signIn(tchc, "ROLE_ADMIN_TCHC");
        assertEquals(Status.VERIFIED, service.verify("t1").status());
    }

    @Test
    @DisplayName("Một năm một danh hiệu: đã có CSTĐCS thì không thêm LĐTT; thêm CSTĐCS thì bỏ LĐTT chưa xác thực cùng năm")
    void cstdcsAlreadyIncludesLdtt() {
        AchievementRecord cstdcs = personal("c1", "u1", Status.VERIFIED);
        cstdcs.setCode(AchievementCode.CHIEN_SI_THI_DUA_CO_SO);
        when(records.findByUserIdOrderByAcademicYearDescCreatedAtAsc("u1")).thenReturn(List.of(cstdcs));
        assertThrows(AppException.class, () -> service.create(item(Kind.TITLE, "2023-2024", AchievementCode.LAO_DONG_TIEN_TIEN, null)));

        AchievementRecord ldtt = personal("l1", "u1", Status.PENDING);
        when(records.findByUserIdOrderByAcademicYearDescCreatedAtAsc("u1")).thenReturn(List.of(ldtt));
        service.create(item(Kind.TITLE, "2023-2024", AchievementCode.CHIEN_SI_THI_DUA_CO_SO, null));
        verify(records).delete(ldtt);
    }
}
