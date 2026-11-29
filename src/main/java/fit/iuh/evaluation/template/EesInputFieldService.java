package fit.iuh.evaluation.template;

import com.fasterxml.jackson.databind.ObjectMapper;
import fit.iuh.evaluation.controller.EvaluationFormTemplateController;
import fit.iuh.innovation.dto.request.form.MarkerFieldSchema;
import fit.iuh.innovation.dto.request.form.SourceContext;
import fit.iuh.innovation.repository.form.TemplateVersionRepository;
import fit.iuh.shared.exception.MarkerTemplateValidationException;
import fit.iuh.innovation.service.form.marker.MarkerValueValidator;
import fit.iuh.shared.exception.AppException;
import fit.iuh.shared.exception.ErrorCode;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.*;

/**
 * Ô nhập tự sinh (deploy_v6, giống form Mẫu 1/2 bên sáng kiến): biến của mẫu V3 mà hệ thống không có dữ liệu thì người điền
 * nhập trong mục "Thông tin bổ sung". Không thành ô nhập: dữ liệu hệ thống (source), tự tính (compute), ô ký (signer),
 * do bước ký sau điền (fillStep), biến trang của chức năng tự gửi (danh mục: slots / biến mặc định của chức năng) và — chặn
 * cứng — phần nhận xét lãnh đạo / cấp Trường (tên bắt đầu school, leader, bgh).
 */
public interface EesInputFieldService {
    /**
     * Phương án A — form sinh theo mẫu: ô người điền nhập (theo thứ tự trong mẫu), bind = ý nghĩa nghiệp vụ (khoá dữ liệu hệ thống
     * mà ô đó điền, vd. politicalIdeology, strengths) hoặc null nếu là biến mới (lưu vào "Thông tin bổ sung").
     */
    public record FormField(MarkerFieldSchema field, String bind) {}

    List<MarkerFieldSchema> inputFields(String code, String periodId);
    List<FormField> formFields(String code, String periodId);
    boolean requireValidForm(String code, String periodId, java.util.function.Function<FormField, Object> valueOf, String what);
    boolean requireValidForm(String code, String periodId, List<FormField> form, java.util.function.Function<FormField, Object> valueOf, String what);
    List<FormField> leaderFields(String code, String periodId);
    Set<String> askedBinds(String code, String periodId);
    Set<String> requiredBinds(String code, String periodId);
    Set<String> presentBinds(String code, String periodId);
    void requireValid(String code, String periodId, Map<String, Object> values);
}
