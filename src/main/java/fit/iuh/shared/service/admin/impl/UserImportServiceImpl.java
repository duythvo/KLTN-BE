package fit.iuh.shared.service.admin.impl;

import fit.iuh.shared.constant.PredefinedRole;
import fit.iuh.shared.dto.request.user.UserCreationRequest;
import fit.iuh.shared.entity.Department;
import fit.iuh.shared.entity.Role;
import fit.iuh.shared.exception.AppException;
import fit.iuh.shared.exception.ErrorCode;
import fit.iuh.shared.repository.department.DepartmentRepository;
import fit.iuh.shared.repository.user.RoleRepository;
import fit.iuh.shared.repository.user.UserRepository;
import fit.iuh.shared.service.admin.UserImportService;
import fit.iuh.shared.service.user.UserService;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.text.Normalizer;
import java.util.*;
import java.util.regex.Pattern;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

/**
 * Nhập nhanh tài khoản từ Excel (Quản lý người dùng). Mỗi dòng tạo qua {@link
 * UserService#createUser} như tạo tay (kiểm tra trùng, vai trò, QTV khoa / trưởng đơn vị, nhật ký).
 * Dòng lỗi được bỏ qua và báo lại; dòng hợp lệ vẫn tạo. Không cấp được vai trò ADMIN.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class UserImportServiceImpl implements UserImportService {
    public static final String[] HEADERS = {
        "Mã cá nhân (*)",
        "Họ và tên (*)",
        "Email",
        "Số điện thoại",
        "Mã khoa / đơn vị",
        "Vai trò",
        "Mật khẩu"
    };
    private static final int MAX_ROWS = 1000;
    private static final Pattern PASSWORD =
            Pattern.compile("^(?=.*[a-z])(?=.*[A-Z])(?=.*\\d)(?=.*[^a-zA-Z0-9\\s]).{8,}$");
    private static final Pattern EMAIL = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");
    private static final Pattern PERSONAL_ID = Pattern.compile("^[A-Za-z0-9._-]{1,50}$");

    private final UserService users;
    private final UserRepository userRepository;
    private final RoleRepository roles;
    private final DepartmentRepository departments;

    public Result importUsers(MultipartFile file, String defaultPassword) {
        if (file == null || file.isEmpty())
            throw new AppException(ErrorCode.INVALID_REQUEST, "Chọn file Excel (.xlsx) cần nhập.");
        if (defaultPassword != null
                && !defaultPassword.isBlank()
                && !validPassword(defaultPassword))
            throw new AppException(
                    ErrorCode.INVALID_REQUEST,
                    "Mật khẩu mặc định phải dài ít nhất 8 ký tự, có chữ hoa, chữ thường, chữ số và ký tự đặc biệt.");

        Map<String, String> roleByKey = grantableRoles();
        Map<String, Department> deptByKey = new HashMap<>();
        for (Department d : departments.findAll()) {
            if (d.getDepartmentCode() != null) deptByKey.put(key(d.getDepartmentCode()), d);
            if (d.getDepartmentName() != null) deptByKey.putIfAbsent(key(d.getDepartmentName()), d);
        }

        List<RowError> errors = new ArrayList<>();
        List<String> created = new ArrayList<>();
        Set<String> seenIds = new HashSet<>();
        Set<String> seenEmails = new HashSet<>();
        int total = 0;
        DataFormatter fmt = new DataFormatter(Locale.ROOT);
        try (Workbook wb = WorkbookFactory.create(file.getInputStream())) {
            Sheet sheet = wb.getSheetAt(0);
            for (int r = 1; r <= sheet.getLastRowNum(); r++) {
                Row row = sheet.getRow(r);
                String[] c = new String[HEADERS.length];
                for (int i = 0; i < c.length; i++)
                    c[i] = row == null ? "" : fmt.formatCellValue(row.getCell(i)).trim();
                if (Arrays.stream(c).allMatch(String::isEmpty)) continue;
                if (++total > MAX_ROWS)
                    throw new AppException(
                            ErrorCode.INVALID_REQUEST,
                            "Mỗi lần nhập tối đa " + MAX_ROWS + " người dùng.");
                int excelRow = r + 1;
                String personalId = c[0],
                        fullName = c[1],
                        email = c[2],
                        phone = c[3],
                        dept = c[4],
                        roleText = c[5],
                        password = c[6];
                try {
                    if (personalId.isEmpty()) throw fail("Thiếu mã cá nhân.");
                    if (!PERSONAL_ID.matcher(personalId).matches())
                        throw fail("Mã cá nhân chỉ gồm chữ, số, dấu chấm, gạch (tối đa 50 ký tự).");
                    if (fullName.isEmpty()) throw fail("Thiếu họ và tên.");
                    if (!seenIds.add(personalId.toLowerCase(Locale.ROOT)))
                        throw fail("Mã cá nhân bị lặp trong file.");
                    if (userRepository.existsByPersonalId(personalId))
                        throw fail("Mã cá nhân đã có tài khoản.");
                    if (!email.isEmpty()) {
                        if (!EMAIL.matcher(email).matches()) throw fail("Email không hợp lệ.");
                        if (!seenEmails.add(email.toLowerCase(Locale.ROOT)))
                            throw fail("Email bị lặp trong file.");
                        if (userRepository.existsByEmail(email))
                            throw fail("Email đã được dùng cho tài khoản khác.");
                    }
                    String departmentId = null;
                    if (!dept.isEmpty()) {
                        Department d = deptByKey.get(key(dept));
                        if (d == null) throw fail("Không tìm thấy khoa / đơn vị \"" + dept + "\".");
                        departmentId = d.getId();
                    }
                    List<String> roleNames = new ArrayList<>();
                    for (String part : roleText.split("[,;\\n]")) {
                        if (part.isBlank()) continue;
                        if (key(part).equals(key(PredefinedRole.ADMIN_ROLE)))
                            throw fail("Không được cấp vai trò ADMIN.");
                        String name = roleByKey.get(key(part));
                        if (name == null)
                            throw fail("Vai trò không hợp lệ: \"" + part.trim() + "\".");
                        if (!roleNames.contains(name)) roleNames.add(name);
                    }
                    if (roleNames.isEmpty()) roleNames.add(PredefinedRole.GIANG_VIEN);
                    String pw = password.isEmpty() ? defaultPassword : password;
                    if (pw == null || pw.isBlank())
                        throw fail(
                                "Thiếu mật khẩu (điền cột Mật khẩu hoặc nhập mật khẩu mặc định).");
                    if (!validPassword(pw))
                        throw fail(
                                "Mật khẩu phải dài ít nhất 8 ký tự, có chữ hoa, chữ thường, chữ số và ký tự đặc biệt.");

                    var saved =
                            users.createUser(
                                    new UserCreationRequest(
                                            personalId,
                                            pw,
                                            email.isEmpty() ? null : email,
                                            fullName,
                                            phone.isEmpty() ? null : phone,
                                            roleNames,
                                            departmentId));
                    created.add(saved.getId());
                } catch (AppException e) {
                    errors.add(new RowError(excelRow, personalId, e.getMessage()));
                } catch (RuntimeException e) {
                    log.warn("Import user row {} failed", excelRow, e);
                    errors.add(new RowError(excelRow, personalId, "Không tạo được tài khoản."));
                }
            }
        } catch (IOException
                | org.apache.poi.EmptyFileException
                | org.apache.poi.openxml4j.exceptions.NotOfficeXmlFileException e) {
            throw new AppException(
                    ErrorCode.INVALID_REQUEST,
                    "Không đọc được file Excel. Hãy dùng file mẫu .xlsx.");
        }
        if (total == 0)
            throw new AppException(
                    ErrorCode.INVALID_REQUEST,
                    "File không có dòng dữ liệu nào (dòng 1 là tiêu đề).");
        return new Result(total, created.size(), created, errors);
    }

    /** File mẫu: sheet nhập liệu + sheet hướng dẫn (mã vai trò, mã khoa). */
    public byte[] template() {
        try (XSSFWorkbook wb = new XSSFWorkbook();
                var out = new ByteArrayOutputStream()) {
            CellStyle head = wb.createCellStyle();
            Font bold = wb.createFont();
            bold.setBold(true);
            head.setFont(bold);
            head.setFillForegroundColor(IndexedColors.PALE_BLUE.getIndex());
            head.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            CellStyle text = wb.createCellStyle();
            text.setDataFormat(
                    wb.createDataFormat().getFormat("@")); // mã cá nhân / SĐT giữ số 0 đầu

            Sheet s = wb.createSheet("Nguoi dung");
            Row h = s.createRow(0);
            for (int i = 0; i < HEADERS.length; i++) {
                Cell cell = h.createCell(i);
                cell.setCellValue(HEADERS[i]);
                cell.setCellStyle(head);
                s.setDefaultColumnStyle(i, text);
                s.setColumnWidth(i, i == 1 ? 28 * 256 : 20 * 256);
            }
            String[] sample = {
                "GV0001",
                "Nguyễn Văn A",
                "nguyenvana@iuh.edu.vn",
                "0912345678",
                departments.findAll().stream()
                        .map(Department::getDepartmentCode)
                        .filter(Objects::nonNull)
                        .findFirst()
                        .orElse(""),
                PredefinedRole.GIANG_VIEN,
                ""
            };
            Row ex = s.createRow(1);
            for (int i = 0; i < sample.length; i++) {
                Cell cell = ex.createCell(i);
                cell.setCellValue(sample[i]);
                cell.setCellStyle(text);
            }
            s.createFreezePane(0, 1);

            Sheet g = wb.createSheet("Huong dan");
            int r = 0;
            for (String line :
                    new String[] {
                        "Dòng 1 là tiêu đề, dữ liệu bắt đầu từ dòng 2. Cột có (*) là bắt buộc.",
                        "Vai trò: ghi mã vai trò, nhiều vai trò cách nhau bằng dấu phẩy. Để trống = Giảng viên. Không cấp được ADMIN.",
                        "Mã khoa / đơn vị: ghi mã hoặc tên khoa như danh sách bên dưới.",
                        "Mật khẩu: để trống thì dùng mật khẩu mặc định nhập trên màn hình. Tối thiểu 8 ký tự, có chữ hoa, chữ thường, số, ký tự đặc biệt.",
                        "Mỗi khoa chỉ có 1 Quản trị viên khoa (QUAN_TRI_VIEN_KHOA) và người đó phải có khoa."
                    }) g.createRow(r++).createCell(0).setCellValue(line);
            r++;
            Row rh = g.createRow(r++);
            rh.createCell(0).setCellValue("Mã vai trò");
            rh.createCell(1).setCellValue("Mô tả");
            rh.getCell(0).setCellStyle(head);
            rh.getCell(1).setCellStyle(head);
            for (Role role : roles.findAll()) {
                if (PredefinedRole.ADMIN_ROLE.equals(role.getName())) continue;
                Row row = g.createRow(r++);
                row.createCell(0).setCellValue(role.getName());
                row.createCell(1).setCellValue(Objects.toString(role.getDescription(), ""));
            }
            r++;
            Row dh = g.createRow(r++);
            dh.createCell(0).setCellValue("Mã khoa / đơn vị");
            dh.createCell(1).setCellValue("Tên khoa / đơn vị");
            dh.getCell(0).setCellStyle(head);
            dh.getCell(1).setCellStyle(head);
            for (Department d : departments.findAll()) {
                Row row = g.createRow(r++);
                row.createCell(0).setCellValue(Objects.toString(d.getDepartmentCode(), ""));
                row.createCell(1).setCellValue(Objects.toString(d.getDepartmentName(), ""));
            }
            g.setColumnWidth(0, 30 * 256);
            g.setColumnWidth(1, 45 * 256);
            wb.write(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new AppException(ErrorCode.INVALID_REQUEST, "Không tạo được file mẫu.");
        }
    }

    /** Mã vai trò (và mô tả) → tên vai trò, trừ ADMIN. */
    private Map<String, String> grantableRoles() {
        Map<String, String> map = new HashMap<>();
        for (Role role : roles.findAll()) {
            if (PredefinedRole.ADMIN_ROLE.equals(role.getName())) continue;
            map.put(key(role.getName()), role.getName());
            if (role.getDescription() != null)
                map.putIfAbsent(key(role.getDescription()), role.getName());
        }
        return map;
    }

    private static boolean validPassword(String pw) {
        return pw.getBytes(java.nio.charset.StandardCharsets.UTF_8).length <= 72
                && PASSWORD.matcher(pw).matches();
    }

    /** So khớp không phân biệt hoa thường / dấu / khoảng trắng thừa. */
    static String key(String s) {
        String n =
                Normalizer.normalize(s.trim(), Normalizer.Form.NFD)
                        .replaceAll("\\p{M}", "")
                        .replace('đ', 'd')
                        .replace('Đ', 'D');
        return n.toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
    }

    private static AppException fail(String message) {
        return new AppException(ErrorCode.INVALID_REQUEST, message);
    }
}
