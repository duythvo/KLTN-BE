package fit.iuh.evaluation.template;

import com.fasterxml.jackson.databind.ObjectMapper;
import fit.iuh.evaluation.entity.EmulationDossier;
import fit.iuh.evaluation.entity.PersonalEvaluation;
import fit.iuh.evaluation.entity.enums.EmulationDossierStatus;
import fit.iuh.evaluation.entity.enums.PersonalEvaluationStatus;
import fit.iuh.evaluation.policy.EvaluationAccessPolicy;
import fit.iuh.evaluation.repository.EmulationDossierRepository;
import fit.iuh.evaluation.repository.PersonalEvaluationRepository;
import fit.iuh.innovation.dto.request.form.MarkerFieldSchema;
import fit.iuh.innovation.service.form.marker.MarkerValueValidator;
import fit.iuh.shared.exception.AppException;
import fit.iuh.shared.exception.ErrorCode;
import fit.iuh.shared.exception.MarkerTemplateValidationException;
import fit.iuh.shared.repository.user.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

/**
 * Mẫu bổ sung (deploy_v6): mẫu V3 loại EES:BO_SUNG được TC-HC gắn vào đợt, đối tượng của mẫu quyết định ai điền và ở đâu —
 * Viên chức (trang kê khai, giai đoạn 1), Đơn vị (trang hồ sơ đơn vị, giai đoạn 2).
 * Ô nhập tự sinh từ biến của mẫu; nộp hồ sơ / nhận xét / hồ sơ đơn vị thì mẫu bổ sung bắt buộc phải điền hợp lệ.
 */
public interface SupplementService {
    public record Item(String templateId, String versionId, String name, String audience, List<MarkerFieldSchema> fields,
                       Map<String, Object> values, boolean complete) {}

    public record DossierItems(List<Item> unit, Map<String, List<Item>> persons) {}

    List<Item> items(String periodId, FormSubmission.OwnerType type, String ownerId);
    Item save(String periodId, FormSubmission.OwnerType type, String ownerId, String templateId, Map<String, Object> input);
    /** Nộp: mọi mẫu bổ sung của đối tượng phải điền đủ, hợp lệ. */
    void requireComplete(String periodId, FormSubmission.OwnerType type, String ownerId);
    /** Bộ hồ sơ đơn vị: mẫu bổ sung của đơn vị và của từng người (viên chức). */
    DossierItems byDossier(String dossierId);
}
