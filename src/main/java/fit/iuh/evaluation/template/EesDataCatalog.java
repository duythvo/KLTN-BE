package fit.iuh.evaluation.template;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import fit.iuh.innovation.dto.request.form.MarkerFieldSchema;
import fit.iuh.shared.exception.MarkerTemplateValidationException;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.*;

/**
 * "Dữ liệu thông minh" của biểu mẫu đánh giá viên chức / thi đua (template/ees-data-catalog.json).
 * - server = true: hệ thống tự tính theo ngữ cảnh (đợt, đơn vị, người) — dùng được ở mọi biểu mẫu EES.
 * - slots: các chức năng có trang tự gửi dữ liệu này khi xuất (MAU_01, MAU_2_BIEN_BAN…).
 * Một mục có thể vừa server vừa slots: dữ liệu trang gửi (chưa lưu) được ưu tiên.
 */
@Component
public class EesDataCatalog {
    public record Group(String id, String label) {}
    /** Chức năng dùng biểu mẫu: thuộc giai đoạn nào, nhóm người dùng nào (đối tượng của mẫu). */
    public record Slot(String code, String name, String stage, String audience) {}
    /** code: mã biến tiếng Việt viết tắt dùng trong Word (ho_ten, nam_hoc…); key: dữ liệu hệ thống. */
    public record Column(String key, String label, String type, String code) {}
    public record Param(String name, String label, List<List<String>> options) {
        public Set<String> values() { Set<String> out = new LinkedHashSet<>(); options.forEach(o -> out.add(o.getFirst())); return out; }
    }
    public record Entry(String key, String label, String group, String type, Boolean server, List<String> slots,
                        List<Column> columns, List<Param> params, String code) {
        public boolean computed() { return Boolean.TRUE.equals(server); }
        public boolean list() { return "table".equals(type); }
    }
    public record Catalog(List<Group> groups, List<Slot> slots, List<Entry> entries) {}

    private final Catalog catalog;
    private final Map<String, Entry> byKey = new LinkedHashMap<>();

    public EesDataCatalog() {
        try (var in = getClass().getResourceAsStream("/template/ees-data-catalog.json")) {
            catalog = new ObjectMapper().configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false)
                    .readValue(Objects.requireNonNull(in, "ees-data-catalog.json"), Catalog.class);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        catalog.entries().forEach(e -> byKey.put(e.key(), e));
    }

    public Catalog catalog() { return catalog; }

    public Optional<Entry> entry(String key) { return Optional.ofNullable(key == null ? null : byKey.get(key)); }

    /** Cấu hình một trường lấy "Dữ liệu hệ thống": mã có trong danh mục, đúng dạng (bảng ↔ danh sách), tham số hợp lệ. */
    public void validate(MarkerFieldSchema field) {
        var source = field.source();
        var entry = entry(source.key()).orElseThrow(() -> fail("Dữ liệu hệ thống không tồn tại: " + source.key() + " (" + field.name() + ")"));
        boolean list = Set.of("table", "repeat").contains(field.type());
        if (entry.list() != list)
            throw fail((entry.list() ? "“" + entry.label() + "” là danh sách — đặt vào bảng hoặc nhóm lặp" : "“" + entry.label() + "” là một giá trị — không đặt vào bảng") + ": " + field.name());
        if (!list && "signature".equals(entry.type()) != Set.of("signature", "image").contains(field.type()))
            throw fail("“" + entry.label() + "” " + ("signature".equals(entry.type()) ? "là ảnh chữ ký — dùng ô chữ ký / ô ảnh" : "là chữ — không dùng ô ảnh") + ": " + field.name());
        Map<String, String> params = source.params() == null ? Map.of() : source.params();
        var allowed = entry.params() == null ? List.<Param>of() : entry.params();
        for (var name : params.keySet())
            if (allowed.stream().noneMatch(p -> p.name().equals(name))) throw fail("Tham số lạ “" + name + "”: " + field.name());
        for (var p : allowed) {
            String v = params.get(p.name());
            // no options: a free value (the signature field a signer's name / date belongs to)
            if (p.options().isEmpty() ? v == null || v.isBlank() : !p.values().contains(v)) throw fail("Chọn “" + p.label() + "” cho " + field.label());
        }
        if (list && field.columns() != null) {
            Set<String> columns = new HashSet<>();
            entry.columns().forEach(c -> columns.add(c.key()));
            for (var c : field.columns())
                if (c.source() == null || !"system".equals(c.source().kind()) || !columns.contains(c.source().key()))
                    throw fail("Cột “" + c.label() + "” của " + field.label() + " phải lấy một cột của danh sách.");
        }
    }

    private static MarkerTemplateValidationException fail(String message) { return new MarkerTemplateValidationException(message); }
}
