package fit.iuh.shared.service.admin;

import fit.iuh.shared.constant.PredefinedRole;
import fit.iuh.shared.dto.request.user.UserCreationRequest;
import fit.iuh.shared.entity.Department;
import fit.iuh.shared.entity.Role;
import fit.iuh.shared.exception.AppException;
import fit.iuh.shared.exception.ErrorCode;
import fit.iuh.shared.repository.department.DepartmentRepository;
import fit.iuh.shared.repository.user.RoleRepository;
import fit.iuh.shared.repository.user.UserRepository;
import fit.iuh.shared.service.user.UserService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.text.Normalizer;
import java.util.*;
import java.util.regex.Pattern;

/**
 * Nhập nhanh tài khoản từ Excel (Quản lý người dùng). Mỗi dòng tạo qua {@link UserService#createUser} như tạo tay
 * (kiểm tra trùng, vai trò, QTV khoa / trưởng đơn vị, nhật ký). Dòng lỗi được bỏ qua và báo lại; dòng hợp lệ vẫn tạo.
 * Không cấp được vai trò ADMIN.
 */
public interface UserImportService {
    public record RowError(int row, String personalId, String message) {}

    public record Result(int total, int created, List<String> createdIds, List<RowError> errors) {}

    Result importUsers(MultipartFile file, String defaultPassword);
    byte[] template();
}
