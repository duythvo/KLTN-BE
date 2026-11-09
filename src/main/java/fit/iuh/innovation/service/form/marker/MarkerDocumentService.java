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

@Service @RequiredArgsConstructor @Slf4j
public class MarkerDocumentService {
    private final TemplateVersionRepository versions;
    private final GeneratedDocumentRepository documents;
    private final FileStorageService storage;
    private final StorageProperties properties;
    private final ObjectMapper mapper;
    private final DocxFillService fill;
    private final fit.iuh.innovation.service.form.sdt.SdtFillService sdtFill;

    public record SavedInput(String templateId, fit.iuh.innovation.dto.response.form.TemplateVersionInfo version, Map<String,Object> values) {}

    @Transactional(readOnly = true)
    public SavedInput readInput(String templateId, String documentId) {
        var document = documents.findById(documentId).filter(d -> d.getFormTemplate().getId().equals(templateId))
                .orElseThrow(() -> new AppException(ErrorCode.DOCUMENT_NOT_FOUND));
        var actor = SecurityContextHolder.getContext().getAuthentication();
        boolean administrator = actor.getAuthorities().stream().anyMatch(a -> Set.of("ROLE_QUAN_TRI_VIEN_HE_THONG", "ROLE_QUAN_TRI_VIEN_QLKH_HTQT").contains(a.getAuthority()));
        if (!administrator && !actor.getName().equals(document.getGeneratedBy())) throw new AppException(ErrorCode.UNAUTHORIZED);
        if (document.getTemplateVersion() == null || document.getInputValuesJson() == null
                || !TemplateEngines.isCompiled(document.getTemplateVersion()))
            throw new MarkerTemplateValidationException("Tài liệu này chưa có dữ liệu marker được lưu.");
        Map<String,Object> values = mapper.readValue(document.getInputValuesJson(), new tools.jackson.core.type.TypeReference<Map<String,Object>>() {});
        return new SavedInput(templateId, fit.iuh.innovation.dto.response.form.TemplateVersionInfo.from(document.getTemplateVersion()), values);
    }

    private record Rendered(fit.iuh.innovation.entity.TemplateVersion version, byte[] output) {}

    /** Fills the compiled template of a version; nothing is stored. */
    private Rendered render(String templateId,String versionId,Map<String,Object> values,String missingPolicy){
        if(versionId==null||versionId.isBlank())throw new MarkerTemplateValidationException("Cần chọn phiên bản template để tạo tài liệu.");
        if(missingPolicy!=null&&!Set.of("blank","error").contains(missingPolicy))throw new MarkerTemplateValidationException("Chính sách dữ liệu thiếu phải là blank hoặc error.");
        var version=versions.findById(versionId).filter(v->v.getFormTemplate().getId().equals(templateId)).orElseThrow(()->new AppException(ErrorCode.TEMPLATE_VERSION_NOT_FOUND));
        if(!TemplateEngines.isCompiled(version))throw new MarkerTemplateValidationException("Phiên bản này chưa được biên dịch marker.");
        byte[] compiled;
        try(var in=storage.loadAsResource(version.getCompiledFilePath()).getInputStream()){compiled=in.readAllBytes();}
        catch(IOException e){throw new AppException(ErrorCode.TEMPLATE_FILE_UPLOAD_FAILED);}
        if(!sha(compiled).equals(version.getCompiledSha256()))throw new MarkerTemplateValidationException("File biên dịch không khớp hash của phiên bản đã lưu.");
        var fields=Arrays.asList(mapper.readValue(version.getFieldsV2Json(),MarkerFieldSchema[].class));
        byte[] output=TemplateEngines.V3.equals(TemplateEngines.resolve(version))
                ?sdtFill.fill(compiled,fields,values,"error".equals(missingPolicy),true)
                :fill.fill(compiled,fields,values,"error".equals(missingPolicy));
        return new Rendered(version,output);
    }

    /** "Xem trước": the filled document as it would be generated, without saving a generated document. */
    @Transactional(readOnly = true)
    public byte[] preview(String templateId,String versionId,Map<String,Object> values){
        return render(templateId,versionId,values,"blank").output();
    }

    @Transactional
    public GeneratedDocument generate(String templateId,String versionId,Map<String,Object> values,String missingPolicy,Innovation innovation){
        var rendered=render(templateId,versionId,values,missingPolicy);
        var version=rendered.version();
        byte[] output=rendered.output();
        String key=properties.getGeneratedDir()+"/marker/"+UUID.randomUUID()+"/output.docx";
        boolean synchronizedTransaction=TransactionSynchronizationManager.isSynchronizationActive();
        if(synchronizedTransaction)TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization(){@Override public void afterCompletion(int status){if(status!=STATUS_COMMITTED)cleanup(key);}});
        try{
            storage.store(new ByteArrayInputStream(output),"",key);
            var generated=GeneratedDocument.builder().formTemplate(version.getFormTemplate()).templateVersion(version).innovation(innovation)
                    .inputValuesJson(mapper.writeValueAsString(values==null?Map.of():values)).generatedBy(SecurityContextHolder.getContext().getAuthentication().getName())
                    .docxFilePath(key).generatedFileName(version.getFormTemplate().getName().replaceAll("[\\r\\n/\\\\]","_")+".docx")
                    .originalTemplateName(version.getFormTemplate().getOriginalFileName()).fileSize((long)output.length).build();
            return documents.saveAndFlush(generated);
        }catch(RuntimeException e){if(!synchronizedTransaction)cleanup(key);throw e;}
    }
    @Transactional
    public DocumentGenerateResponse generateForTest(String templateId,String versionId,Map<String,Object> values,String missingPolicy){
        var generated=generate(templateId,versionId,values,missingPolicy,null);
        return DocumentGenerateResponse.builder().generatedDocumentId(generated.getId()).templateVersionId(versionId)
                .docxPresignedUrl(storage.getPresignedUrl(generated.getDocxFilePath(),15)).build();
    }
    private static String sha(byte[] data){try{return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(data));}catch(Exception e){throw new IllegalStateException(e);}}
    private void cleanup(String key){try{storage.delete(key);}catch(RuntimeException e){log.warn("Could not clean failed marker output {}",key,e);}}
}
