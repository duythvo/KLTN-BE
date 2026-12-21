package fit.iuh.shared.service.admin;

import fit.iuh.shared.service.user.UserService;
import java.util.*;
import org.apache.poi.ss.usermodel.*;
import org.springframework.web.multipart.MultipartFile;

/**
 * Nhập nhanh tài khoản từ Excel (Quản lý người dùng). Mỗi dòng tạo qua {@link
 * UserService#createUser} như tạo tay (kiểm tra trùng, vai trò, QTV khoa / trưởng đơn vị, nhật ký).
 * Dòng lỗi được bỏ qua và báo lại; dòng hợp lệ vẫn tạo. Không cấp được vai trò ADMIN.
 */
public interface UserImportService {
    public record RowError(int row, String personalId, String message) {}

    public record Result(int total, int created, List<String> createdIds, List<RowError> errors) {}

    Result importUsers(MultipartFile file, String defaultPassword);

    byte[] template();
}
