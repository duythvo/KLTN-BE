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
    public record GenerateRequest(String versionId,Map<String,Object> values,String missingPolicy,fit.iuh.innovation.dto.request.form.SourceContext context){
        public GenerateRequest(String versionId,Map<String,Object> values,String missingPolicy){this(versionId,values,missingPolicy,null);}
    }
    private final fit.iuh.innovation.service.form.marker.TemplateSourceResolver sources;
    @GetMapping("/source-catalog")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<fit.iuh.innovation.service.form.marker.TemplateSourceResolver.Catalog> catalog(@RequestParam(required=false) String roundId) {
        return ApiResponse.<fit.iuh.innovation.service.form.marker.TemplateSourceResolver.Catalog>builder().result(sources.catalog(roundId)).build();
    }
    @GetMapping("/source-innovations")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<java.util.List<fit.iuh.innovation.service.form.marker.TemplateSourceResolver.Option>> innovations(@RequestParam String roundId,@RequestParam(required=false) String departmentId) {
        return ApiResponse.<java.util.List<fit.iuh.innovation.service.form.marker.TemplateSourceResolver.Option>>builder().result(sources.innovationOptions(roundId,departmentId)).build();
    }
    @PostMapping("/{id}/resolve")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<fit.iuh.innovation.service.form.marker.TemplateSourceResolver.Resolved> resolve(@PathVariable String id,@RequestBody GenerateRequest request) {
        return ApiResponse.<fit.iuh.innovation.service.form.marker.TemplateSourceResolver.Resolved>builder().result(documents.resolve(id,request.versionId(),request.values(),request.context())).build();
    }
    @GetMapping("/{id}/marker-documents/{documentId}/input")
    @PreAuthorize("hasAnyRole('ADMIN','GIANG_VIEN','QUAN_TRI_VIEN_KHOA','TRUONG_KHOA','QUAN_TRI_VIEN_QLKH_HTQT','QUAN_TRI_VIEN_HE_THONG')")
    public ApiResponse<MarkerDocumentService.SavedInput> readInput(@PathVariable String id, @PathVariable String documentId) {
        return ApiResponse.<MarkerDocumentService.SavedInput>builder().result(documents.readInput(id, documentId)).build();
    }
    @PostMapping("/{id}/marker-generate")
    @PreAuthorize("hasAnyRole('ADMIN','GIANG_VIEN','QUAN_TRI_VIEN_KHOA','TRUONG_KHOA','QUAN_TRI_VIEN_QLKH_HTQT','QUAN_TRI_VIEN_HE_THONG')")
    public ApiResponse<DocumentGenerateResponse> generate(@PathVariable String id,@RequestBody GenerateRequest request){
        return ApiResponse.<DocumentGenerateResponse>builder().result(documents.generateForContext(id,request.versionId(),request.values(),request.missingPolicy(),request.context())).build();
    }
    /** Filled document for an on-screen preview while the user is still typing; nothing is stored. */
    @PostMapping("/{id}/marker-preview")
    @PreAuthorize("hasAnyRole('ADMIN','GIANG_VIEN','QUAN_TRI_VIEN_KHOA','TRUONG_KHOA','QUAN_TRI_VIEN_QLKH_HTQT','QUAN_TRI_VIEN_HE_THONG','ADMIN_TCHC','TRUONG_DON_VI','THU_KY')")
    public ResponseEntity<byte[]> preview(@PathVariable String id,@RequestBody GenerateRequest request){
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.wordprocessingml.document"))
                .body(documents.preview(id,request.versionId(),request.values(),request.context()));
    }
}
