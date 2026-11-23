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
 *   <li>đợt đánh giá 2025-2026: chỉ tạo khi chưa có đợt năm học này và chưa có đợt nào đang mở; mốc tính từ ngày chạy;</li>
 *   <li>điểm tháng (+ 1 kỷ luật khiển trách): chỉ cho tài khoản test (email test), trong đợt vừa tạo.</li>
 * </ul>
 * Đợt sáng kiến KHÔNG tạo ở đây: cần mẫu đơn Word trên kho file — Phòng QLKH tạo bằng wizard (bộ tiêu chí mặc định đã có sẵn).
 */
public class R__Seed_test_data extends BaseJavaMigration {

    private static final ZoneId VN = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final String ACADEMIC_YEAR = "2025-2026";
    private static final String MAIL = "@test.iuh.edu.vn";

    /** Đổi số này khi sửa dữ liệu mẫu để Flyway chạy lại (vẫn không tạo trùng). */
    @Override
    public Integer getChecksum() {
        return 20261123;
    }

    private record Person(String personalId, String fullName, String deptCode, List<String> roles,
                          boolean manager, boolean partyMember, String partyCellCode, LocalDate hireDate,
                          Map<Integer, String> monthOverrides) {}

    private static Person p(String id, String name, String dept, List<String> roles, boolean manager, boolean party, String cell) {
        return new Person(id, name, dept, roles, manager, party, cell, LocalDate.of(2018, 9, 1), Map.of());
    }

    private static final List<Person> PEOPLE = List.of(
            // ── cấp trường (không kê khai) ──
            p("tchc.test", "Nguyễn Thị Thu Hà", "TCHC", List.of("ADMIN_TCHC", "USER"), false, false, null),
            p("cthd.test", "PGS.TS. Lê Minh Quang", "BGH", List.of("CHU_TICH_HD_TRUONG", "USER"), true, true, null),
            p("tvhd1.test", "TS. Phạm Thanh Tùng", "BGH", List.of("TV_HOI_DONG_TRUONG", "USER"), true, true, null),
            p("tvhd2.test", "TS. Đặng Thị Mai", "PDT", List.of("TV_HOI_DONG_TRUONG", "USER"), true, false, null),
            p("qlkh.test", "ThS. Võ Văn Khoa", "PDT", List.of("QUAN_TRI_VIEN_QLKH_HTQT", "USER"), false, false, null),
            // ── Khoa Công nghệ thông tin ──
            p("tk.cntt.test", "PGS.TS. Trần Văn Hùng", "CNTT", List.of("TRUONG_KHOA", "GIANG_VIEN", "USER"), true, true, "CB_CNTT"),
            p("bt.cntt.test", "TS. Nguyễn Thị Lan", "CNTT", List.of("BI_THU_CHI_BO", "GIANG_VIEN", "USER"), false, true, "CB_CNTT"),
            p("tky.cntt.test", "ThS. Lê Thị Hồng", "CNTT", List.of("THU_KY", "QUAN_TRI_VIEN_KHOA", "USER"), false, false, null),
            p("tbm.cntt.test", "TS. Hoàng Đức Minh", "CNTT", List.of("GIANG_VIEN", "TV_HOI_DONG", "USER"), true, true, "CB_CNTT"),
            p("gv1.cntt.test", "ThS. Bùi Quốc Anh", "CNTT", List.of("GIANG_VIEN", "TV_HOI_DONG", "USER"), false, false, null),
            p("gv2.cntt.test", "ThS. Đỗ Thị Thanh Tâm", "CNTT", List.of("GIANG_VIEN", "USER"), false, true, "CB_CNTT"),
            new Person("gv3.cntt.test", "ThS. Ngô Minh Khang", "CNTT", List.of("GIANG_VIEN", "USER"), false, false, null,
                    LocalDate.of(2018, 9, 1), Map.of(3, "B")),                       // 1 tháng B: vẫn LĐTT, không CSTĐCS
            new Person("gv4.cntt.test", "ThS. Trịnh Thu Trang", "CNTT", List.of("GIANG_VIEN", "USER"), false, false, null,
                    LocalDate.of(2018, 9, 1), Map.of(11, "C")),                      // 1 tháng C: không LĐTT
            new Person("gv5.cntt.test", "ThS. Vũ Hoàng Long", "CNTT", List.of("GIANG_VIEN", "USER"), false, false, null,
                    LocalDate.of(2026, 2, 1), Map.of()),                            // tuyển dụng 02/2026: dưới 11 tháng
            p("gv6.cntt.test", "ThS. Phan Ngọc Ánh", "CNTT", List.of("GIANG_VIEN", "USER"), false, false, null),
            // ── Khoa Quản trị kinh doanh ──
            p("tk.qtkd.test", "TS. Phan Thị Ngọc", "QTKD", List.of("TRUONG_KHOA", "GIANG_VIEN", "USER"), true, true, "CB_QTKD"),
            p("bt.qtkd.test", "TS. Huỳnh Văn Tài", "QTKD", List.of("BI_THU_CHI_BO", "GIANG_VIEN", "USER"), false, true, "CB_QTKD"),
            p("tky.qtkd.test", "CN. Lâm Thị Yến", "QTKD", List.of("THU_KY", "QUAN_TRI_VIEN_KHOA", "USER"), false, false, null),
            p("gv1.qtkd.test", "ThS. Mai Thành Đạt", "QTKD", List.of("GIANG_VIEN", "TV_HOI_DONG", "USER"), false, false, null),
            p("gv2.qtkd.test", "ThS. Cao Thị Bích", "QTKD", List.of("GIANG_VIEN", "USER"), false, true, "CB_QTKD"),
            p("gv3.qtkd.test", "ThS. Tạ Quang Vinh", "QTKD", List.of("GIANG_VIEN", "USER"), false, false, null),   // khiển trách T3/2026
            p("gv4.qtkd.test", "ThS. Lý Thị Kim Oanh", "QTKD", List.of("GIANG_VIEN", "USER"), false, false, null)
    );

