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

    /**
     * Saving a version = files first (uploaded in parallel, nothing locked), then one short transaction for the
     * metadata. A failing transaction deletes the files it would have referenced, so a row never points to a
     * missing file. Unit tests build the service by hand: no transaction manager → runs without one.
     */
    private TransactionOperations tx = TransactionOperations.withoutTransaction();

    @Autowired(required = false)
    void setTransactionManager(PlatformTransactionManager manager) { this.tx = new TransactionTemplate(manager); }

    /** Outcome of "Nâng cấp lên v3"; {@code version} is null for a dry run. */
    public record V3UpgradeResponse(String templateId, int convertedMarkers, int fieldCount, List<String> warnings, TemplateVersionInfo version) {}

    public MarkerTemplateUploadResponse create(MarkerTemplateUploadRequest request, MultipartFile original, MultipartFile compiled) {
        return save(null, request, original, compiled, false, List.of());
    }

    public MarkerTemplateUploadResponse addVersion(String templateId, MarkerTemplateUploadRequest request, MultipartFile original, MultipartFile compiled) {
        return save(templateId, request, original, compiled, false, List.of());
    }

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
        var timing = ServerTiming.start();
        boolean v3 = request != null && TemplateEngines.V3.equals(request.engineVersion()) && Integer.valueOf(2).equals(request.schemaVersion());
        boolean v2 = request != null && TemplateEngines.V2.equals(request.engineVersion()) && Integer.valueOf(1).equals(request.schemaVersion());
        if (!v2 && !v3)
            throw new MarkerTemplateValidationException("Yêu cầu engineVersion=v2/schemaVersion=1 hoặc engineVersion=v3/schemaVersion=2.");
        if (request.name() == null || request.name().isBlank() || request.name().length() > 255)
            throw new MarkerTemplateValidationException("Tên template phải có từ 1 đến 255 ký tự.");
        if (request.templateType() != null && request.templateType().length() > 255 || request.targetAudience() != null && request.targetAudience().length() > 255)
            throw new MarkerTemplateValidationException("Loại mẫu hoặc đối tượng áp dụng quá dài.");
        // v3 "Lưu" of an existing template: the untouched original is not sent again, its hash names it
        boolean reuseOriginal = (original == null || original.isEmpty()) && v3 && templateId != null;
        if (reuseOriginal && (request.originalSha256() == null || !request.originalSha256().matches("[0-9a-f]{64}")))
            throw new MarkerTemplateValidationException("Thiếu file gốc của biểu mẫu.");
        byte[] originalBytes = reuseOriginal ? null : read(original);
        byte[] compiledBytes = v3 ? fit.iuh.innovation.service.form.sdt.OoxmlRepair.repair(read(compiled)) : read(compiled);
        timing.mark("read");
        var fields = v3 ? sdtValidator.validate(originalBytes, compiledBytes, request.fields())
                : validator.validate(originalBytes, compiledBytes, request.fields());
        String fieldsJson = mapper.valueToTree(fields).toString();
        String originalHash = reuseOriginal ? request.originalSha256() : hash(originalBytes), compiledHash = hash(compiledBytes);
        timing.mark("validate");
        String user = SecurityContextHolder.getContext().getAuthentication().getName();

        precheck(templateId, upgrading, v3, reuseOriginal ? originalHash : null);
        timing.mark("precheck");

        String directory = storageProperties.getTemplatesDir() + "/marker/" + (templateId == null ? "new" : templateId) + "/" + UUID.randomUUID();
        String newOriginalKey = reuseOriginal ? null : directory + "/original.docx";
        String compiledKey = directory + "/compiled.docx";
        List<String> newKeys = reuseOriginal ? List.of(compiledKey) : List.of(newOriginalKey, compiledKey);
        upload(reuseOriginal ? Map.of(compiledKey, compiledBytes) : Map.of(newOriginalKey, originalBytes, compiledKey, compiledBytes));
        timing.mark("storage");
        String originalName = reuseOriginal ? null : original.getOriginalFilename().replace('\\', '/').replaceAll("^.*/", "");
        try {
            var saved = tx.execute(status -> persist(templateId, request, upgrading, ignoredLegacy, v3, fields, fieldsJson, user,
                    newOriginalKey, originalName, originalHash, compiledKey, compiledHash));
            // inside an outer transaction (v3 upgrade, clone): the files go if that one rolls back later
            if (TransactionSynchronizationManager.isSynchronizationActive()) TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override public void afterCompletion(int status) { if (status != STATUS_COMMITTED) cleanup(newKeys); }
            });
            timing.mark("db");
            log.info("Template {} saved in {}", saved.id(), timing.summary());
            return saved;
        } catch (RuntimeException e) {
            cleanup(newKeys);
            throw e;
        }
    }

    /**
     * Rejections known before any upload (no file is written for them): a v1 template saved without the migration
     * flow, a v3 upgrade of a template already upgraded, a reused original that is not the previous one.
     * Checked again under the row lock in {@link #persist}.
     */
    private void precheck(String templateId, boolean upgrading, boolean v3, String reusedOriginalHash) {
        if (templateId == null) return;
        var latest = versions.findTopByFormTemplateIdOrderByVersionNumberDesc(templateId)
                .orElseThrow(() -> new AppException(ErrorCode.TEMPLATE_VERSION_NOT_FOUND));
        if (!TemplateEngines.isCompiled(latest) && !upgrading) throw new MarkerTemplateValidationException("Nâng cấp template v1 cần quy trình xác nhận migration riêng.");
        if (upgrading && !TemplateEngines.resolve(latest).equals("v1") && !(v3 && TemplateEngines.resolve(latest).equals(TemplateEngines.V2)))
            throw new MarkerTemplateValidationException("Template đã được nâng cấp; hãy tải lại phiên bản mới.");
        if (reusedOriginalHash != null && !reusedOriginalHash.equals(latest.getOriginalSha256()))
            throw new MarkerTemplateValidationException("File gốc đã thay đổi: hãy gửi lại file gốc.");
    }

    /** The files go to storage at the same time (virtual threads: blocking I/O without holding a platform thread). */
    private void upload(Map<String, byte[]> files) {
        try (var pool = Executors.newVirtualThreadPerTaskExecutor()) {
            var jobs = files.entrySet().stream()
                    .map(f -> CompletableFuture.runAsync(() -> storage.store(new ByteArrayInputStream(f.getValue()), "", f.getKey()), pool))
                    .toList();
            CompletableFuture.allOf(jobs.toArray(CompletableFuture[]::new)).join();
        } catch (CompletionException e) {
            cleanup(new ArrayList<>(files.keySet()));
            if (e.getCause() instanceof RuntimeException r) throw r;
            throw new AppException(ErrorCode.TEMPLATE_FILE_UPLOAD_FAILED);
        }
    }

    private MarkerTemplateUploadResponse persist(String templateId, MarkerTemplateUploadRequest request, boolean upgrading, List<String> ignoredLegacy,
                                                 boolean v3, List<fit.iuh.innovation.dto.request.form.MarkerFieldSchema> fields, String fieldsJson, String user,
                                                 String newOriginalKey, String originalName, String originalHash, String compiledKey, String compiledHash) {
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
        // a reused original must be exactly the one of the previous version (checked under the row lock)
        String originalKey = newOriginalKey;
        if (originalKey == null) {
            if (previous == null || previous.getOriginalFilePath() == null || !originalHash.equals(previous.getOriginalSha256()))
                throw new MarkerTemplateValidationException("File gốc đã thay đổi: hãy gửi lại file gốc.");
            originalKey = previous.getOriginalFilePath();
        }
        template.setName(request.name().trim());
        template.setDescription(request.description());
        template.setTemplateType(request.templateType());
        template.setTargetAudience(request.targetAudience());
        if (originalName != null) template.setOriginalFileName(originalName);
        template.setStatus(TemplateStatus.DRAFT);
        template.setUpdatedBy(user);
        template.setTemplateFilePath(compiledKey);
        template = templates.save(template);
        var version = TemplateVersion.builder().formTemplate(template).versionNumber(number).fileKey(compiledKey)
                .engineVersion(v3 ? TemplateEngines.V3 : TemplateEngines.V2).schemaVersion(v3 ? 2 : 1).originalFilePath(originalKey).compiledFilePath(compiledKey)
                .originalSha256(originalHash).compiledSha256(compiledHash).fieldsV2Json(fieldsJson).migrationReportJson(migrationReport).createdBy(user).build();
        if (previous != null) previous.setArchived(true);
        // one flush for the template, the new version and the archived previous one; a failing insert fails the save
        version = versions.saveAndFlush(version);
        return new MarkerTemplateUploadResponse(template.getId(), template.getName(), template.getStatus(), TemplateVersionInfo.from(version));
    }

    @Transactional(readOnly = true)
    public List<TemplateVersionInfo> listVersions(String templateId) {
        if (!templates.existsById(templateId)) throw new AppException(ErrorCode.TEMPLATE_NOT_FOUND);
        return versions.findByFormTemplateIdOrderByVersionNumberDesc(templateId).stream().map(TemplateVersionInfo::from).toList();
    }

    /** Strong ETag of a stored file: its SHA-256 (the v3 compiled file is served repaired, hence its own tag). */
    @Transactional(readOnly = true)
    public String etag(String templateId, String versionId, String kind) {
        var version = versions.findById(versionId).filter(v -> v.getFormTemplate().getId().equals(templateId)).orElse(null);
        if (version == null || !TemplateEngines.isCompiled(version)) return null;
        String sha = switch (kind) {
            case "original" -> version.getOriginalSha256();
            case "compiled" -> version.getCompiledSha256() == null ? null
                    : TemplateEngines.V3.equals(TemplateEngines.resolve(version)) ? version.getCompiledSha256() + "-r" : version.getCompiledSha256();
            default -> null;
        };
        return sha == null ? null : "\"" + sha + "\"";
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
