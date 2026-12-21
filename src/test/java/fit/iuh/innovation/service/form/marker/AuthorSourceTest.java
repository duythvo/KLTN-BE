package fit.iuh.innovation.service.form.marker;

import static org.junit.jupiter.api.Assertions.*;

import fit.iuh.innovation.dto.request.form.FieldSource;
import fit.iuh.innovation.dto.request.form.MarkerFieldSchema;
import fit.iuh.innovation.entity.CoInnovation;
import fit.iuh.innovation.entity.Innovation;
import fit.iuh.shared.entity.Department;
import fit.iuh.shared.entity.User;
import fit.iuh.shared.exception.MarkerTemplateValidationException;
import java.util.LinkedHashSet;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Bảng "Tác giả của sáng kiến": mỗi dòng một tác giả, cột lấy thông tin tác giả của dòng. */
class AuthorSourceTest {
    static FieldSource source(String kind, String key) {
        return new FieldSource(kind, key, null, null, null, null, null, null, null);
    }

    static MarkerFieldSchema field(
            String name, String type, FieldSource source, List<MarkerFieldSchema> columns) {
        return new MarkerFieldSchema(
                name, name, type, false, null, null, columns, null, null, null, 1.0, null, null,
                null, null, null, source);
    }

    @Test
    void mainAuthorFirstThenCoAuthorsWithTheirDetails() {
        var cntt = Department.builder().departmentName("Khoa CNTT").build();
        var main =
                User.builder()
                        .id("u1")
                        .fullName("Nguyễn Văn A")
                        .email("a@iuh.edu.vn")
                        .personalId("GV01")
                        .department(cntt)
                        .build();
        var linked =
                User.builder()
                        .id("u2")
                        .fullName("Trần Thị B")
                        .email("b@iuh.edu.vn")
                        .department(cntt)
                        .build();
        var innovation =
                Innovation.builder()
                        .id("i1")
                        .user(main)
                        .coInnovation(
                                new LinkedHashSet<>(
                                        List.of(
                                                CoInnovation.builder()
                                                        .id("c2")
                                                        .coInnovatorFullName("Lê C")
                                                        .coInnovatorDepartmentName("Công ty X")
                                                        .contactInfo("0909")
                                                        .build(),
                                                CoInnovation.builder()
                                                        .id("c1")
                                                        .user(linked)
                                                        .build())))
                        .build();

        var authors = TemplateSourceResolver.authors(innovation, null);

        assertEquals(
                List.of("Nguyễn Văn A", "Trần Thị B", "Lê C"),
                authors.stream().map(TemplateSourceResolver.Author::fullName).toList());
        assertEquals("Tác giả chính", authors.get(0).value("role", 1));
        assertEquals("Đồng tác giả", authors.get(1).value("role", 2));
        assertEquals("Khoa CNTT", authors.get(1).value("departmentName", 2));
        assertEquals("Công ty X", authors.get(2).value("departmentName", 3));
        assertEquals("0909", authors.get(2).value("contactInfo", 3));
        assertNull(authors.get(2).value("email", 3)); // không có trong hệ thống: người nộp tự nhập
        assertEquals(3, authors.get(2).value("sequence", 3));
        assertEquals(
                List.of("user:u1", "co:c1", "co:c2"),
                authors.stream().map(TemplateSourceResolver.Author::id).toList());
    }

    @Test
    void coAuthorsFollowEntryOrderNotIds() {
        var main = User.builder().id("u1").fullName("Chính").build();
        // id ngẫu nhiên (UUID) không phản ánh thứ tự nhập: "z" nhập trước "a"
        var innovation =
                Innovation.builder()
                        .id("i1")
                        .user(main)
                        .coInnovation(
                                new LinkedHashSet<>(
                                        List.of(
                                                CoInnovation.builder()
                                                        .id("a")
                                                        .coInnovatorFullName("Thứ hai")
                                                        .sortOrder(1)
                                                        .build(),
                                                CoInnovation.builder()
                                                        .id("z")
                                                        .coInnovatorFullName("Thứ nhất")
                                                        .sortOrder(0)
                                                        .build(),
                                                CoInnovation.builder()
                                                        .id("m")
                                                        .coInnovatorFullName("Cũ, chưa có thứ tự")
                                                        .build())))
                        .build();
        assertEquals(
                List.of("Chính", "Thứ nhất", "Thứ hai", "Cũ, chưa có thứ tự"),
                TemplateSourceResolver.authors(innovation, null).stream()
                        .map(TemplateSourceResolver.Author::fullName)
                        .toList());
    }

    @Test
    void withoutInnovationTheSignedInUserIsTheOnlyRow() {
        var me = User.builder().id("me").fullName("Tôi").build();
        assertEquals(
                List.of("Tôi"),
                TemplateSourceResolver.authors(null, me).stream()
                        .map(TemplateSourceResolver.Author::fullName)
                        .toList());
    }

    @Test
    void validatorAcceptsAuthorTableAndRejectsBadKeys() {
        var validator = new MarkerTemplateValidator();
        var table =
                field(
                        "tac_gia",
                        "table",
                        source("authors", null),
                        List.of(
                                field("ho_ten", "text", source("author", "fullName"), null),
                                field("ngay_sinh", "text", null, null)));
        assertDoesNotThrow(() -> validator.normalize(List.of(table)));

        var bad =
                field(
                        "tac_gia",
                        "table",
                        source("authors", null),
                        List.of(field("x", "text", source("author", "birthDate"), null)));
        assertThrows(
                MarkerTemplateValidationException.class, () -> validator.normalize(List.of(bad)));
        var notTable = field("ten", "text", source("authors", null), null);
        assertThrows(
                MarkerTemplateValidationException.class,
                () -> validator.normalize(List.of(notTable)));
    }
}