    private static final Map<String, String> DEPT_NAMES = Map.of(
            "TCHC", "Phòng Tổ chức - Hành chính", "BGH", "Ban Giám hiệu", "PDT", "Phòng Đào tạo",
            "CNTT", "Khoa Công nghệ thông tin", "QTKD", "Khoa Quản trị kinh doanh");
    private static final Map<String, String> CELL_NAMES = Map.of(
            "CB_CNTT", "Chi bộ Khoa Công nghệ thông tin", "CB_QTKD", "Chi bộ Khoa Quản trị kinh doanh");
    private static final Map<String, String> ROLE_DESC = Map.of(
            "USER", "Default user", "GIANG_VIEN", "Giảng viên", "TRUONG_KHOA", "Trưởng khoa", "THU_KY", "Thư ký",
            "QUAN_TRI_VIEN_KHOA", "Quản trị viên khoa", "TV_HOI_DONG", "Thành viên hội đồng khoa",
            "BI_THU_CHI_BO", "Bí thư Chi bộ", "ADMIN_TCHC", "Quản trị viên Ban TCHC",
            "CHU_TICH_HD_TRUONG", "Chủ tịch hội đồng trường", "TV_HOI_DONG_TRUONG", "Thành viên hội đồng trường");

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

        // tài khoản: chỉ tạo mới
        List<Person> created = new ArrayList<>();
        Map<String, String> ids = new java.util.HashMap<>();
        for (Person p : PEOPLE) {
            String existing = one(c, "SELECT user_id FROM users WHERE personal_id = ?", p.personalId());
            if (existing != null) { ids.put(p.personalId(), existing); continue; }
            String id = UUID.randomUUID().toString();
            update(c, "INSERT INTO users(user_id, personal_id, full_name, email, password, department_id, is_manager, is_party_member, "
                            + "is_hazardous_job, hire_date, disabled, token_version, is_evaluation_subject, created_at, updated_at) "
                            + "VALUES (?, ?, ?, ?, ?, (SELECT department_id FROM departments WHERE department_code = ?), ?, ?, false, ?, false, 0, true, ?, ?)",
                    id, p.personalId(), p.fullName(), p.personalId().replace(".test", "") + MAIL, hash, p.deptCode(),
                    p.manager(), p.partyMember(), Date.valueOf(p.hireDate()), now, now);
            for (String role : p.roles())
                update(c, "INSERT INTO user_roles(user_id, role_name) VALUES (?, ?) ON CONFLICT DO NOTHING", id, role);
            ids.put(p.personalId(), id);
            created.add(p);
        }

        // chi bộ: theo mã; bí thư chỉ gán khi đang trống; Đảng viên mới tạo gắn vào chi bộ
        for (var cell : CELL_NAMES.entrySet()) {
            String secretary = PEOPLE.stream().filter(p -> cell.getKey().equals(p.partyCellCode()) && p.roles().contains("BI_THU_CHI_BO"))
                    .map(p -> ids.get(p.personalId())).findFirst().orElse(null);
            update(c, "INSERT INTO ees_party_cells(id, code, name, secretary_id, created_at, updated_at) VALUES (?, ?, ?, ?, ?, ?) ON CONFLICT (code) DO NOTHING",
                    UUID.randomUUID().toString(), cell.getKey(), cell.getValue(), secretary, now, now);
            update(c, "UPDATE ees_party_cells SET secretary_id = ? WHERE code = ? AND secretary_id IS NULL", secretary, cell.getKey());
        }
        for (Person p : created)
            if (p.partyCellCode() != null)
                update(c, "UPDATE users SET party_cell_id = (SELECT id FROM ees_party_cells WHERE code = ?) WHERE user_id = ?",
                        p.partyCellCode(), ids.get(p.personalId()));

