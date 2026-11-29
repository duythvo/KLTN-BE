package fit.iuh.innovation.service.form.marker;

import fit.iuh.shared.configuration.StorageProperties;
import fit.iuh.innovation.dto.request.form.MarkerFieldSchema;
import fit.iuh.innovation.dto.response.form.DocumentGenerateResponse;
import fit.iuh.innovation.entity.*;
import fit.iuh.shared.exception.*;
import fit.iuh.innovation.repository.form.*;
import fit.iuh.shared.service.storage.FileStorageService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.*;
import tools.jackson.databind.ObjectMapper;
import java.io.*;
import java.security.MessageDigest;
import java.util.*;

public interface MarkerDocumentService {
    public record SavedInput(String templateId, fit.iuh.innovation.dto.response.form.TemplateVersionInfo version, Map<String,Object> values, fit.iuh.innovation.dto.request.form.SourceContext context, java.util.List<TemplateSourceResolver.Issue> warnings) {
        public SavedInput(String templateId,fit.iuh.innovation.dto.response.form.TemplateVersionInfo version,Map<String,Object> values) {this(templateId,version,values,null,List.of());}
    }

    void setSourceResolver(TemplateSourceResolver resolver);
    SavedInput readInput(String templateId, String documentId);
    SavedInput savedInputOf(GeneratedDocument document);
    byte[] previewFrozen(String templateId,String versionId,Map<String,Object> values);
    byte[] preview(String templateId,String versionId,Map<String,Object> values);
    GeneratedDocument generate(String templateId,String versionId,Map<String,Object> values,String missingPolicy,Innovation innovation);
    GeneratedDocument generate(String templateId,String versionId,Map<String,Object> values,String missingPolicy,Innovation innovation,fit.iuh.innovation.dto.request.form.SourceContext context);
    DocumentGenerateResponse generateForTest(String templateId,String versionId,Map<String,Object> values,String missingPolicy);
    byte[] preview(String templateId,String versionId,Map<String,Object> values,fit.iuh.innovation.dto.request.form.SourceContext context);
    fit.iuh.innovation.dto.request.form.SourceContext contextOf(GeneratedDocument document);
    boolean dynamic(GeneratedDocument document);
    org.springframework.core.io.Resource currentOutput(GeneratedDocument document);
    TemplateSourceResolver.Resolved resolve(String templateId,String versionId,Map<String,Object> values,fit.iuh.innovation.dto.request.form.SourceContext context);
    DocumentGenerateResponse generateForContext(String templateId,String versionId,Map<String,Object> values,String missingPolicy,fit.iuh.innovation.dto.request.form.SourceContext context);
}
