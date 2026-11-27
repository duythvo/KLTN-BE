package db.seed;

import org.flywaydb.core.api.migration.BaseJavaMigration;
import org.flywaydb.core.api.migration.Context;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Dữ liệu test cho production (đánh giá viên chức + sáng kiến) — chỉ chạy khi SEED_TEST_DATA=true (thêm location db/seed).
 * Repeatable, idempotent, KHÔNG sửa dữ liệu có sẵn:
 * <ul>
 *   <li>tài khoản: chỉ tạo khi mã nhân sự chưa tồn tại; mật khẩu chung từ SEED_TEST_PASSWORD (không nằm trong code);
 *       email đuôi {@code @test.iuh.edu.vn} để nhận biết / khoá sau khi test;</li>
 *   <li>khoa, vai trò: dùng bản có sẵn, thiếu thì tạo; chi bộ: dùng theo mã, chỉ gán bí thư khi đang trống;</li>
 *   <li>không tạo đợt / điểm tháng (từ 2026-11-25): người test tạo đợt và TC-HC nạp file điểm tháng trên giao diện.</li>
 * </ul>
 * Đợt sáng kiến KHÔNG tạo ở đây: cần mẫu đơn Word trên kho file — Phòng QLKH tạo bằng wizard (bộ tiêu chí mặc định đã có sẵn).
 */
public class R__Seed_test_data extends BaseJavaMigration {

    private static final ZoneId VN = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final String MAIL = "@test.iuh.edu.vn";

    /** Đổi số này khi sửa dữ liệu mẫu để Flyway chạy lại (vẫn không tạo trùng). */
    @Override
    public Integer getChecksum() {
        return 20261126;
    }

    private record Person(String personalId, String fullName, String deptCode, List<String> roles,
                          boolean manager, boolean partyMember, String partyCellCode, LocalDate hireDate,
                          Map<Integer, String> monthOverrides) {}

    private static Person p(String id, String name, String dept, List<String> roles, boolean manager, boolean party, String cell) {
        return p(id, name, dept, roles, manager, party, cell, LocalDate.of(2018, 9, 1));
    }

    private static Person p(String id, String name, String dept, List<String> roles, boolean manager, boolean party, String cell, LocalDate hire) {
        return new Person(id, name, dept, roles, manager, party, cell, hire, Map.of());
    }

