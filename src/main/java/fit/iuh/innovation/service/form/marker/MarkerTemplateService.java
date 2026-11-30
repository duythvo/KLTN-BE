package fit.iuh.innovation.service.form.marker;

import fit.iuh.shared.configuration.StorageProperties;
import fit.iuh.innovation.dto.request.form.MarkerTemplateUploadRequest;
import fit.iuh.innovation.dto.response.form.MarkerTemplateUploadResponse;
import fit.iuh.innovation.dto.response.form.TemplateVersionInfo;
import fit.iuh.innovation.entity.FormTemplate;
import fit.iuh.innovation.entity.TemplateVersion;
import fit.iuh.innovation.entity.enums.TemplateStatus;
import fit.iuh.shared.exception.AppException;
import fit.iuh.shared.exception.ErrorCode;
import fit.iuh.shared.exception.MarkerTemplateValidationException;
import fit.iuh.innovation.repository.form.FormTemplateRepository;
import fit.iuh.innovation.repository.form.TemplateVersionRepository;
import fit.iuh.innovation.repository.innovation.InnovationRoundRepository;
import fit.iuh.shared.service.storage.FileStorageService;
import fit.iuh.shared.util.ServerTiming;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.Resource;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionOperations;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;
import tools.jackson.databind.ObjectMapper;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.security.MessageDigest;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.Executors;

public interface MarkerTemplateService {
    void setSourceResolver(TemplateSourceResolver resolver);
    MarkerTemplateUploadResponse create(MarkerTemplateUploadRequest request, MultipartFile original, MultipartFile compiled);
    MarkerTemplateUploadResponse addVersion(String templateId, MarkerTemplateUploadRequest request, MultipartFile original, MultipartFile compiled);
    MarkerTemplateUploadResponse cloneTemplate(String sourceId,String targetRoundId);
    List<TemplateVersionInfo> listVersions(String templateId);
    String etag(String templateId, String versionId, String kind);
    Resource download(String templateId, String versionId, String kind);
}
