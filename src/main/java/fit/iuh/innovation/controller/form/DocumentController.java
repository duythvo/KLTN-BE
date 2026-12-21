package fit.iuh.innovation.controller.form;

import fit.iuh.innovation.dto.request.form.DocumentGenerateRequest;
import fit.iuh.innovation.entity.GeneratedDocument;
import fit.iuh.innovation.service.form.DocumentGenerationService;
import fit.iuh.shared.dto.response.ApiResponse;
import fit.iuh.shared.exception.AppException;
import fit.iuh.shared.exception.ErrorCode;
import fit.iuh.shared.service.storage.FileStorageService;
import fit.iuh.shared.util.DocxPdf;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import lombok.extern.slf4j.Slf4j;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.Resource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

/** REST controller for document generation and download. */
@Slf4j
@RestController
@RequestMapping("/api/documents")
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
@SecurityRequirement(name = "bearer-key")
@Tag(
        name = "Document Generation",
        description = "APIs for filling form templates and downloading documents")
public class DocumentController {

    DocumentGenerationService documentGenerationService;
    FileStorageService fileStorageService;
    fit.iuh.innovation.service.form.marker.MarkerDocumentService markerDocuments;

    /** Submit form data and generate a document. */
    @PostMapping("/generate")
    @PreAuthorize(
            "isAuthenticated()") // mọi người nộp sáng kiến được; quyền sở hữu kiểm tra ở service
    @Operation(summary = "Generate document from form data")
    public ApiResponse<String> generateDocument(
            @RequestBody @Valid DocumentGenerateRequest request) {
        String generatedDocId = documentGenerationService.generateDocument(request);
        return ApiResponse.<String>builder()
                .message("Tạo tài liệu thành công")
                .result(generatedDocId)
                .build();
    }

    /** Files generated for an innovation (Mẫu 1, Mẫu 2…). */
    @GetMapping("/innovation/{innovationId}")
    public ApiResponse<
                    java.util.List<fit.iuh.innovation.dto.response.form.InnovationDocumentResponse>>
            listForInnovation(@PathVariable String innovationId) {
        return ApiResponse
                .<java.util.List<fit.iuh.innovation.dto.response.form.InnovationDocumentResponse>>
                        builder()
                .result(documentGenerationService.listForInnovation(innovationId))
                .build();
    }

    /** Download a generated .docx file. */
    @GetMapping("/{id}/input")
    @Operation(summary = "Read the submitted form values and their saved template version")
    public ApiResponse<fit.iuh.innovation.service.form.marker.MarkerDocumentService.SavedInput>
            readInput(@PathVariable String id) {
        return ApiResponse
                .<fit.iuh.innovation.service.form.marker.MarkerDocumentService.SavedInput>builder()
                .result(documentGenerationService.readInput(id))
                .build();
    }

    @GetMapping("/{id}/download")
    @Operation(summary = "Download generated .docx document")
    public ResponseEntity<Resource> downloadDocument(
            @PathVariable String id,
            @RequestParam(required = false, defaultValue = "docx") String format) {
        GeneratedDocument doc = documentGenerationService.readable(id);

        Resource resource = markerDocuments.currentOutput(doc);

        try {
            if ("pdf".equalsIgnoreCase(format)) {
                try (InputStream is = resource.getInputStream();
                        XWPFDocument document = new XWPFDocument(is);
                        ByteArrayOutputStream out = new ByteArrayOutputStream()) {

                    DocxPdf.convert(document, out);

                    ByteArrayResource pdfResource = new ByteArrayResource(out.toByteArray());
                    String pdfFileName =
                            (doc.getGeneratedFileName() != null
                                            ? doc.getGeneratedFileName()
                                            : "document.docx")
                                    .replaceAll("(?i)\\.docx$", ".pdf");

                    String disposition =
                            ContentDisposition.attachment()
                                    .filename(pdfFileName, StandardCharsets.UTF_8)
                                    .build()
                                    .toString();

                    return ResponseEntity.ok()
                            .contentType(MediaType.APPLICATION_PDF)
                            .header(HttpHeaders.CONTENT_DISPOSITION, disposition)
                            .body(pdfResource);
                }
            }
        } catch (Exception e) {
            log.error("Failed to convert document {} to PDF: {}", id, e.getMessage(), e);
            throw new AppException(ErrorCode.DOCUMENT_GENERATION_FAILED);
        }

        String docxName =
                doc.getGeneratedFileName() != null ? doc.getGeneratedFileName() : "document.docx";
        String disposition =
                ContentDisposition.attachment()
                        .filename(docxName, StandardCharsets.UTF_8)
                        .build()
                        .toString();

        return ResponseEntity.ok()
                .contentType(
                        MediaType.parseMediaType(
                                "application/vnd.openxmlformats-officedocument.wordprocessingml.document"))
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition)
                .body(resource);
    }

    @GetMapping("/{id}/presigned-url")
    @Operation(summary = "Get a 15-minute presigned download URL for a generated document")
    public ApiResponse<String> getPresignedUrl(
            @PathVariable String id, @RequestParam(defaultValue = "docx") String format) {
        GeneratedDocument doc = documentGenerationService.readable(id);
        if (markerDocuments.dynamic(doc)) {
            // Dynamic reports must resolve sources at download time; a storage URL would bypass
            // that step.
            return ApiResponse.<String>builder()
                    .result(
                            "/api/documents/"
                                    + id
                                    + "/download?format="
                                    + ("pdf".equalsIgnoreCase(format) ? "pdf" : "docx"))
                    .build();
        }
        String key = "pdf".equalsIgnoreCase(format) ? doc.getPdfFilePath() : doc.getDocxFilePath();
        if (key == null) throw new AppException(ErrorCode.DOCUMENT_NOT_FOUND);
        return ApiResponse.<String>builder()
                .result(fileStorageService.getPresignedUrl(key, 15))
                .build();
    }
}