    /**
     * Vai trò thống nhất hai phân hệ (2026-11-27): mỗi khoa 1 Quản trị viên khoa (trưởng đơn vị); Bí thư chỉ có vai trò Bí thư; chuyên viên = CHUYEN_VIEN.
     * Ghi chú cột cuối: trường hợp dùng để test.
     */
    private static final List<Person> PEOPLE = List.of(
            // ── phòng ban, Ban giám hiệu, hội đồng (đều kê khai được, nộp sáng kiến được) ──
            p("tchc.test", "Nguyễn Thị Thu Hà", "TCHC", List.of("ADMIN_TCHC"), false, false, null),
            p("qlkh.test", "ThS. Võ Văn Khoa", "PDT", List.of("QUAN_TRI_VIEN_QLKH_HTQT", "CHUYEN_VIEN"), false, false, null),
            p("cthd.test", "PGS.TS. Lê Minh Quang", "BGH", List.of("CHU_TICH_HD_TRUONG"), true, false, null),
            p("tvhd1.test", "TS. Phạm Thanh Tùng", "BGH", List.of("TV_HOI_DONG_TRUONG"), true, false, null),
            p("tvhd2.test", "TS. Đặng Thị Mai", "PDT", List.of("TV_HOI_DONG_TRUONG"), true, false, null),
            // ── Khoa Công nghệ thông tin (Chi bộ CB_CNTT) ──
            p("tk.cntt.test", "PGS.TS. Trần Văn Hùng", "CNTT", List.of("QUAN_TRI_VIEN_KHOA", "GIANG_VIEN"), true, true, "CB_CNTT"),   // quản lý + Đảng viên → Mẫu 03
            p("bt.cntt.test", "TS. Nguyễn Thị Lan", "CNTT", List.of("BI_THU_CHI_BO"), false, true, "CB_CNTT"),   // nhận xét Mẫu 03, không kê khai
            p("gv1.cntt.test", "ThS. Bùi Quốc Anh", "CNTT", List.of("TV_HOI_DONG", "GIANG_VIEN"), false, false, null),          // có sáng kiến công nhận → CSTĐCS
            p("gv2.cntt.test", "ThS. Đỗ Thị Thanh Tâm", "CNTT", List.of("GIANG_VIEN"), true, true, "CB_CNTT"),               // quản lý + Đảng viên; đồng tác giả sáng kiến
            p("gv3.cntt.test", "ThS. Ngô Minh Khang", "CNTT", List.of("GIANG_VIEN"), false, false, null),                     // tự xếp loại xuất sắc → CSTĐCS
            p("gv4.cntt.test", "ThS. Trịnh Thu Trang", "CNTT", List.of("GIANG_VIEN"), false, false, null),                    // file điểm: 1 tháng C → không LĐTT
            p("gv5.cntt.test", "ThS. Vũ Hoàng Long", "CNTT", List.of("GIANG_VIEN"), false, false, null, LocalDate.of(2026, 2, 1)), // mới tuyển dụng
            p("gv6.cntt.test", "ThS. Phan Ngọc Ánh", "CNTT", List.of("GIANG_VIEN"), false, false, null),                      // file điểm: 1 tháng B → LĐTT, không CSTĐCS
            p("cv.cntt.test", "CN. Lê Thị Hồng", "CNTT", List.of("CHUYEN_VIEN"), false, false, null),                                          // chuyên viên → Mẫu 02
            // ── Khoa Quản trị kinh doanh (Chi bộ CB_QTKD) ──
            p("tk.qtkd.test", "TS. Phan Thị Ngọc", "QTKD", List.of("QUAN_TRI_VIEN_KHOA", "GIANG_VIEN"), true, true, "CB_QTKD"),
            p("bt.qtkd.test", "TS. Huỳnh Văn Tài", "QTKD", List.of("BI_THU_CHI_BO"), false, true, "CB_QTKD"),
            p("gv1.qtkd.test", "ThS. Mai Thành Đạt", "QTKD", List.of("TV_HOI_DONG", "GIANG_VIEN"), false, false, null),
            p("gv2.qtkd.test", "ThS. Cao Thị Bích", "QTKD", List.of("GIANG_VIEN"), false, true, "CB_QTKD")
    );

    /** Quản trị kỹ thuật riêng (không kê khai đánh giá). */
    private static final Person SYSADMIN = p("sysadmin.test", "Quản trị kỹ thuật", "TCHC", List.of("ADMIN"), false, false, null);

    /** Tài khoản test của mô hình cũ: khoá lại (không xoá vì có thể còn dữ liệu). */
    private static final List<String> RETIRED = List.of("tky.cntt.test", "tbm.cntt.test", "tky.qtkd.test", "gv3.qtkd.test", "gv4.qtkd.test",
            "tk.qr.test", "gv1.qr.test");

