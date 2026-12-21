package fit.iuh.innovation.runner;

import fit.iuh.innovation.dto.request.form.MarkerFieldSchema;
import fit.iuh.innovation.repository.innovation.InnovationRepository;
import fit.iuh.innovation.service.form.marker.FormAttachmentService;
import fit.iuh.innovation.service.form.marker.MarkerDocumentService;
import java.io.*;
import java.nio.file.*;
import java.time.LocalDate;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.multipart.MultipartFile;
import tools.jackson.databind.ObjectMapper;

/** Deliberately unavailable outside the isolated demo profile. */
@Component
@Profile("demo")
@RequiredArgsConstructor
@ConditionalOnProperty(name = "demo.generate-documents", havingValue = "true")
public class DashboardDemoDocuments implements CommandLineRunner {
    private final JdbcTemplate jdbc;
    private final InnovationRepository innovations;
    private final MarkerDocumentService documents;
    private final FormAttachmentService attachments;
    private final ObjectMapper json;
    private final TransactionTemplate transaction;
    private final ConfigurableApplicationContext context;
    private final fit.iuh.shared.service.storage.FileStorageService storage;

    @Override
    public void run(String... args) throws Exception {
        if (!"kltn_dashboard_demo"
                        .equals(jdbc.queryForObject("select current_database()", String.class))
                || !"kltn-dashboard-demo"
                        .equals(context.getEnvironment().getProperty("minio.bucket-name")))
            throw new IllegalStateException("Isolated demo database and bucket required");
        Path output = Path.of("demo-output/documents");
        Files.createDirectories(output);
        var rows =
                jdbc.queryForList(
                        "select i.id,u.personal_id from innovations i join users u on u.user_id=i.user_id where u.personal_id like 'demo.author-%' order by i.id");
        if (rows.size() != 30) throw new IllegalStateException("Expected 30 demo innovations");
        for (var row : rows)
            transaction.executeWithoutResult(
                    tx -> {
                        var idea = innovations.findById((String) row.get("id")).orElseThrow();
                        SecurityContextHolder.getContext()
                                .setAuthentication(
                                        new UsernamePasswordAuthenticationToken(
                                                row.get("personal_id"), null, List.of()));
                        var versions =
                                jdbc.queryForList(
                                        "select t.formt_template_id,t.template_type,v.template_version_id,v.fields_v2_json::text as fields from form_template t join template_version v on v.form_template_id=t.formt_template_id where t.innovation_round_id=? and v.archived=false",
                                        idea.getInnovationRound().getId());
                        if (versions.size() != 2)
                            throw new IllegalStateException(
                                    "Expected the configured template pair");
                        for (var version : versions) {
                            String template = (String) version.get("formt_template_id");
                            if (jdbc.queryForObject(
                                            "select count(*) from generated_documents where innovation_id=? and form_template_id=?",
                                            Long.class,
                                            idea.getId(),
                                            template)
                                    > 0) continue;
                            var fields =
                                    json.readValue(
                                            (String) version.get("fields"),
                                            MarkerFieldSchema[].class);
                            Map<String, Object> values = new LinkedHashMap<>();
                            for (var field : fields) {
                                if (Set.of("signature", "image").contains(field.type())) continue;
                                Object value =
                                        switch (field.type()) {
                                            case "date" -> LocalDate.now().toString();
                                            case "file" ->
                                                    List.of(
                                                            attachments.upload(
                                                                    evidence(
                                                                            idea
                                                                                    .getInnovationName())));
                                            case "table" -> {
                                                Map<String, Object> author = new LinkedHashMap<>();
                                                for (var column : field.columns())
                                                    author.put(
                                                            column.name(),
                                                            switch (column.name()) {
                                                                case "so_tt" -> "1";
                                                                case "ho_va_ten" ->
                                                                        idea.getUser()
                                                                                .getFullName();
                                                                case "ngay_thang_nam_sinh" ->
                                                                        "01/01/1985";
                                                                case "noi_cong_tac_hoac" ->
                                                                        idea.getUser()
                                                                                .getDepartment()
                                                                                .getDepartmentName();
                                                                case "ty_le_dong_gop" ->
                                                                        idea.getCoInnovation()
                                                                                        .isEmpty()
                                                                                ? "100"
                                                                                : "50";
                                                                case "chuc_danh" -> "Giảng viên";
                                                                default -> "Thạc sĩ";
                                                            });
                                                List<Map<String, Object>> authors =
                                                        new ArrayList<>();
                                                authors.add(author);
                                                for (var co : idea.getCoInnovation()) {
                                                    Map<String, Object> item =
                                                            new LinkedHashMap<>(author);
                                                    item.put(
                                                            "so_tt",
                                                            String.valueOf(authors.size() + 1));
                                                    item.put(
                                                            "ho_va_ten",
                                                            co.getCoInnovatorFullName());
                                                    item.put(
                                                            "noi_cong_tac_hoac",
                                                            Objects.toString(
                                                                    co
                                                                            .getCoInnovatorDepartmentName(),
                                                                    "Đơn vị phối hợp"));
                                                    authors.add(item);
                                                }
                                                yield authors;
                                            }
                                            default ->
                                                    switch (field.name()) {
                                                        case "ten_sang_kien" ->
                                                                idea.getInnovationName();
                                                        case "kinh_gui" ->
                                                                "Hội đồng sáng kiến Trường Đại học Công nghiệp TP. Hồ Chí Minh";
                                                        case "khoa_vien",
                                                                "linh_vuc_ap_dung",
                                                                "linh_vua_ap_dung" ->
                                                                idea.getUser()
                                                                        .getDepartment()
                                                                        .getDepartmentName();
                                                        case "chu_dau_tu_tao_ra_sang_kien" ->
                                                                "Trường Đại học Công nghiệp TP. Hồ Chí Minh";
                                                        case "tinh_trang_giai_phap" ->
                                                                "Quy trình hiện tại tổng hợp bằng bảng tính, cần đối chiếu thủ công và mất khoảng 120 phút mỗi tuần.";
                                                        case "muc_dich_cua_giai" ->
                                                                "Rút ngắn thời gian xử lý, chuẩn hóa biểu mẫu và giúp người phụ trách tra cứu tiến độ.";
                                                        case "noi_dung_giai_phap" ->
                                                                "Áp dụng "
                                                                        + idea.getInnovationName()
                                                                        + "; chuẩn hóa đầu vào, thử nghiệm trong 4 tuần và đối chiếu kết quả với cách làm hiện tại.";
                                                        case "kha_nang_ap_dung" ->
                                                                "Có thể triển khai trong khoa với thiết bị hiện có; tập huấn một buổi cho cán bộ phụ trách.";
                                                        case "hieu_qua_loi_ich",
                                                                "danh_gia_loi_ich" ->
                                                                "Thử nghiệm minh họa: giảm thời gian tổng hợp từ 120 xuống 45 phút mỗi tuần, giảm lỗi nhập liệu từ 8 xuống 2 lần/tháng.";
                                                        case "cam_ket_khong_sao" ->
                                                                "Tác giả cam kết tự xây dựng giải pháp, ghi rõ nguồn tham khảo và chịu trách nhiệm về nội dung hồ sơ demo.";
                                                        case "cac_thong_tin_can",
                                                                "nhung_thong_tin_can_bao_mat" ->
                                                                "Không có thông tin cần bảo mật; số liệu trong hồ sơ chỉ phục vụ trình diễn.";
                                                        default ->
                                                                "Máy tính có kết nối mạng, người phụ trách nhập liệu và quy trình hướng dẫn đã được thống nhất tại khoa.";
                                                    };
                                        };
                                values.put(field.name(), value);
                            }
                            var generated =
                                    documents.generate(
                                            template,
                                            (String) version.get("template_version_id"),
                                            values,
                                            "blank",
                                            idea);
                            try (var input =
                                    storage.loadAsResource(generated.getDocxFilePath())
                                            .getInputStream()) {
                                Files.copy(
                                        input,
                                        output.resolve(
                                                idea.getId()
                                                        + "-"
                                                        + version.get("template_type")
                                                        + ".docx"),
                                        StandardCopyOption.REPLACE_EXISTING);
                            } catch (IOException e) {
                                throw new UncheckedIOException(e);
                            }
                        }
                    });
        SecurityContextHolder.clearContext();
        System.out.println(
                "DEMO_DOCUMENTS_COMPLETE: 60 Word documents generated from configured templates");
        context.close();
    }

