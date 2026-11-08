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
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.Resource;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;
import tools.jackson.databind.ObjectMapper;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.security.MessageDigest;
import java.util.*;

@Service
@RequiredArgsConstructor
@Slf4j
public class MarkerTemplateService {
    private final FormTemplateRepository templates;
    private final TemplateVersionRepository versions;
    private final InnovationRoundRepository rounds;
    private final FileStorageService storage;
    private final StorageProperties storageProperties;
    private final ObjectMapper mapper;
    private final MarkerTemplateValidator validator;
    private final fit.iuh.innovation.repository.form.TemplateFieldRepository legacyFields;
    private final fit.iuh.innovation.service.form.sdt.SdtTemplateValidator sdtValidator;
    private final fit.iuh.innovation.service.form.sdt.MarkerToSdtMigrator v3Migrator;

    /** Outcome of "Nâng cấp lên v3"; {@code version} is null for a dry run. */
    public record V3UpgradeResponse(String templateId, int convertedMarkers, int fieldCount, List<String> warnings, TemplateVersionInfo version) {}

    @Transactional
    public MarkerTemplateUploadResponse create(MarkerTemplateUploadRequest request, MultipartFile original, MultipartFile compiled) {
        return save(null, request, original, compiled, false, List.of());
    }

    @Transactional
    public MarkerTemplateUploadResponse addVersion(String templateId, MarkerTemplateUploadRequest request, MultipartFile original, MultipartFile compiled) {
        return save(templateId, request, original, compiled, false, List.of());
    }

    @Transactional
    public MarkerTemplateUploadResponse upgrade(String templateId, MarkerTemplateUploadRequest request, MultipartFile original, MultipartFile compiled, boolean confirmed, List<String> ignoredLegacy) {
        if (!confirmed) throw new MarkerTemplateValidationException("Cần xác nhận kết quả duyệt trước khi nâng cấp template.");
        return save(templateId, request, original, compiled, true, ignoredLegacy == null ? List.of() : ignoredLegacy);
    }

    /**
     * Engine v2 → v3: markers become Word content controls, the field schema is kept, a new version is stored
     * (the v2 version stays in the history). {@code dryRun} only reports what would change.
     */
    @Transactional
    public V3UpgradeResponse upgradeToV3(String templateId, boolean dryRun) {
        var template = templates.findById(templateId).orElseThrow(() -> new AppException(ErrorCode.TEMPLATE_NOT_FOUND));
        var version = versions.findTopByFormTemplateIdOrderByVersionNumberDesc(templateId).orElseThrow(() -> new AppException(ErrorCode.TEMPLATE_VERSION_NOT_FOUND));
        String engine = TemplateEngines.resolve(version);
        if (TemplateEngines.V3.equals(engine)) throw new MarkerTemplateValidationException("Template đã dùng trình soạn thảo Word v3.");
        if (!TemplateEngines.V2.equals(engine)) throw new MarkerTemplateValidationException("Template v1 chưa có marker: hãy nâng cấp lên v2 trước, hoặc tải file Word gốc lên trang Biểu mẫu Word v3 để quét lại.");
        try (var original = storage.loadAsResource(version.getOriginalFilePath()).getInputStream();
             var compiled = storage.loadAsResource(version.getCompiledFilePath()).getInputStream()) {
            byte[] originalBytes = original.readAllBytes(), compiledBytes = compiled.readAllBytes();
            var fields = Arrays.asList(mapper.readValue(version.getFieldsV2Json(), fit.iuh.innovation.dto.request.form.MarkerFieldSchema[].class));
            var migrated = v3Migrator.migrate(compiledBytes, fields);
            if (dryRun) {
                sdtValidator.validate(originalBytes, migrated.docx(), migrated.fields());
                return new V3UpgradeResponse(templateId, migrated.converted(), fields.size(), migrated.warnings(), null);
            }
            Set<String> names = new HashSet<>(fields.stream().map(fit.iuh.innovation.dto.request.form.MarkerFieldSchema::name).toList());
            List<String> retired = template.getFields().stream().map(f -> f.getFieldKey()).filter(k -> !names.contains(k)).distinct().toList();
            String round = template.getInnovationRound() == null ? null : template.getInnovationRound().getId();
            var request = new MarkerTemplateUploadRequest(template.getName(), template.getDescription(), round, template.getTemplateType(),
                    template.getTargetAudience(), TemplateEngines.V3, 2, migrated.fields());
            String fileName = template.getOriginalFileName() == null ? "template.docx" : template.getOriginalFileName();
            var saved = save(templateId, request, bytesFile(fileName, originalBytes), bytesFile("compiled.docx", migrated.docx()), true, retired);
            return new V3UpgradeResponse(templateId, migrated.converted(), fields.size(), migrated.warnings(), saved.version());
        } catch (IOException e) {
            throw new AppException(ErrorCode.TEMPLATE_FILE_UPLOAD_FAILED);
        }
    }