    private static final Map<String, String> DEPT_NAMES = Map.of(
            "TCHC", "Phòng Tổ chức - Hành chính", "BGH", "Ban Giám hiệu", "PDT", "Phòng Đào tạo",
            "CNTT", "Khoa Công nghệ thông tin", "QTKD", "Khoa Quản trị kinh doanh");
    private static final Map<String, String> CELL_NAMES = Map.of(
            "CB_CNTT", "Chi bộ Khoa Công nghệ thông tin", "CB_QTKD", "Chi bộ Khoa Quản trị kinh doanh");
    private static final Map<String, String> ROLE_DESC = Map.ofEntries(
            Map.entry("GIANG_VIEN", "Giảng viên"), Map.entry("CHUYEN_VIEN", "Chuyên viên"), Map.entry("THU_KY", "Thư ký"),
            Map.entry("QUAN_TRI_VIEN_KHOA", "Quản trị viên khoa"), Map.entry("TV_HOI_DONG", "Thành viên hội đồng khoa"),
            Map.entry("BI_THU_CHI_BO", "Bí thư Chi bộ"), Map.entry("ADMIN_TCHC", "Quản trị viên Ban TCHC"),
            Map.entry("CHU_TICH_HD_TRUONG", "Chủ tịch hội đồng trường"), Map.entry("TV_HOI_DONG_TRUONG", "Thành viên hội đồng trường"),
            Map.entry("QUAN_TRI_VIEN_QLKH_HTQT", "Quản trị viên phòng QLKH & HTQT"), Map.entry("ADMIN", "Quản trị viên hệ thống"));

    /** Lịch sử danh hiệu các năm trước (hiện trên Mẫu 6, xét khen cao): [mã nhân sự, năm học, mã danh hiệu / xếp loại]. */
    private static final List<String[]> HISTORY = List.of(
            new String[]{"gv1.cntt.test", "2023-2024", "HOAN_THANH_TOT_NHIEM_VU"}, new String[]{"gv1.cntt.test", "2023-2024", "LAO_DONG_TIEN_TIEN"},
            new String[]{"gv1.cntt.test", "2024-2025", "HOAN_THANH_XUAT_SAC_NHIEM_VU"}, new String[]{"gv1.cntt.test", "2024-2025", "LAO_DONG_TIEN_TIEN"},
            new String[]{"gv3.cntt.test", "2023-2024", "HOAN_THANH_TOT_NHIEM_VU"}, new String[]{"gv3.cntt.test", "2023-2024", "LAO_DONG_TIEN_TIEN"},
            new String[]{"gv3.cntt.test", "2024-2025", "HOAN_THANH_XUAT_SAC_NHIEM_VU"}, new String[]{"gv3.cntt.test", "2024-2025", "CHIEN_SI_THI_DUA_CO_SO"},
            new String[]{"gv4.cntt.test", "2024-2025", "HOAN_THANH_TOT_NHIEM_VU"}, new String[]{"gv4.cntt.test", "2024-2025", "LAO_DONG_TIEN_TIEN"},
            new String[]{"tk.cntt.test", "2024-2025", "HOAN_THANH_XUAT_SAC_NHIEM_VU"}, new String[]{"tk.cntt.test", "2024-2025", "CHIEN_SI_THI_DUA_CO_SO"});
    /** Lịch sử tập thể: [mã khoa, năm học, mã danh hiệu]. */
    private static final List<String[]> UNIT_HISTORY = List.of(
            new String[]{"CNTT", "2023-2024", "TAP_THE_LAO_DONG_TIEN_TIEN"}, new String[]{"CNTT", "2024-2025", "TAP_THE_LAO_DONG_XUAT_SAC"},
            new String[]{"QTKD", "2024-2025", "TAP_THE_LAO_DONG_TIEN_TIEN"});
    /** Sáng kiến đã được Hội đồng trường công nhận (điều kiện CSTĐCS): gv1 tác giả, gv2 đồng tác giả, mỗi năm học test. */
    private static final List<String> INNOVATION_YEARS = List.of("2025-2026", "2026-2027");

