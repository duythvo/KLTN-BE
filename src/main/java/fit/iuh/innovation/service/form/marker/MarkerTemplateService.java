package fit.iuh.innovation.service.form.marker;

import fit.iuh.innovation.dto.request.form.MarkerTemplateUploadRequest;
import fit.iuh.innovation.dto.response.form.MarkerTemplateUploadResponse;
import fit.iuh.innovation.dto.response.form.TemplateVersionInfo;
import java.util.*;
import org.springframework.core.io.Resource;
import org.springframework.web.multipart.MultipartFile;

public interface MarkerTemplateService {
    void setSourceResolver(TemplateSourceResolver resolver);

    MarkerTemplateUploadResponse create(
            MarkerTemplateUploadRequest request, MultipartFile original, MultipartFile compiled);

    MarkerTemplateUploadResponse addVersion(
            String templateId,
            MarkerTemplateUploadRequest request,
            MultipartFile original,
            MultipartFile compiled);

    MarkerTemplateUploadResponse cloneTemplate(String sourceId, String targetRoundId);

    List<TemplateVersionInfo> listVersions(String templateId);

    String etag(String templateId, String versionId, String kind);

    Resource download(String templateId, String versionId, String kind);
}
