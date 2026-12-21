package fit.iuh.innovation.service.innovation;

import fit.iuh.innovation.entity.Council;
import fit.iuh.innovation.entity.CouncilInnovation;
import fit.iuh.innovation.entity.Innovation;
import fit.iuh.innovation.entity.RecognitionDecision;
import fit.iuh.innovation.entity.enums.CouncilStatus;
import fit.iuh.innovation.entity.enums.InnovationStatus;
import fit.iuh.innovation.entity.enums.ReviewCouncilLevelEnum;
import fit.iuh.innovation.repository.council.CouncilInnovationRepository;
import fit.iuh.innovation.repository.innovation.InnovationRepository;
import fit.iuh.shared.exception.AppException;
import fit.iuh.shared.exception.ErrorCode;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Các mốc của hồ sơ theo giai đoạn (mục 13): Nộp → Xếp vào hội đồng → Kết luận Khoa / Trường → Công
 * nhận. Phiếu chấm, yêu cầu chấm lại và chữ ký vẫn lấy ở các API riêng; ở đây chỉ các mốc chuyển
 * giai đoạn.
 */
@Service
@RequiredArgsConstructor
public class InnovationHistoryService {
    private static final Set<InnovationStatus> PASSED_KHOA =
            EnumSet.of(
                    InnovationStatus.KHOA_APPROVED,
                    InnovationStatus.PENDING_TRUONG_REVIEW,
                    InnovationStatus.TRUONG_APPROVED,
                    InnovationStatus.TRUONG_REJECTED,
                    InnovationStatus.FINAL_APPROVED);
    private static final Set<InnovationStatus> PASSED_TRUONG =
            EnumSet.of(InnovationStatus.TRUONG_APPROVED, InnovationStatus.FINAL_APPROVED);

    private final InnovationRepository innovations;
    private final CouncilInnovationRepository councilInnovations;
    private final InnovationService innovationService;

    /** step: draft | khoa | truong | done — khớp các bước ở FE (innovationSteps.ts). */
    public record HistoryEvent(
            String step, String label, Date at, String actor, String note, String tone) {}

    /** Các mốc của một sáng kiến theo thời gian (kiểm tra quyền xem). */
    @Transactional(readOnly = true)
    public List<HistoryEvent> history(String innovationId) {
        innovationService.getInnovationById(innovationId); // cùng luật quyền xem với trang chi tiết
        Innovation i =
                innovations
                        .findById(innovationId)
                        .orElseThrow(() -> new AppException(ErrorCode.INNOVATION_NOT_FOUND));
        return build(i, councilInnovations.findByInnovation_Id(innovationId));
    }

    static List<HistoryEvent> build(Innovation i, List<CouncilInnovation> links) {
        List<HistoryEvent> out = new ArrayList<>();
        if (i.getSubmittedAt() != null)
            out.add(
                    new HistoryEvent(
                            "draft",
                            "Nộp sáng kiến",
                            i.getSubmittedAt(),
                            null,
                            i.isLateSubmitted() ? "Nộp trễ" : null,
                            "success"));
        for (CouncilInnovation link : links) {
            Council c = link.getCouncil();
            if (c == null || c.getStatus() == CouncilStatus.CANCELLED) continue;
            boolean khoa = c.getReviewCouncilLevelEnum() == ReviewCouncilLevelEnum.KHOA;
            String step = khoa ? "khoa" : "truong";
            if (link.getAssignedAt() != null)
                out.add(
                        new HistoryEvent(
                                step,
                                "Xếp vào " + (khoa ? "Hội đồng Khoa" : "Hội đồng Trường"),
                                link.getAssignedAt(),
                                null,
                                i.isScore() ? c.getName() : c.getName() + " · chỉ theo dõi",
                                "default"));
            // bài không chấm điểm: hội đồng không kết luận
            // (Khoa duyệt thẳng — mốc "Khoa duyệt" bên dưới)
            if (i.isScore() && c.getStatus() == CouncilStatus.COMPLETED) {
                // giờ kết luận = phiếu chấm cuối cùng của bài trong hội đồng này; "cập nhật lần
                // cuối" của hội đồng có thể
                // đổi sau khi đã kết thúc (dời lịch…)
                // làm mốc kết luận nhảy ra sau các mốc của cấp sau
                Date at = lastScoreAt(i, c);
                if (at == null) at = c.getUpdatedAt() != null ? c.getUpdatedAt() : c.getFinishAt();
                if (at == null) continue;
                boolean passed = (khoa ? PASSED_KHOA : PASSED_TRUONG).contains(i.getStatus());
                boolean rejected =
                        khoa
                                ? i.getStatus() == InnovationStatus.KHOA_REJECTED
                                : i.getStatus() == InnovationStatus.TRUONG_REJECTED;
                if (!passed && !rejected)
                    continue; // hội đồng xong nhưng bài chưa có kết luận ở cấp này
                out.add(
                        new HistoryEvent(
                                step,
                                (khoa ? "Hội đồng Khoa" : "Hội đồng Trường")
                                        + (passed ? " thông qua" : " không thông qua"),
                                at,
                                null,
                                null,
                                passed ? "success" : "danger"));
            }
        }
        if (!i.isScore()
                && i.getKhoaDecidedAt() != null
                && (PASSED_KHOA.contains(i.getStatus())
                        || i.getStatus() == InnovationStatus.KHOA_REJECTED)) {
            boolean ok = i.getStatus() != InnovationStatus.KHOA_REJECTED;
            out.add(
                    new HistoryEvent(
                            "khoa",
                            ok ? "Khoa duyệt" : "Khoa không duyệt",
                            i.getKhoaDecidedAt(),
                            i.getKhoaDecidedBy(),
                            "Sáng kiến không chấm điểm",
                            ok ? "success" : "danger"));
        }
        RecognitionDecision d = i.getRecognitionDecision();
        if (d != null) {
            Date at =
                    d.getCreatedAt() != null
                            ? d.getCreatedAt()
                            : Date.from(
                                    d.getIssuedDate()
                                            .atStartOfDay(ZoneId.systemDefault())
                                            .toInstant());
            String note =
                    "Quyết định số "
                            + d.getDecisionNumber()
                            + (d.getIssuedDate() == null
                                    ? ""
                                    : " ngày "
                                            + d.getIssuedDate()
                                                    .format(
                                                            DateTimeFormatter.ofPattern(
                                                                    "dd/MM/yyyy")));
            out.add(new HistoryEvent("done", "Được công nhận", at, null, note, "success"));
        }
        out.sort(Comparator.comparing(HistoryEvent::at));
        return out;
    }

    private static Date lastScoreAt(Innovation i, Council c) {
        if (i.getReviewScores() == null) return null;
        return i.getReviewScores().stream()
                .filter(
                        s ->
                                s.getCouncilMember() != null
                                        && s.getCouncilMember().getCouncil() != null
                                        && Objects.equals(
                                                s.getCouncilMember().getCouncil().getId(),
                                                c.getId()))
                .map(s -> s.getUpdatedAt() != null ? s.getUpdatedAt() : s.getCreatedAt())
                .filter(Objects::nonNull)
                .max(Comparator.naturalOrder())
                .orElse(null);
    }
}