    @Override
    public void migrate(Context context) throws Exception {
        String password = System.getenv("SEED_TEST_PASSWORD");
        if (password == null || password.isBlank())
            throw new IllegalStateException("SEED_TEST_DATA=true nhưng chưa đặt SEED_TEST_PASSWORD (mật khẩu chung cho tài khoản test).");
        Connection c = context.getConnection();
        String hash = new BCryptPasswordEncoder(10).encode(password);
        Timestamp now = Timestamp.valueOf(LocalDateTime.now(VN));

        for (var r : ROLE_DESC.entrySet())
            update(c, "INSERT INTO roles(name, description) VALUES (?, ?) ON CONFLICT (name) DO NOTHING", r.getKey(), r.getValue());
        for (var d : DEPT_NAMES.entrySet())
            update(c, "INSERT INTO departments(department_id, department_code, department_name) VALUES (?, ?, ?) ON CONFLICT (department_code) DO NOTHING",
                    UUID.randomUUID().toString(), d.getKey(), d.getValue());
        for (var cell : CELL_NAMES.entrySet())
            update(c, "INSERT INTO ees_party_cells(id, code, name, created_at, updated_at) VALUES (?, ?, ?, ?, ?) ON CONFLICT (code) DO NOTHING",
                    UUID.randomUUID().toString(), cell.getKey(), cell.getValue(), now, now);

        // tài khoản test: chưa có thì tạo; đã có (email test) thì đồng bộ vai trò / thuộc tính theo danh sách (không đổi mật khẩu)
        Map<String, String> ids = new java.util.HashMap<>();
        List<Person> all = new ArrayList<>(PEOPLE);
        all.add(SYSADMIN);
        for (Person p : all) {
            boolean subject = p != SYSADMIN;
            String id = one(c, "SELECT user_id FROM users WHERE personal_id = ?", p.personalId());
            if (id == null) {
                id = UUID.randomUUID().toString();
                update(c, "INSERT INTO users(user_id, personal_id, full_name, email, password, department_id, is_manager, is_party_member, "
                                + "is_hazardous_job, hire_date, disabled, token_version, is_evaluation_subject, created_at, updated_at) "
                                + "VALUES (?, ?, ?, ?, ?, (SELECT department_id FROM departments WHERE department_code = ?), ?, ?, false, ?, false, 0, ?, ?, ?)",
                        id, p.personalId(), p.fullName(), p.personalId().replace(".test", "") + MAIL, hash, p.deptCode(),
                        p.manager(), p.partyMember(), Date.valueOf(p.hireDate()), subject, now, now);
            } else if (one(c, "SELECT user_id FROM users WHERE user_id = ? AND email LIKE ?", id, "%" + MAIL) != null) {
                update(c, "UPDATE users SET department_id = (SELECT department_id FROM departments WHERE department_code = ?), is_manager = ?, "
                                + "is_party_member = ?, hire_date = ?, is_evaluation_subject = ?, disabled = false, updated_at = ? WHERE user_id = ?",
                        p.deptCode(), p.manager(), p.partyMember(), Date.valueOf(p.hireDate()), subject, now, id);
                update(c, "DELETE FROM user_roles WHERE user_id = ?", id);
            } else {
                ids.put(p.personalId(), id);   // người thật trùng mã: không đụng
                continue;
            }
            for (String role : p.roles()) {
                // mỗi khoa 1 Quản trị viên khoa: khoa đã có người khác giữ thì không gán thêm
                if ("QUAN_TRI_VIEN_KHOA".equals(role) && one(c, "SELECT r.user_id FROM user_roles r JOIN users u ON u.user_id = r.user_id "
                        + "WHERE r.role_name = 'QUAN_TRI_VIEN_KHOA' AND r.user_id <> ? AND u.department_id = "
                        + "(SELECT department_id FROM departments WHERE department_code = ?) LIMIT 1", id, p.deptCode()) != null) continue;
                update(c, "INSERT INTO user_roles(user_id, role_name) VALUES (?, ?) ON CONFLICT DO NOTHING", id, role);
            }
            update(c, "UPDATE users SET party_cell_id = (SELECT id FROM ees_party_cells WHERE code = ?) WHERE user_id = ?", p.partyCellCode(), id);
            ids.put(p.personalId(), id);
        }
        for (String retired : RETIRED)
            update(c, "UPDATE users SET disabled = true WHERE personal_id = ? AND email LIKE ?", retired, "%" + MAIL);

        // admin: một vai trò ADMIN (bao gồm mọi vai trò), không kê khai đánh giá
        String admin = one(c, "SELECT u.user_id FROM users u JOIN user_roles r ON r.user_id = u.user_id WHERE u.personal_id = 'admin' AND r.role_name = 'ADMIN'");
        if (admin != null) {
            update(c, "DELETE FROM user_roles WHERE user_id = ? AND role_name <> 'ADMIN'", admin);
            update(c, "UPDATE users SET is_evaluation_subject = false WHERE user_id = ?", admin);
        }

        // bí thư chi bộ, trưởng đơn vị theo danh sách: chỉ khi đang trống hoặc đang là tài khoản test, và người gán là tài khoản test
        String testUser = "SELECT user_id FROM users WHERE email LIKE '%" + MAIL + "'";
        for (var cell : CELL_NAMES.keySet())
            PEOPLE.stream().filter(p -> cell.equals(p.partyCellCode()) && p.roles().contains("BI_THU_CHI_BO")).findFirst()
                    .ifPresent(p -> uncheck(() -> update(c, "UPDATE ees_party_cells SET secretary_id = ? WHERE code = ? AND ? IN (" + testUser + ")"
                            + " AND (secretary_id IS NULL OR secretary_id IN (" + testUser + "))", ids.get(p.personalId()), cell, ids.get(p.personalId()))));
        for (Person p : PEOPLE)
            if (p.roles().contains("QUAN_TRI_VIEN_KHOA"))
                update(c, "UPDATE departments SET head_user_id = ? WHERE department_code = ? AND ? IN (" + testUser + ")"
                        + " AND ? IN (SELECT user_id FROM user_roles WHERE role_name = 'QUAN_TRI_VIEN_KHOA')"   // trưởng đơn vị = QTV khoa
                        + " AND (head_user_id IS NULL OR head_user_id IN (" + testUser + "))",
                        ids.get(p.personalId()), p.deptCode(), ids.get(p.personalId()), ids.get(p.personalId()));

        // lịch sử danh hiệu các năm trước (chỉ thêm khi chưa có)
        for (String[] h : HISTORY) {
            String userId = ids.get(h[0]);
            if (userId == null || one(c, "SELECT id FROM ees_achievement_history WHERE user_id = ? AND academic_year = ? AND code = ?", userId, h[1], h[2]) != null)
                continue;
            history(c, now, userId, null, "PERSON", h[1], h[2]);
        }
        for (String[] h : UNIT_HISTORY) {
            String deptId = one(c, "SELECT department_id FROM departments WHERE department_code = ?", h[0]);
            if (deptId == null || one(c, "SELECT id FROM ees_achievement_history WHERE department_id = ? AND subject_type = 'UNIT' AND academic_year = ? AND code = ?", deptId, h[1], h[2]) != null)
                continue;
            history(c, now, null, deptId, "UNIT", h[1], h[2]);
        }

        // sáng kiến đã công nhận (bản ghi tối thiểu: đủ để điều kiện CSTĐCS nhận ra; không có file Word)
        String author = ids.get("gv1.cntt.test"), coAuthor = ids.get("gv2.cntt.test");
        if (author != null)
            for (String year : INNOVATION_YEARS) {
                String name = "[Test] Ứng dụng AI hỗ trợ chấm bài thực hành " + year;
                if (one(c, "SELECT id FROM innovations WHERE innovation_name = ?", name) != null) continue;
                String roundId = UUID.randomUUID().toString(), innovationId = UUID.randomUUID().toString();
                int y = Integer.parseInt(year.substring(0, 4));
                update(c, "INSERT INTO innovation_rounds(id, name, acedamic_year, innovation_round_status, start_date, end_date, description, created_by, created_at, updated_at, innovation_decision_id) "
                                + "VALUES (?, ?, ?, 'COMPLETE', ?, ?, ?, 'seed', ?, ?, (SELECT innovation_decision_id FROM innovation_decision ORDER BY default_rule DESC NULLS LAST LIMIT 1))",
                        roundId, "[Test] Đợt sáng kiến " + year, year, ts(LocalDate.of(y, 9, 1), 0), ts(LocalDate.of(y + 1, 5, 31), 0),
                        "Dữ liệu test: đợt đã kết thúc, có một sáng kiến được công nhận.", now, now);
                update(c, "INSERT INTO innovations(id, innovation_name, basic_text, status, is_score, innovation_round_id, user_id, created_by, created_at, updated_at) "
                                + "VALUES (?, ?, ?, 'FINAL_APPROVED', false, ?, ?, 'seed', ?, ?)",
                        innovationId, name, "Sáng kiến mẫu đã được Hội đồng sáng kiến Nhà trường công nhận.", roundId, author, now, now);
                if (coAuthor != null)
                    update(c, "INSERT INTO co_innovation(id, innovation_id, user_id, co_innovator_full_name, co_innovator_department_name) "
                                    + "VALUES (?, ?, ?, (SELECT full_name FROM users WHERE user_id = ?), ?)",
                            UUID.randomUUID().toString(), innovationId, coAuthor, coAuthor, DEPT_NAMES.get("CNTT"));
            }
    }

