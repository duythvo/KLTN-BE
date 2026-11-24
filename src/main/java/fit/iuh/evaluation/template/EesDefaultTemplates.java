package fit.iuh.evaluation.template;

import fit.iuh.innovation.dto.request.form.FieldSource;
import fit.iuh.innovation.dto.request.form.MarkerFieldSchema;
import fit.iuh.innovation.dto.request.form.MarkerTemplateUploadRequest;
import fit.iuh.innovation.service.form.marker.MarkerTemplateService;
import fit.iuh.innovation.service.form.sdt.PlaceholderConverter;
import fit.iuh.innovation.service.form.sdt.SignatureLayout;
import fit.iuh.innovation.service.form.sdt.PlaceholderConverter.Removal;
import fit.iuh.innovation.service.form.sdt.PlaceholderConverter.RemovalKind;
import fit.iuh.shared.exception.AppException;
import fit.iuh.shared.exception.ErrorCode;
import fit.iuh.shared.service.storage.FileStorageService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.*;

/**
 * Biểu mẫu V3 dựng sẵn từ bộ biểu mẫu gốc (template/evaluation/defaults/&lt;MÃ&gt;.docx, viết bằng {tenBien}), cấu hình như người
 * dùng làm trong trình soạn: bỏ dòng hướng dẫn, quét biến / bảng / nhóm lặp, mỗi biến chọn "Dữ liệu thông minh" trùng mã
 * (danh sách QĐ "Lao động tiên tiến" lấy danh sách hệ thống theo mốc). Lưu qua MarkerTemplateService (cùng kiểm tra với nút
 * "Lưu mẫu") rồi gắn vào chức năng.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class EesDefaultTemplates {
    static final String DIR = "templates/evaluation/forms";

    /** Dòng hướng dẫn của bộ biểu mẫu (không in ra văn bản). */
    static final Map<String, List<Removal>> GUIDANCE = Map.of(
            "MAU_1_TO_TRINH", List.of(new Removal(RemovalKind.PARAGRAPH, "Ghi chú:"), new Removal(RemovalKind.PARAGRAPH, "- 01 Tờ trình chung"),
                    new Removal(RemovalKind.PARAGRAPH, "- Các Báo cáo thành tích được kẹp")),
            "MAU_03", List.of(new Removal(RemovalKind.TO_END, "Tham khảo nội dung để nhận xét")),
            "MAU_4_TAP_THE_LDTT", List.of(new Removal(RemovalKind.INLINE, "(Ghi đầy đủ bằng chữ in thường, không viết tắt)")),
            "MAU_5_TAP_THE_LDXS", List.of(new Removal(RemovalKind.INLINE, "(Ghi đầy đủ bằng chữ in thường, không viết tắt)")),
            "MAU_06_CSTDCS", List.of(new Removal(RemovalKind.PARAGRAPH, "Báo cáo thành tích trong năm học mà viên chức được đề nghị"),
                    new Removal(RemovalKind.PARAGRAPH, "(Khai thông tin đánh giá xếp loại"),
                    new Removal(RemovalKind.INLINE, "(ghi bằng chữ in thường, không viết tắt)")));

    /**
     * Khối ký dựng lại theo thể thức: mỗi người ký một cột, mọi dòng căn giữa cùng trục; đủ chữ ký cho mọi chức danh
     * (Mẫu 6 thêm Trưởng đơn vị, Mẫu 5 thêm Ban Giám hiệu, Biên bản HĐ trường thêm Thư ký).
     * Ô chữ ký của người chưa ký trong quy trình lấy dữ liệu trang gửi (để trống nếu chưa có), không tự chèn chữ ký lưu sẵn.
     */
    static final String SIGN_NOTE = "(Ký, ghi rõ họ tên)";
    static final Map<String, List<SignatureLayout.Block>> SIGNATURES = Map.ofEntries(
            Map.entry("MAU_01", personal()), Map.entry("MAU_02", personal()),
            Map.entry("MAU_03", List.of(block("T/M CHI ỦY", "{secretaryName}", signer(null, List.of("T/M CHI ỦY", "BÍ THƯ"), null, "secretarySignature", "secretaryName")))),
            Map.entry("MAU_06_CSTDCS", List.of(block("TRƯỞNG ĐƠN VỊ", "{fullName}",
                    signer(null, List.of("TRƯỞNG ĐƠN VỊ"), SIGN_NOTE, "unitLeaderSignature", "unitLeaderFullName"),
                    signer(null, List.of("NGƯỜI BÁO CÁO THÀNH TÍCH"), SIGN_NOTE, "signatureImage", "fullName")))),
            Map.entry("MAU_1_TO_TRINH", List.of(block("TRƯỞNG ĐƠN VỊ", "{leaderName}", signer(null, List.of("TRƯỞNG ĐƠN VỊ"), SIGN_NOTE, "leaderSignature", "leaderName")))),
            Map.entry("MAU_2_BIEN_BAN", List.of(block("THƯ KÝ", "{secretaryName}",
                    signer(null, List.of("THƯ KÝ"), SIGN_NOTE, "secretarySignature", "secretaryName"),
                    signer(null, List.of("TRƯỞNG ĐƠN VỊ"), SIGN_NOTE, "leaderSignature", "chairmanName")))),
            Map.entry("MAU_4_TAP_THE_LDTT", List.of(block("TRƯỞNG ĐƠN VỊ", "{unitLeaderName}", signer(null, List.of("TRƯỞNG ĐƠN VỊ"), SIGN_NOTE, "unitLeaderSignature", "unitLeaderName")))),
            Map.entry("MAU_5_TAP_THE_LDXS", List.of(new SignatureLayout.Block("BAN GIÁM HIỆU", "XÁC NHẬN CỦA CẤP TRÌNH KHEN THƯỞNG", List.of(
                    signer(null, List.of("BAN GIÁM HIỆU"), SIGN_NOTE, "schoolSignature", "schoolSignerName"),
                    signer(null, List.of("TRƯỞNG ĐƠN VỊ"), SIGN_NOTE, "unitLeaderSignature", "unitLeaderName")), "XÁC NHẬN CỦA CẤP TRÌNH KHEN THƯỞNG"))),
            Map.entry("MAU_07_DON_VI", List.of(
                    block("{signDay}", "{leaderName}", signer("TP.HCM, ngày {signDay} tháng {signMonth} năm {signYear}", List.of("TRƯỞNG ĐƠN VỊ"), SIGN_NOTE, "leaderSignature", "leaderName")),
                    block("{schoolSignDay}", "{schoolSignerName}", signer("TP.HCM, ngày {schoolSignDay} tháng {schoolSignMonth} năm {schoolSignYear}", List.of("BAN GIÁM HIỆU"), null, "schoolSignature", "schoolSignerName")))),
            Map.entry("QD_KHEN_THUONG", List.of(block("{signerTitle}", "{signerName}", signer(null, List.of("{signerTitle}"), null, "signature", "signerName")))),
            Map.entry("BIEN_BAN_HD_TRUONG", List.of(block("CHỦ TỊCH HỘI ĐỒNG", "{signerName}",
                    signer(null, List.of("THƯ KÝ"), null, "secretarySignature", "secretaryName"),
                    signer(null, List.of("CHỦ TỊCH HỘI ĐỒNG"), null, "signature", "signerName")))));

    private static List<SignatureLayout.Block> personal() {
        return List.of(
                block("{signDay}", "{fullName}", signer("TP. Hồ Chí Minh, ngày {signDay} tháng {signMonth} năm {signYear}", List.of("NGƯỜI TỰ NHẬN XÉT"), SIGN_NOTE, "signatureImage", "fullName")),
                block("{leaderSignDay}", "{leaderName}", signer("TP. Hồ Chí Minh, ngày {leaderSignDay} tháng {leaderSignMonth} năm {leaderSignYear}",
                        List.of("NGƯỜI NHẬN XÉT, ĐÁNH GIÁ"), SIGN_NOTE, "leaderSignature", "leaderName")),
                block("{schoolSignDay}", "{schoolSignerName}", signer("TP. Hồ Chí Minh, ngày {schoolSignDay} tháng {schoolSignMonth} năm {schoolSignYear}",
                        List.of("NGƯỜI CÓ THẨM QUYỀN ĐÁNH GIÁ"), "(Ký tên, ghi rõ họ tên, đóng dấu)", "schoolSignature", "schoolSignerName")));
    }

    private static SignatureLayout.Block block(String start, String end, SignatureLayout.Signer... signers) {
        return new SignatureLayout.Block(start, end, List.of(signers), null);
    }

    private static SignatureLayout.Signer signer(String date, List<String> titles, String note, String signature, String name) {
        return new SignatureLayout.Signer(date, titles, note, "{%" + signature + "}", "{" + name + "}");
    }

    /** Dữ liệu khác mã biến của file gốc: danh sách LĐTT của Quyết định lấy từ danh sách hệ thống (trường duyệt, toàn trường). */
    static final Map<String, FieldSource> SOURCE_OVERRIDES = Map.of(
            "QD_KHEN_THUONG.ldtt", new FieldSource("system", "awardList", null, null, null, null, null, null, null,
                    Map.of("title", "TITLE_LDTT_CN", "stage", "SCHOOL", "scope", "SCHOOL")));

    private final EesDataCatalog catalog;
    private final MarkerTemplateService templates;
    private final FileStorageService storage;

    public record Created(String code, String templateId, int fields) {}

    public boolean bound(String code) {
        return boundId(code) != null;
    }

    /** Mẫu V3 đang dùng cho chức năng (null: chưa có). */
    public String boundId(String code) {
        try (InputStream in = storage.loadAsResource(DIR + "/" + code + ".v3.json").getInputStream()) {
            var m = java.util.regex.Pattern.compile("\"templateId\"\s*:\s*\"([^\"]+)\"").matcher(new String(in.readAllBytes(), StandardCharsets.UTF_8));
            return m.find() ? m.group(1) : null;
        } catch (Exception notBound) {
            return null;
        }
    }

    /** Dựng, lưu thành mẫu thư viện "EES:&lt;mã&gt;" và (bind) dùng mẫu này cho chức năng. */
    public Created create(String code, boolean bind) {
        var slot = catalog.catalog().slots().stream().filter(s -> s.code().equals(code)).findFirst()
                .orElseThrow(() -> new AppException(ErrorCode.INVALID_REQUEST, "Mẫu biểu không tồn tại: " + code));
        byte[] source = read(code);
        var converted = convert(code, source);
        var fields = fields(code, converted);
        var request = new MarkerTemplateUploadRequest(slot.name(), "Dựng từ bộ biểu mẫu gốc — chỉnh lại được trong trình soạn.", null,
                "EES:" + code, slot.audience(), "v3", 2, fields, null);
        var saved = templates.create(request, file(code + ".docx", source), file("compiled.docx", converted.docx()));
        if (bind) storage.store(new ByteArrayInputStream(("{\"templateId\":\"" + saved.id() + "\"}").getBytes(StandardCharsets.UTF_8)), DIR, code + ".v3.json");
        log.info("EES default template {} → {} ({} fields)", code, saved.id(), fields.size());
        return new Created(code, saved.id(), fields.size());
    }

    PlaceholderConverter.Result convert(String code, byte[] source) {
        byte[] laidOut = SignatureLayout.apply(source, SIGNATURES.getOrDefault(code, List.of()));
        return PlaceholderConverter.convert(laidOut, GUIDANCE.getOrDefault(code, List.of()), path -> labelOf(code, path), path -> nameOf(code, path));
    }

    /** Mã biến trong Word: tiếng Việt viết tắt của danh mục (ho_ten, nam_hoc…; cột: list.cột). */
    String nameOf(String code, String path) {
        int dot = path.indexOf('.');
        if (dot < 0) return catalog.entry(path).map(EesDataCatalog.Entry::code).filter(c -> c != null && !c.isBlank()).orElse(path);
        String list = path.substring(0, dot), column = path.substring(dot + 1);
        var override = SOURCE_OVERRIDES.get(code + "." + list);
        return catalog.entry(override == null ? list : override.key()).map(EesDataCatalog.Entry::columns).orElse(List.of()).stream()
                .filter(c -> c.key().equals(column) && c.code() != null).map(EesDataCatalog.Column::code).findFirst().orElse(column);
    }

    // ---------------------------------------------------------------- chọn dữ liệu cho từng biến

    List<MarkerFieldSchema> fields(String code, PlaceholderConverter.Result converted) {
        List<MarkerFieldSchema> out = new ArrayList<>();
        Set<String> loopNames = new HashSet<>();
        for (var loop : converted.loops()) {
            loopNames.add(loop.name());
            var source = SOURCE_OVERRIDES.getOrDefault(code + "." + loop.name(), system(loop.name(), null));
            var entry = catalog.entry(source.key()).orElse(null);
            List<MarkerFieldSchema> columns = loop.columns().stream().map(c -> {
                boolean known = entry != null && entry.columns() != null && entry.columns().stream().anyMatch(x -> x.key().equals(c));
                return field(nameOf(code, loop.name() + "." + c), labelOf(code, loop.name() + "." + c), "text", known ? system(c, null) : null, null);
            }).toList();
            out.add(field(nameOf(code, loop.name()), entry == null ? loop.name() : entry.label(), loop.table() ? "table" : "repeat", entry == null ? null : source, columns));
        }
        converted.scalars().forEach((name, picture) -> {
            if (loopNames.contains(name)) return;
            var entry = catalog.entry(name).filter(e -> !e.list()).orElse(null);
            String type = picture ? "signature" : entry != null && "textarea".equals(entry.type()) ? "textarea" : "text";
            if (entry != null && "signature".equals(entry.type()) != picture) entry = null; // dữ liệu không hợp chỗ đặt: người điền nhập
            out.add(field(nameOf(code, name), entry == null ? name : entry.label(), type, entry == null ? null : system(name, null), null));
        });
        return out;
    }

    private String labelOf(String code, String path) {
        int dot = path.indexOf('.');
        if (dot < 0) return catalog.entry(path).map(EesDataCatalog.Entry::label).orElse(path);
        String list = path.substring(0, dot), column = path.substring(dot + 1);
        var override = SOURCE_OVERRIDES.get(code + "." + list);
        return catalog.entry(override == null ? list : override.key()).map(EesDataCatalog.Entry::columns).orElse(List.of()).stream()
                .filter(c -> c.key().equals(column)).map(EesDataCatalog.Column::label).findFirst().orElse(column);
    }

    private static FieldSource system(String key, Map<String, String> params) {
        return new FieldSource("system", key, null, null, null, null, null, null, null, params);
    }

    private static MarkerFieldSchema field(String name, String label, String type, FieldSource source, List<MarkerFieldSchema> columns) {
        return new MarkerFieldSchema(name, label, type, false, null, null, columns, null, null,
                "signature".equals(type) ? new MarkerFieldSchema.Signature(150.0, "center") : null, 1.0, null, null, null,
                "repeat".equals(type) ? Boolean.TRUE : null, null, source);
    }

    private byte[] read(String code) {
        try (InputStream in = getClass().getResourceAsStream("/template/evaluation/defaults/" + code + ".docx")) {
            if (in == null) throw new AppException(ErrorCode.INVALID_REQUEST, "Chưa có file gốc cho " + code);
            return in.readAllBytes();
        } catch (IOException e) {
            throw new AppException(ErrorCode.TEMPLATE_FILE_UPLOAD_FAILED);
        }
    }

    private static MultipartFile file(String name, byte[] data) {
        return new MultipartFile() {
            public String getName() { return "file"; }
            public String getOriginalFilename() { return name; }
            public String getContentType() { return "application/vnd.openxmlformats-officedocument.wordprocessingml.document"; }
            public boolean isEmpty() { return data.length == 0; }
            public long getSize() { return data.length; }
            public byte[] getBytes() { return data.clone(); }
            public InputStream getInputStream() { return new ByteArrayInputStream(data); }
            public void transferTo(java.io.File target) throws IOException { java.nio.file.Files.write(target.toPath(), data); }
        };
    }
}
