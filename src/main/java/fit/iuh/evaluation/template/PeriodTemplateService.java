package fit.iuh.evaluation.template;

import fit.iuh.evaluation.entity.EvaluationPeriod;
import fit.iuh.evaluation.entity.enums.PeriodStatus;
import fit.iuh.innovation.dto.request.form.SourceContext;
import fit.iuh.innovation.entity.TemplateVersion;
import fit.iuh.innovation.repository.form.TemplateVersionRepository;
import fit.iuh.innovation.service.form.TemplateModuleAccess;
import fit.iuh.shared.exception.AppException;
import fit.iuh.shared.exception.ErrorCode;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

/**
 * Biểu mẫu theo đợt (deploy_v6): khi tạo đợt, mỗi chức năng ghim một phiên bản mẫu V3 (mặc định = mẫu đang gắn chung).
 * Trình soạn V3 tạo phiên bản mới mỗi lần lưu, nên sửa mẫu ở thư viện không đổi mẫu của đợt đã ghim. Đợt đã phát hành: khoá.
 */
@Service
@RequiredArgsConstructor
public class PeriodTemplateService {

    /** Chức năng gắn được vào đợt; không còn cấp Trường thì bỏ QĐ khen thưởng và Biên bản HĐ trường. Bình xét online: không còn Biên bản họp đơn vị (Mẫu 2). */
    public static List<String> codes() {
        return List.of("MAU_01", "MAU_06_CSTDCS", "MAU_1_TO_TRINH", "MAU_4_TAP_THE_LDTT", "MAU_5_TAP_THE_LDXS", "MAU_07_DON_VI");
    }

    public record Pinned(String code, String templateId, String versionId, String templateName, Integer versionNumber) {}

    private final PeriodTemplateRepository repository;
    private final FormSubmissionRepository submissions;
    private final TemplateVersionRepository versions;
    private final fit.iuh.evaluation.repository.PersonalEvaluationRepository evaluations;
    private final fit.iuh.evaluation.repository.EmulationDossierRepository dossiers;

    /**
     * Ghim mẫu cho đợt (chỉ đợt nháp): requested = mã chức năng → id mẫu; chức năng không gửi giữ mẫu đã ghim, chưa có thì
     * lấy mẫu đang gắn chung. Mỗi mẫu ghim đúng phiên bản mới nhất lúc ghim.
     */
    @Transactional
    public List<Pinned> pin(EvaluationPeriod period, Map<String, String> requested) {
        if (period.getStatus() != null && period.getStatus() != PeriodStatus.DRAFT)
            throw new AppException(ErrorCode.INVALID_REQUEST, "Đợt đã phát hành — không đổi biểu mẫu được.");
        Map<String, String> want = requested == null ? Map.of() : requested;
        // mỗi giai đoạn phải đủ mẫu bắt buộc: mẫu ghim đúng là mẫu người tạo đợt chọn (không tự lấy mẫu "Đang dùng")
        List<String> missing = new ArrayList<>();
        for (String code : codes()) {
            var current = repository.findByPeriodIdAndFormCode(period.getId(), code).orElse(null);
            String templateId = want.get(code);
            if (templateId == null || templateId.isBlank()) {
                if (current == null || current.getVersion() == null) missing.add(code);
                continue;
            }
            var version = versions.findTopByFormTemplateIdOrderByVersionNumberDesc(templateId)
                    .orElseThrow(() -> new AppException(ErrorCode.INVALID_REQUEST, "Mẫu đã chọn cho " + code + " không tồn tại."));
            String type = version.getFormTemplate().getTemplateType();
            if (!"v3".equals(version.getEngineVersion()) || !TemplateModuleAccess.isEes(type))
                throw new AppException(ErrorCode.INVALID_REQUEST, "Chỉ chọn được mẫu V3 thuộc đánh giá viên chức cho " + code + ".");
            if (!(TemplateModuleAccess.EES_PREFIX + code).equalsIgnoreCase(type))
                throw new AppException(ErrorCode.INVALID_REQUEST, "Mẫu \"" + version.getFormTemplate().getName() + "\" là loại " + type
                        + ", không dùng cho " + code + ".");
            PeriodTemplate row = current != null ? current : PeriodTemplate.builder().periodId(period.getId()).formCode(code).build();
            setVersion(row, version);
            repository.save(row);
        }
        if (!missing.isEmpty())
            throw new AppException(ErrorCode.INVALID_REQUEST, "Chưa chọn đủ mẫu bắt buộc cho các giai đoạn: " + String.join(", ", missing) + ".");
        // sửa đợt nháp: mẫu bổ sung đã gỡ khỏi danh sách chọn thì bỏ khỏi đợt
        if (requested != null)
            repository.findByPeriodId(period.getId()).stream()
                    .filter(r -> r.getFormCode().startsWith(SupplementService.CODE_PREFIX) && !want.containsKey(r.getFormCode()))
                    .forEach(row -> {
                        requireNoSubmissions(row);
                        repository.delete(row);
                    });
        // Mẫu bổ sung: khoá "BO_SUNG:<id mẫu>" → id mẫu (loại EES:BO_SUNG, đối tượng chọn khi tạo mẫu)
        for (var e : want.entrySet()) {
            if (!e.getKey().startsWith(SupplementService.CODE_PREFIX) || e.getValue() == null || e.getValue().isBlank()) continue;
            var version = versions.findTopByFormTemplateIdOrderByVersionNumberDesc(e.getValue())
                    .orElseThrow(() -> new AppException(ErrorCode.INVALID_REQUEST, "Mẫu bổ sung đã chọn không tồn tại."));
            if (!"v3".equals(version.getEngineVersion()) || !SupplementService.TYPE.equalsIgnoreCase(version.getFormTemplate().getTemplateType()))
                throw new AppException(ErrorCode.INVALID_REQUEST, "\"" + version.getFormTemplate().getName() + "\" không phải mẫu bổ sung V3.");
            if (SupplementService.ownerOf(version.getFormTemplate().getTargetAudience()) == null)
                throw new AppException(ErrorCode.INVALID_REQUEST, "Mẫu bổ sung \"" + version.getFormTemplate().getName()
                        + "\" phải có đối tượng Viên chức hoặc Đơn vị.");
            String code = SupplementService.CODE_PREFIX + e.getValue();
            PeriodTemplate row = repository.findByPeriodIdAndFormCode(period.getId(), code)
                    .orElseGet(() -> PeriodTemplate.builder().periodId(period.getId()).formCode(code).build());
            setVersion(row, version);
            repository.save(row);
        }
        return list(period.getId());
    }