    private static void history(Connection c, Timestamp now, String userId, String deptId, String subject, String year, String code) throws SQLException {
        String kind = code.startsWith("HOAN_THANH") || code.startsWith("KHONG_HOAN") ? "RATING" : "TITLE";
        update(c, "INSERT INTO ees_achievement_history(id, academic_year, code, content, kind, subject_type, user_id, department_id, source, status, "
                        + "issuing_authority, decision_number, decision_date, created_by, created_at, updated_at, reviewed_by, reviewed_at) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, 'TCHC_IMPORT', 'VERIFIED', 'Hiệu trưởng Trường ĐH Công nghiệp TP.HCM', ?, ?, 'seed', ?, ?, 'seed', ?)",
                UUID.randomUUID().toString(), year, code, LABELS.getOrDefault(code, code), kind, subject, userId, deptId,
                "QĐ-TEST/" + year, Date.valueOf(LocalDate.of(Integer.parseInt(year.substring(5)), 8, 15)), now, now, now);
    }

    private static final Map<String, String> LABELS = Map.of(
            "HOAN_THANH_XUAT_SAC_NHIEM_VU", "Hoàn thành xuất sắc nhiệm vụ", "HOAN_THANH_TOT_NHIEM_VU", "Hoàn thành tốt nhiệm vụ",
            "LAO_DONG_TIEN_TIEN", "Lao động tiên tiến", "CHIEN_SI_THI_DUA_CO_SO", "Chiến sĩ thi đua cơ sở",
            "TAP_THE_LAO_DONG_TIEN_TIEN", "Tập thể Lao động tiên tiến", "TAP_THE_LAO_DONG_XUAT_SAC", "Tập thể Lao động xuất sắc");

    private interface SqlAction { void run() throws SQLException; }

    private static void uncheck(SqlAction a) {
        try { a.run(); } catch (SQLException e) { throw new IllegalStateException(e); }
    }

    private static Timestamp ts(LocalDate d, int hour) {
        return Timestamp.valueOf(d.atTime(hour == 0 ? LocalTime.MIDNIGHT : LocalTime.of(hour, 0)));
    }

    private static String one(Connection c, String sql, Object... args) throws SQLException {
        try (PreparedStatement st = c.prepareStatement(sql)) {
            bind(st, args);
            try (ResultSet rs = st.executeQuery()) {
                return rs.next() ? rs.getString(1) : null;
            }
        }
    }

    private static void update(Connection c, String sql, Object... args) throws SQLException {
        try (PreparedStatement st = c.prepareStatement(sql)) {
            bind(st, args);
            st.executeUpdate();
        }
    }

    private static void bind(PreparedStatement st, Object... args) throws SQLException {
        for (int i = 0; i < args.length; i++) st.setObject(i + 1, args[i]);
    }
}
