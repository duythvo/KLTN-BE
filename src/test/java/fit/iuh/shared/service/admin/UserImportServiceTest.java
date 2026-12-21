package fit.iuh.shared.service.admin;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import fit.iuh.shared.dto.request.user.UserCreationRequest;
import fit.iuh.shared.dto.response.auth.UserResponse;
import fit.iuh.shared.entity.Department;
import fit.iuh.shared.entity.Role;
import fit.iuh.shared.exception.AppException;
import fit.iuh.shared.exception.ErrorCode;
import fit.iuh.shared.repository.department.DepartmentRepository;
import fit.iuh.shared.repository.user.RoleRepository;
import fit.iuh.shared.repository.user.UserRepository;
import fit.iuh.shared.service.admin.impl.UserImportServiceImpl;
import fit.iuh.shared.service.user.UserService;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.List;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mock.web.MockMultipartFile;

/** Nhập người dùng từ Excel: dòng hợp lệ được tạo, dòng lỗi được báo, không cấp được ADMIN. */
class UserImportServiceTest {
    UserService users = mock(UserService.class);
    UserRepository userRepository = mock(UserRepository.class);
    RoleRepository roles = mock(RoleRepository.class);
    DepartmentRepository departments = mock(DepartmentRepository.class);
    UserImportService service =
            new UserImportServiceImpl(users, userRepository, roles, departments);

    @BeforeEach
    void setup() {
        when(roles.findAll())
                .thenReturn(
                        List.of(
                                Role.builder().name("ADMIN").build(),
                                Role.builder().name("GIANG_VIEN").description("Giảng viên").build(),
                                Role.builder().name("THU_KY").description("Thư ký").build()));
        when(departments.findAll())
                .thenReturn(
                        List.of(
                                Department.builder()
                                        .id("d1")
                                        .departmentCode("CNTT")
                                        .departmentName("Khoa Công nghệ thông tin")
                                        .build()));
        when(userRepository.existsByPersonalId("OLD01")).thenReturn(true);
        when(users.createUser(any()))
                .thenAnswer(
                        i -> {
                            var r = new UserResponse();
                            r.setId("id-" + ((UserCreationRequest) i.getArgument(0)).personalId());
                            return r;
                        });
    }

    static MockMultipartFile xlsx(String[]... rows) throws Exception {
        try (var wb = new XSSFWorkbook();
                var out = new ByteArrayOutputStream()) {
            var s = wb.createSheet();
            s.createRow(0).createCell(0).setCellValue("header");
            for (int r = 0; r < rows.length; r++) {
                var row = s.createRow(r + 1);
                for (int c = 0; c < rows[r].length; c++) row.createCell(c).setCellValue(rows[r][c]);
            }
            wb.write(out);
            return new MockMultipartFile(
                    "file", "u.xlsx", "application/octet-stream", out.toByteArray());
        }
    }

    @Test
    void createsValidRowsAndReportsBadOnes() throws Exception {
        var result =
                service.importUsers(
                        xlsx(
                                new String[] {
                                    "GV01",
                                    "Nguyễn Văn A",
                                    "a@iuh.edu.vn",
                                    "0912",
                                    "cntt",
                                    "giảng viên, THU_KY",
                                    ""
                                },
                                new String[] {
                                    "GV02",
                                    "Trần B",
                                    "",
                                    "",
                                    "Khoa Công nghệ thông tin",
                                    "",
                                    "Khac123!"
                                },
                                new String[] {"GV03", "Lê C", "", "", "", "ADMIN", ""},
                                new String[] {"OLD01", "Cũ", "", "", "", "", ""},
                                new String[] {"GV04", "", "", "", "", "", ""},
                                new String[] {"GV05", "D", "", "", "KHOA_LA", "", ""},
                                new String[] {"GV01", "Lặp", "", "", "", "", ""}),
                        "Macdinh1!");

        assertEquals(7, result.total());
        assertEquals(2, result.created());
        assertEquals(
                List.of(4, 5, 6, 7, 8),
                result.errors().stream().map(UserImportService.RowError::row).toList());
        assertTrue(result.errors().get(0).message().contains("ADMIN"));

        var captor = ArgumentCaptor.forClass(UserCreationRequest.class);
        verify(users, times(2)).createUser(captor.capture());
        var first = captor.getAllValues().get(0);
        assertEquals(List.of("GIANG_VIEN", "THU_KY"), first.roles());
        assertEquals("d1", first.departmentId());
        assertEquals("Macdinh1!", first.password());
        assertEquals(List.of("GIANG_VIEN"), captor.getAllValues().get(1).roles());
        assertEquals("Khac123!", captor.getAllValues().get(1).password());
    }

    @Test
    void weakDefaultPasswordIsRejected() {
        var e =
                assertThrows(
                        AppException.class,
                        () -> service.importUsers(xlsx(new String[] {"GV01", "A"}), "123"));
        assertEquals(ErrorCode.INVALID_REQUEST, e.getErrorCode());
    }

    @Test
    void templateIsAWorkbookWithoutAdminRole() throws Exception {
        try (var wb = new XSSFWorkbook(new ByteArrayInputStream(service.template()))) {
            assertEquals(
                    "Mã cá nhân (*)", wb.getSheetAt(0).getRow(0).getCell(0).getStringCellValue());
            for (var row : wb.getSheetAt(1))
                assertNotEquals(
                        "ADMIN",
                        row.getCell(0) == null ? null : row.getCell(0).getStringCellValue());
        }
    }
}