    private void setVersion(PeriodTemplate row, TemplateVersion version) {
        if (row.getVersion() != null && !row.getVersion().getId().equals(version.getId())) {
            requireNoSubmissions(row);
        }
        row.setVersion(version);
    }

    private void requireNoSubmissions(PeriodTemplate row) {
        if (submissions.existsByFormId(row.getId()))
            throw new AppException(ErrorCode.INVALID_REQUEST, "Biểu mẫu đã có dữ liệu — không thể gỡ hoặc đổi phiên bản.");
    }

    @Transactional(readOnly = true)
    public List<Pinned> list(String periodId) {
        List<Pinned> out = new ArrayList<>();
        for (PeriodTemplate t : repository.findByPeriodId(periodId)) {
            var v = t.getVersion();
            if (v == null) continue;
            out.add(new Pinned(t.getFormCode(), v.getFormTemplate().getId(), v.getId(),
                    v.getFormTemplate().getName(), v.getVersionNumber()));
        }
        out.sort(Comparator.comparingInt(p -> codes().contains(p.code()) ? codes().indexOf(p.code()) : Integer.MAX_VALUE));
        return out;
    }

    /** Mẫu đợt ghim cho chức năng, theo ngữ cảnh điền mẫu (đợt, hoặc hồ sơ cá nhân / hồ sơ đơn vị thuộc đợt). */
    @Transactional(readOnly = true)
    public Optional<TemplateVersion> resolve(String code, SourceContext context) {
        String periodId = periodOf(context);
        if (periodId == null) return Optional.empty();
        // lần chốt bộ hồ sơ: mỗi chức năng chỉ hỏi một lần
        return fit.iuh.evaluation.archive.SnapshotMemo.get(List.of("pin", periodId, code),
                () -> repository.findByPeriodIdAndFormCode(periodId, code).map(PeriodTemplate::getVersion));
    }

    private String periodOf(SourceContext c) {
        if (c == null) return null;
        if (c.periodId() != null && !c.periodId().isBlank()) return c.periodId();
        if (c.evaluationId() != null && !c.evaluationId().isBlank())
            return evaluations.findById(c.evaluationId()).map(e -> e.getPeriod().getId()).orElse(null);
        if (c.dossierId() != null && !c.dossierId().isBlank())
            return dossiers.findById(c.dossierId()).map(d -> d.getPeriod().getId()).orElse(null);
        return null;
    }
}
