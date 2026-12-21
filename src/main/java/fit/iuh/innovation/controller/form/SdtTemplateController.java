package fit.iuh.innovation.controller.form;

import fit.iuh.innovation.service.form.sdt.FloatingFieldTransformer;
import fit.iuh.innovation.service.form.sdt.SdtInspector;
import fit.iuh.innovation.service.form.sdt.TableClassifier;
import fit.iuh.innovation.service.form.sdt.TableFieldTransformer;
import fit.iuh.shared.dto.response.ApiResponse;
import fit.iuh.shared.exception.MarkerTemplateValidationException;
import java.io.IOException;
import java.util.List;
import java.util.Locale;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

/**
 * Engine v3 editor helpers. The editor (SuperDoc) owns the document; these endpoints only analyse
 * it and apply structural transforms (table scan) that are easier and safer on the raw OOXML.
 */
@RestController
@RequestMapping("/api/form-templates/v3")
@RequiredArgsConstructor
public class SdtTemplateController {
    private final TableClassifier classifier;
    private final SdtInspector inspector;
    private final TableFieldTransformer transformer;
    private final FloatingFieldTransformer floating;

    public record ControlView(
            String tag,
            String kind,
            String key,
            String option,
            String tableKey,
            String column,
            String alias,
            String controlType,
            String scope,
            String part) {}

    public record AnalysisResponse(
            List<TableClassifier.TableAnalysis> tables,
            List<ControlView> controls,
            List<String> problems) {}

    public record TableApplyRequest(
            String tableKey,
            List<TableFieldTransformer.ColumnSpec> columns,
            Integer templateRowCount,
            Integer templateRow) {
        public TableApplyRequest(String tableKey, List<TableFieldTransformer.ColumnSpec> columns) {
            this(tableKey, columns, null, null);
        }

        public TableApplyRequest(
                String tableKey,
                List<TableFieldTransformer.ColumnSpec> columns,
                Integer templateRowCount) {
            this(tableKey, columns, templateRowCount, null);
        }
    }

    @PostMapping(value = "/analyze", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAnyRole('ADMIN', 'QUAN_TRI_VIEN_QLKH_HTQT')")
    public ApiResponse<AnalysisResponse> analyze(@RequestPart("file") MultipartFile file) {
        byte[] bytes = read(file);
        var controls = inspector.inspect(bytes);
        var views =
                controls.stream()
                        .map(
                                c ->
                                        new ControlView(
                                                c.tag(),
                                                c.kind().name(),
                                                c.key(),
                                                c.option(),
                                                c.tableKey(),
                                                c.column(),
                                                c.alias(),
                                                c.controlType(),
                                                c.scope(),
                                                c.part()))
                        .toList();
        return ApiResponse.<AnalysisResponse>builder()
                .result(
                        new AnalysisResponse(
                                classifier.analyze(bytes), views, inspector.problems(controls)))
                .build();
    }

    @PostMapping(value = "/tables/{index}/apply", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAnyRole('ADMIN', 'QUAN_TRI_VIEN_QLKH_HTQT')")
    public ResponseEntity<byte[]> applyTable(
            @PathVariable int index,
            @RequestPart("file") MultipartFile file,
            @RequestPart(value = "spec", required = false) TableApplyRequest spec) {
        var result =
                transformer.apply(
                        read(file),
                        index,
                        spec == null ? null : spec.tableKey(),
                        spec == null ? null : spec.columns(),
                        spec == null ? null : spec.templateRowCount(),
                        spec == null ? null : spec.templateRow());
        return ResponseEntity.ok()
                .contentType(
                        MediaType.parseMediaType(
                                "application/vnd.openxmlformats-officedocument.wordprocessingml.document"))
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"template.docx\"")
                .header("X-Table-Key", result.table().tableKey())
                .body(result.docx());
    }

    public record CellsRequest(List<TableFieldTransformer.CellSpec> cells) {}

    /** Bảng cố định (bảng chấm điểm): mỗi ô chọn thành một biến riêng, các ô khác giữ nguyên. */
    @PostMapping(value = "/tables/{index}/cells", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAnyRole('ADMIN', 'QUAN_TRI_VIEN_QLKH_HTQT')")
    public ResponseEntity<byte[]> applyCells(
            @PathVariable int index,
            @RequestPart("file") MultipartFile file,
            @RequestPart("spec") CellsRequest spec) {
        var result = transformer.applyCells(read(file), index, spec == null ? null : spec.cells());
        return ResponseEntity.ok()
                .contentType(
                        MediaType.parseMediaType(
                                "application/vnd.openxmlformats-officedocument.wordprocessingml.document"))
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"template.docx\"")
                .body(result.docx());
    }

    /**
     * Moves a text variable into a floating text box (or back inline) and returns the updated
     * document.
     */
    @PostMapping(value = "/floating", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAnyRole('ADMIN', 'QUAN_TRI_VIEN_QLKH_HTQT')")
    public ResponseEntity<byte[]> floating(
            @RequestPart("file") MultipartFile file,
            @RequestPart("spec") FloatingFieldTransformer.FloatSpec spec) {
        return docx(floating.apply(read(file), spec));
    }

    private static ResponseEntity<byte[]> docx(byte[] body) {
        return ResponseEntity.ok()
                .contentType(
                        MediaType.parseMediaType(
                                "application/vnd.openxmlformats-officedocument.wordprocessingml.document"))
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"template.docx\"")
                .body(body);
    }

    private static byte[] read(MultipartFile file) {
        if (file == null
                || file.isEmpty()
                || file.getSize() > 32L * 1024 * 1024
                || file.getOriginalFilename() == null
                || !file.getOriginalFilename().toLowerCase(Locale.ROOT).endsWith(".docx"))
            throw new MarkerTemplateValidationException(
                    "Cần file .docx hợp lệ, không vượt quá 32 MB.");
        try {
            return file.getBytes();
        } catch (IOException e) {
            throw new MarkerTemplateValidationException("Không đọc được file tải lên.");
        }
    }
}