    @Transactional
    public MarkerTemplateUploadResponse cloneTemplate(String sourceId,String targetRoundId) {
        var source=templates.findById(sourceId).orElseThrow(()->new AppException(ErrorCode.TEMPLATE_NOT_FOUND));
        var version=versions.findTopByFormTemplateIdOrderByVersionNumberDesc(sourceId).orElseThrow(()->new AppException(ErrorCode.TEMPLATE_VERSION_NOT_FOUND));
        if(!TemplateEngines.isCompiled(version))throw new MarkerTemplateValidationException("Chỉ sao chép marker qua API này.");
        String engine=TemplateEngines.resolve(version);
        try(var original=storage.loadAsResource(version.getOriginalFilePath()).getInputStream();var compiled=storage.loadAsResource(version.getCompiledFilePath()).getInputStream()){
            byte[] sourceBytes=original.readAllBytes(),compiledBytes=compiled.readAllBytes();
            if(!hash(sourceBytes).equals(version.getOriginalSha256())||!hash(compiledBytes).equals(version.getCompiledSha256()))throw new MarkerTemplateValidationException("File nguồn không khớp phiên bản đã lưu.");
            String name=source.getName();if(targetRoundId==null||targetRoundId.isBlank()||targetRoundId.equals("library"))name=(name.length()>244?name.substring(0,244):name)+" (Bản sao)";
            var request=new MarkerTemplateUploadRequest(name,source.getDescription(),targetRoundId,source.getTemplateType(),source.getTargetAudience(),engine,version.getSchemaVersion(),Arrays.asList(mapper.readValue(version.getFieldsV2Json(),fit.iuh.innovation.dto.request.form.MarkerFieldSchema[].class)));
            return save(null,request,bytesFile(source.getOriginalFileName(),sourceBytes),bytesFile("compiled.docx",compiledBytes),false,List.of());
        }catch(IOException e){throw new AppException(ErrorCode.TEMPLATE_FILE_UPLOAD_FAILED);}
    }

    private static MultipartFile bytesFile(String name,byte[] data){return new MultipartFile(){
        public String getName(){return "file";}public String getOriginalFilename(){return name;}public String getContentType(){return "application/vnd.openxmlformats-officedocument.wordprocessingml.document";}
        public boolean isEmpty(){return data.length==0;}public long getSize(){return data.length;}public byte[] getBytes(){return data.clone();}public java.io.InputStream getInputStream(){return new ByteArrayInputStream(data);}
        public void transferTo(java.io.File target)throws IOException{java.nio.file.Files.write(target.toPath(),data);}
    };}

