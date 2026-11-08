package fit.iuh.innovation.controller.form;

import fit.iuh.shared.dto.response.ApiResponse;
import fit.iuh.innovation.dto.response.form.DocumentGenerateResponse;
import fit.iuh.innovation.service.form.marker.MarkerDocumentService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import java.util.Map;

@RestController @RequestMapping("/api/form-templates") @RequiredArgsConstructor
public class MarkerDocumentController {
    private final MarkerDocumentService documents;
    public record GenerateRequest(String versionId,Map<String,Object> values,String missingPolicy){}
    @GetMapping("/{id}/marker-documents/{documentId}/input")
    @PreAuthorize("hasAnyRole('GIANG_VIEN','QUAN_TRI_VIEN_KHOA','TRUONG_KHOA','QUAN_TRI_VIEN_QLKH_HTQT','QUAN_TRI_VIEN_HE_THONG')")
    public ApiResponse<MarkerDocumentService.SavedInput> readInput(@PathVariable String id, @PathVariable String documentId) {
        return ApiResponse.<MarkerDocumentService.SavedInput>builder().result(documents.readInput(id, documentId)).build();
    }
    @PostMapping("/{id}/marker-generate")
    @PreAuthorize("hasAnyRole('GIANG_VIEN','QUAN_TRI_VIEN_KHOA','TRUONG_KHOA','QUAN_TRI_VIEN_QLKH_HTQT','QUAN_TRI_VIEN_HE_THONG')")
    public ApiResponse<DocumentGenerateResponse> generate(@PathVariable String id,@RequestBody GenerateRequest request){
        return ApiResponse.<DocumentGenerateResponse>builder().result(documents.generateForTest(id,request.versionId(),request.values(),request.missingPolicy())).build();
    }
    /** Filled document for an on-screen preview while the user is still typing; nothing is stored. */
    @PostMapping("/{id}/marker-preview")
    @PreAuthorize("hasAnyRole('GIANG_VIEN','QUAN_TRI_VIEN_KHOA','TRUONG_KHOA','QUAN_TRI_VIEN_QLKH_HTQT','QUAN_TRI_VIEN_HE_THONG')")
    public ResponseEntity<byte[]> preview(@PathVariable String id,@RequestBody GenerateRequest request){
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.wordprocessingml.document"))
                .body(documents.preview(id,request.versionId(),request.values()));
    }
}