        // trưởng đơn vị: chỉ gán khi khoa chưa có
        for (Person p : created)
            if (p.roles().contains("TRUONG_KHOA"))
                update(c, "UPDATE departments SET head_user_id = ? WHERE department_code = ? AND head_user_id IS NULL",
                        ids.get(p.personalId()), p.deptCode());

        // đợt đánh giá: chỉ khi chưa có đợt năm học này và chưa có đợt đang mở
        if (one(c, "SELECT id FROM ees_evaluation_periods WHERE academic_year = ? OR status = 'OPEN' LIMIT 1", ACADEMIC_YEAR) != null) return;
        LocalDate today = LocalDate.now(VN);
        String periodId = UUID.randomUUID().toString();
        update(c, "INSERT INTO ees_evaluation_periods(id, academic_year, name, status, rating_deadline, start_date, personal_deadline, "
                        + "review_deadline, unit_deadline, end_date, created_at, created_by, updated_at) "
                        + "VALUES (?, ?, ?, 'OPEN', ?, ?, ?, ?, ?, ?, ?, 'seed', ?)",
                periodId, ACADEMIC_YEAR, "Đánh giá, xếp loại viên chức và xét thi đua năm học 2025-2026 (đợt kiểm thử)",
                ts(today.minusDays(1), 17), ts(today, 0), ts(today.plusDays(14), 17), ts(today.plusDays(21), 17),
                ts(today.plusDays(35), 16), ts(today.plusDays(60), 17), now, now);
        // bộ quy tắc CV 882 mặc định — giống đợt tạo trên giao diện (EvaluationPeriodServiceImpl.createPeriod)
        update(c, "INSERT INTO ees_rule_sets(id, period_id, rule_version, parameters_json, description, is_active, created_at, created_by) "
                        + "VALUES (?, ?, 'CV882-V1', CAST(? AS jsonb), 'Quy tắc xét thi đua chuẩn CV 882 khởi tạo tự động', true, ?, 'seed')",
                UUID.randomUUID().toString(), periodId,
                new com.fasterxml.jackson.databind.ObjectMapper().writeValueAsString(fit.iuh.evaluation.engine.dto.RuleSetConfigSnapshot.defaultCv882()), now);

        // tài khoản test (tạo ở lần này hoặc lần trước — nhận biết qua email test, không đụng tài khoản thật trùng mã)
        List<Person> seedAccounts = new ArrayList<>();
        for (Person p : PEOPLE)
            if (one(c, "SELECT user_id FROM users WHERE user_id = ? AND email LIKE ?", ids.get(p.personalId()), "%" + MAIL) != null)
                seedAccounts.add(p);

        // điểm 12 tháng (T8/2025 → T7/2026) cho tài khoản test; tháng trước ngày tuyển dụng để trống
        for (Person p : seedAccounts) {
            for (int i = 0; i < 12; i++) {
                int month = ((7 + i) % 12) + 1;
                int year = month >= 8 ? 2025 : 2026;
                if (LocalDate.of(year, month, 1).isBefore(p.hireDate().withDayOfMonth(1))) continue;
                update(c, "INSERT INTO ees_monthly_ratings(id, user_id, period_id, month, year, rating, created_at, created_by, updated_at) "
                                + "VALUES (?, ?, ?, ?, ?, ?, ?, 'seed', ?) ON CONFLICT DO NOTHING",
                        UUID.randomUUID().toString(), ids.get(p.personalId()), periodId, month, year,
                        p.monthOverrides().getOrDefault(month, "A"), now, now);
            }
        }
        // 1 kỷ luật khiển trách (nạp cùng điểm tháng) để kiểm tra luật kỷ luật cá nhân / đơn vị
        if (seedAccounts.stream().anyMatch(p -> p.personalId().equals("gv3.qtkd.test")))
            update(c, "INSERT INTO ees_discipline_records(id, user_id, department_id, decision_number, discipline_level, effective_from, reason, "
                            + "created_at, created_by, source, period_id) VALUES (?, ?, (SELECT department_id FROM departments WHERE department_code = 'QTKD'), "
                            + "'15/QĐ-ĐHCN', 'REPRIMAND', ?, 'Nạp cùng điểm tháng (dữ liệu kiểm thử)', ?, 'seed', 'MONTHLY_IMPORT', ?)",
                    UUID.randomUUID().toString(), ids.get("gv3.qtkd.test"), Date.valueOf(LocalDate.of(2026, 3, 1)), now, periodId);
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