    private MultipartFile evidence(String title) {
        try {
            var image =
                    new java.awt.image.BufferedImage(
                            1100, 300, java.awt.image.BufferedImage.TYPE_INT_RGB);
            var graphics = image.createGraphics();
            graphics.setColor(java.awt.Color.WHITE);
            graphics.fillRect(0, 0, 1100, 300);
            graphics.setColor(java.awt.Color.BLACK);
            graphics.setFont(new java.awt.Font("Arial", java.awt.Font.BOLD, 22));
            graphics.drawString("MINH CHỨNG THỬ NGHIỆM - DỮ LIỆU DEMO", 30, 50);
            graphics.setFont(new java.awt.Font("Arial", java.awt.Font.PLAIN, 18));
            graphics.drawString(title, 30, 100);
            graphics.drawString("Thời gian tổng hợp: 120 phút/tuần → 45 phút/tuần", 30, 160);
            graphics.drawString(
                    "Lỗi nhập liệu: 8 lần/tháng → 2 lần/tháng; thời gian thử nghiệm: 4 tuần",
                    30,
                    210);
            graphics.dispose();
            var bytes = new ByteArrayOutputStream();
            javax.imageio.ImageIO.write(image, "png", bytes);
            return new EvidenceFile(bytes.toByteArray());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private record EvidenceFile(byte[] bytes) implements MultipartFile {
        public String getName() {
            return "file";
        }

        public String getOriginalFilename() {
            return "minh-chung-demo.png";
        }

        public String getContentType() {
            return "image/png";
        }

        public boolean isEmpty() {
            return bytes.length == 0;
        }

        public long getSize() {
            return bytes.length;
        }

        public byte[] getBytes() {
            return bytes;
        }

        public InputStream getInputStream() {
            return new ByteArrayInputStream(bytes);
        }

        public void transferTo(File file) throws IOException {
            Files.write(file.toPath(), bytes);
        }
    }
}
