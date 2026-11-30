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
public interface PeriodTemplateService {
    public record Pinned(String code, String templateId, String versionId, String templateName, Integer versionNumber) {}

    /**
     * Ghim mẫu cho đợt (chỉ đợt nháp): requested = mã chức năng → id mẫu; chức năng không gửi giữ mẫu đã ghim, chưa có thì
     * lấy mẫu đang gắn chung. Mỗi mẫu ghim đúng phiên bản mới nhất lúc ghim.
     */
    List<Pinned> pin(EvaluationPeriod period, Map<String, String> requested);
    List<Pinned> list(String periodId);
    /** Mẫu đợt ghim cho chức năng, theo ngữ cảnh điền mẫu (đợt, hoặc hồ sơ cá nhân / hồ sơ đơn vị thuộc đợt). */
    Optional<TemplateVersion> resolve(String code, SourceContext context);
}
