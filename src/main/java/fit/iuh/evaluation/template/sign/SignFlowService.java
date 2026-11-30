package fit.iuh.evaluation.template.sign;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import fit.iuh.evaluation.event.NotifyEvent;
import fit.iuh.evaluation.policy.EvaluationAccessPolicy;
import fit.iuh.evaluation.repository.EmulationDossierRepository;
import fit.iuh.innovation.dto.request.form.MarkerFieldSchema;
import fit.iuh.innovation.dto.request.form.SourceContext;
import fit.iuh.innovation.entity.TemplateVersion;
import fit.iuh.innovation.repository.form.TemplateVersionRepository;
import fit.iuh.innovation.service.form.TemplateModuleAccess;
import fit.iuh.innovation.service.form.marker.MarkerDocumentService;
import fit.iuh.innovation.service.form.marker.MarkerValueValidator;
import fit.iuh.innovation.service.form.marker.TemplateSourceResolver;
import fit.iuh.shared.entity.Department;
import fit.iuh.shared.entity.User;
import fit.iuh.shared.exception.AppException;
import fit.iuh.shared.exception.ErrorCode;
import fit.iuh.shared.exception.MarkerTemplateValidationException;
import fit.iuh.shared.repository.department.DepartmentRepository;
import fit.iuh.shared.repository.user.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Luồng ký nhiều bước của biểu mẫu EES. Mẫu khai báo trên mỗi ô chữ ký: ai ký (signer.kind / role) và bước thứ mấy
 * (cùng bước = ký song song). Người lập gửi → bước nhỏ nhất tới lượt → ký hết bước thì sang bước sau → xong là HOÀN TẤT.
 * Người ký trả lại (kèm lý do) thì văn bản về người lập; người lập sửa và gửi lại thành văn bản mới.
 * Ô ký đã có chữ ký từ quy trình (trang gửi kèm) thì bước đó tự hoàn tất.
 */
public interface SignFlowService {
    public record Candidate(String id, String name, String departmentName) {}

    public record PlanStep(int step, String fieldName, String fieldLabel, String signerKind, String role, boolean preSigned, List<Candidate> candidates) {}

    public record PlanRequest(String templateId, Map<String, Object> values, SourceContext context) {}

    /** picks: fieldName → userId cho ô "người gửi chọn" hoặc ô có nhiều người phù hợp. */
    public record CreateRequest(String templateId, String title, Map<String, Object> values, SourceContext context, Map<String, String> picks) {}

    public record StepView(String id, int step, String fieldName, String fieldLabel, String signerKind, String role, String assigneeId,
                           String assigneeName, String status, String signerName, Instant signedAt) {}

    public record RequestView(String id, String title, String templateId, String templateName, String status, Integer currentStep,
                              String createdBy, String createdByName, Instant createdAt, String returnReason, String returnedByName,
                              List<StepView> steps, String myPendingStepId, boolean canCancel,
                              /** ô người ký ở bước đang chờ của tôi phải điền trước khi ký (cột BGH chấm…) và giá trị hiện có */
                              List<MarkerFieldSchema> myFields, Map<String, Object> myValues) {}

    /** Các bước ký của mẫu với người ký tìm được (để người gửi chọn khi có nhiều người / ô "người gửi chọn"). */
    List<PlanStep> plan(PlanRequest r);
    RequestView create(CreateRequest r);
    RequestView sign(String requestId, String stepId);
    /** values: các ô của bước này (fillStep = bước) người ký điền trước khi ký. */
    RequestView sign(String requestId, String stepId, Map<String, Object> filled);
    RequestView giveBack(String requestId, String stepId, String reason);
    RequestView cancel(String requestId);
    List<RequestView> list(String box);
    RequestView get(String id);
    /** File Word hiện tại: nội dung đóng băng + chữ ký, họ tên, ngày ký của các ô đã ký. */
    byte[] document(String id);
}