    private MarkerTemplateUploadResponse save(String templateId, MarkerTemplateUploadRequest request, MultipartFile original, MultipartFile compiled, boolean upgrading, List<String> ignoredLegacy) {
        boolean v3 = request != null && TemplateEngines.V3.equals(request.engineVersion()) && Integer.valueOf(2).equals(request.schemaVersion());
        boolean v2 = request != null && TemplateEngines.V2.equals(request.engineVersion()) && Integer.valueOf(1).equals(request.schemaVersion());
        if (!v2 && !v3)
            throw new MarkerTemplateValidationException("Yêu cầu engineVersion=v2/schemaVersion=1 hoặc engineVersion=v3/schemaVersion=2.");
        if (request.name() == null || request.name().isBlank() || request.name().length() > 255)
            throw new MarkerTemplateValidationException("Tên template phải có từ 1 đến 255 ký tự.");
        if (request.templateType() != null && request.templateType().length() > 255 || request.targetAudience() != null && request.targetAudience().length() > 255)
            throw new MarkerTemplateValidationException("Loại mẫu hoặc đối tượng áp dụng quá dài.");
        byte[] originalBytes = read(original);
        byte[] compiledBytes = v3 ? fit.iuh.innovation.service.form.sdt.OoxmlRepair.repair(read(compiled)) : read(compiled);
        var fields = v3 ? sdtValidator.validate(originalBytes, compiledBytes, request.fields())
                : validator.validate(originalBytes, compiledBytes, request.fields());
        var fieldsJson = mapper.valueToTree(fields);
        String user = SecurityContextHolder.getContext().getAuthentication().getName();
        FormTemplate template;
        TemplateVersion previous = null;
        String migrationReport = null;
        int number;
        String roundId = request.innovationRoundId();
        if (templateId == null) {
            var round = roundId == null || roundId.isBlank() || roundId.equals("library") ? null
                    : rounds.findById(roundId).orElseThrow(() -> new AppException(ErrorCode.INNOVATION_ROUND_NOT_FOUND));
            template = FormTemplate.builder().innovationRound(round).isLibraryTemplate(round == null).createdBy(user).build();
            number = 1;
        } else {
            template = templates.findForMarkerUpdate(templateId).orElseThrow(() -> new AppException(ErrorCode.TEMPLATE_NOT_FOUND));
            var latest = versions.findTopByFormTemplateIdOrderByVersionNumberDesc(templateId)
                    .orElseThrow(() -> new AppException(ErrorCode.TEMPLATE_VERSION_NOT_FOUND));
            previous = latest;
            if (!TemplateEngines.isCompiled(latest) && !upgrading) throw new MarkerTemplateValidationException("Nâng cấp template v1 cần quy trình xác nhận migration riêng.");
            if (upgrading) {
                boolean fromV2ToV3 = v3 && TemplateEngines.resolve(latest).equals(TemplateEngines.V2);
                if (!TemplateEngines.resolve(latest).equals("v1") && !fromV2ToV3) throw new MarkerTemplateValidationException("Template đã được nâng cấp; hãy tải lại phiên bản mới.");
                Set<String> oldNames = new LinkedHashSet<>();
                template.getFields().forEach(f -> oldNames.add(f.getFieldKey()));
                legacyFields.findByTemplateVersionIdOrderByParagraphIndexAscRunIndexAscStartOffsetAsc(latest.getId()).forEach(f -> oldNames.add(f.getFieldKey()));
                Set<String> newNames = new HashSet<>(fields.stream().map(f -> f.name()).toList());
                Set<String> missing = new LinkedHashSet<>(oldNames); missing.removeAll(newNames); missing.removeAll(ignoredLegacy);
                if (!missing.isEmpty()) throw new MarkerTemplateValidationException("Các biến cũ chưa được giữ lại hoặc xác nhận bỏ qua: " + String.join(", ", missing));
                migrationReport = mapper.writeValueAsString(Map.of("sourceVersionId", latest.getId(), "preservedNames", oldNames.stream().filter(newNames::contains).toList(), "ignoredNames", ignoredLegacy));
            }
            String currentRound = template.getInnovationRound() == null ? "library" : template.getInnovationRound().getId();
            String requestedRound = roundId == null || roundId.isBlank() ? "library" : roundId;
            if (!currentRound.equals(requestedRound)) throw new MarkerTemplateValidationException("Không thể đổi đợt qua API lưu phiên bản.");
            number = latest.getVersionNumber() + 1;
        }
        template.setName(request.name().trim());
        template.setDescription(request.description());
        template.setTemplateType(request.templateType());
        template.setTargetAudience(request.targetAudience());
        template.setOriginalFileName(original.getOriginalFilename().replace('\\', '/').replaceAll("^.*/", ""));
        template.setStatus(TemplateStatus.DRAFT);
        template.setUpdatedBy(user);
        template = templates.save(template);
        String directory = storageProperties.getTemplatesDir() + "/marker/" + template.getId() + "/" + UUID.randomUUID();
        String originalKey = directory + "/original.docx";
        String compiledKey = directory + "/compiled.docx";
        List<String> newKeys = List.of(originalKey, compiledKey);
        boolean synchronizedTransaction = TransactionSynchronizationManager.isSynchronizationActive();
        if (synchronizedTransaction) TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override public void afterCompletion(int status) { if (status != STATUS_COMMITTED) cleanup(newKeys); }
        });
        try {
            storage.store(new ByteArrayInputStream(originalBytes), "", originalKey);
            storage.store(new ByteArrayInputStream(compiledBytes), "", compiledKey);
            var version = TemplateVersion.builder().formTemplate(template).versionNumber(number).fileKey(compiledKey)
                    .engineVersion(v3 ? TemplateEngines.V3 : TemplateEngines.V2).schemaVersion(v3 ? 2 : 1).originalFilePath(originalKey).compiledFilePath(compiledKey)
                    .originalSha256(hash(originalBytes)).compiledSha256(hash(compiledBytes)).fieldsV2Json(fieldsJson.toString()).migrationReportJson(migrationReport).createdBy(user).build();
            version = versions.saveAndFlush(version); // A failing insert must not leave a successful response.
            if (previous != null) { previous.setArchived(true); versions.save(previous); }
            template.setTemplateFilePath(compiledKey);
            templates.saveAndFlush(template);
            return new MarkerTemplateUploadResponse(template.getId(), template.getName(), template.getStatus(), TemplateVersionInfo.from(version));
        } catch (RuntimeException e) {
            if (!synchronizedTransaction) cleanup(newKeys);
            throw e;
        }
    }

    @Transactional(readOnly = true)
    public List<TemplateVersionInfo> listVersions(String templateId) {
        if (!templates.existsById(templateId)) throw new AppException(ErrorCode.TEMPLATE_NOT_FOUND);
        return versions.findByFormTemplateIdOrderByVersionNumberDesc(templateId).stream().map(TemplateVersionInfo::from).toList();
    }

    @Transactional(readOnly = true)
    public Resource download(String templateId, String versionId, String kind) {
        var version = versions.findById(versionId).filter(v -> v.getFormTemplate().getId().equals(templateId))
                .orElseThrow(() -> new AppException(ErrorCode.TEMPLATE_VERSION_NOT_FOUND));
        if (!TemplateEngines.isCompiled(version)) {
            if (kind.equals("legacy")) return storage.loadAsResource(version.getFileKey());
            throw new MarkerTemplateValidationException("Phiên bản v1 không có cặp file gốc/biên dịch được xác minh. Dùng bản legacy để tra cứu.");
        }
        String key = switch (kind) {
            case "original" -> version.getOriginalFilePath();
            case "compiled" -> version.getCompiledFilePath();
            default -> throw new MarkerTemplateValidationException("Chỉ tải được original hoặc compiled.");
        };
        if (key == null || key.isBlank()) throw new MarkerTemplateValidationException("Phiên bản thiếu file " + kind);
        if (kind.equals("compiled") && TemplateEngines.V3.equals(TemplateEngines.resolve(version))) {
            // v3 templates saved before OoxmlRepair existed: hand out a file Word can open
            try (var in = storage.loadAsResource(key).getInputStream()) {
                return new org.springframework.core.io.ByteArrayResource(fit.iuh.innovation.service.form.sdt.OoxmlRepair.repair(in.readAllBytes()));
            } catch (IOException e) {
                throw new AppException(ErrorCode.TEMPLATE_FILE_UPLOAD_FAILED);
            }
        }
        return storage.loadAsResource(key);
    }

    private byte[] read(MultipartFile file) {
        if (file == null || file.isEmpty() || file.getSize() > 32 * 1024 * 1024 || file.getOriginalFilename() == null
                || !file.getOriginalFilename().toLowerCase(Locale.ROOT).endsWith(".docx")) throw new MarkerTemplateValidationException("Cần file .docx hợp lệ, không vượt quá 32 MB.");
        try { return file.getBytes(); }
        catch (java.io.IOException e) { throw new AppException(ErrorCode.TEMPLATE_FILE_UPLOAD_FAILED); }
    }
    private static String hash(byte[] bytes) {
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes)); }
        catch (java.security.NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
    }
    private void cleanup(List<String> keys) {
        for (var key : keys) try { storage.delete(key); }
        catch (RuntimeException e) { log.warn("Could not clean failed marker upload {}", key, e); }
    }
}
