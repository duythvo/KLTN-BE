package fit.iuh.evaluation.service;

import fit.iuh.evaluation.dto.PersonalEligibilitySummaryDto;
import fit.iuh.evaluation.engine.dto.EligibilityResult;
import fit.iuh.evaluation.engine.enums.AnnualEvaluationRating;
import fit.iuh.evaluation.entity.PersonalEvaluation;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/**
 * Xét lại danh hiệu cá nhân sau họp đơn vị (PHASE-10 WP2, TBD-STAGE2-01) — một chỗ dùng chung cho vòng bầu CSTĐCS,
 * chỉ tiêu 15% và hồ sơ thi đua. Chạy lại engine CV 882 với **mức đơn vị chốt** (chưa họp thì mức tự xếp loại) và
 * **điểm tháng thật** (tháng 7 đã ban hành thì thay cho "A tạm tính"): người đăng ký CSTĐCS theo nhánh Xuất sắc mà bị
 * đơn vị hạ mức, hoặc có tháng thật dưới A, sẽ không còn đạt.
 */
@Component
@RequiredArgsConstructor
public class MeetingOutcome {

    private static final Set<AnnualEvaluationRating> GOOD = EnumSet.of(
            AnnualEvaluationRating.HOAN_THANH_TOT_NHIEM_VU, AnnualEvaluationRating.HOAN_THANH_XUAT_SAC_NHIEM_VU);

    private final EvaluationEligibilityService eligibility;

    public record Verdict(boolean eligible, List<String> reasons) {}

    /** Mức xếp loại dùng để xét: mức đơn vị chốt, chưa họp thì mức tự xếp loại. */
    public static AnnualEvaluationRating rating(PersonalEvaluation e) {
        return e.getUnitRating() != null ? e.getUnitRating() : e.getSelfRating();
    }

    public static boolean registered(PersonalEvaluation e, String title) {
        return e.getRegisteredTitlesJson() != null && e.getRegisteredTitlesJson().contains(title);
    }

    /** LĐTT: hồ sơ đã duyệt + đăng ký LĐTT + mức Hoàn thành tốt trở lên + engine LĐTT đạt. */
    public Verdict ldtt(PersonalEvaluation e) {
        List<String> reasons = new ArrayList<>();
        if (e.getStatus() == null || !e.getStatus().isApprovedForEmulation()) reasons.add("Hồ sơ chưa được duyệt vào danh sách bình xét");
        if (!registered(e, "TITLE_LDTT_CN")) reasons.add("Không đăng ký Lao động tiên tiến");
        if (!GOOD.contains(rating(e))) reasons.add("Mức xếp loại dưới Hoàn thành tốt nhiệm vụ");
        if (reasons.isEmpty()) reasons.addAll(notEligible(evaluate(e).getLdttResult()));
        return new Verdict(reasons.isEmpty(), reasons);
    }

    /** CSTĐCS: đạt LĐTT + đăng ký CSTĐCS + engine CSTĐCS đạt (Xuất sắc theo mức đơn vị chốt, hoặc có sáng kiến). */
    public Verdict cstdcs(PersonalEvaluation e) {
        Verdict ldtt = ldtt(e);
        List<String> reasons = new ArrayList<>(ldtt.reasons());
        if (!registered(e, "TITLE_CSTDCS")) reasons.add("Không đăng ký Chiến sĩ thi đua cơ sở");
        if (reasons.isEmpty()) reasons.addAll(notEligible(evaluate(e).getCstdcsResult()));
        return new Verdict(reasons.isEmpty(), reasons);
    }

    /**
     * Một lần chạy engine ≈ 11 truy vấn DB; trang họp / hồ sơ đơn vị gọi song song nhiều API cùng xét lại cả khoa
     * (mỗi người 2–3 lần) → 20–25 giây, giao diện hết thời gian chờ. Ghi nhớ theo (người, đợt, mức xếp loại).
     * shortcut: điểm tháng / sáng kiến / kỷ luật vừa đổi có thể trễ tối đa TTL_MS; nếu cần tức thời thì xoá cache khi ban hành.
     */
    private static final long TTL_MS = 30_000;
    private record Cached(long at, PersonalEligibilitySummaryDto value) {}
    private final java.util.concurrent.ConcurrentHashMap<String, Cached> cache = new java.util.concurrent.ConcurrentHashMap<>();

    private PersonalEligibilitySummaryDto evaluate(PersonalEvaluation e) {
        String key = key(e);
        long now = System.currentTimeMillis();
        Cached hit = cache.get(key);
        if (hit != null && now - hit.at() < TTL_MS) return hit.value();
        if (cache.size() > 5_000) cache.clear();
        PersonalEligibilitySummaryDto value = eligibility.evaluatePersonalEligibility(e.getUserId(), e.getPeriod().getId(), rating(e));
        cache.put(key, new Cached(now, value));
        return value;
    }

    /** Nạp trước kết quả xét cho cả danh sách một lượt (trang họp / tổng hợp xét cả khoa) — bỏ qua người đã có trong bộ nhớ đệm. */
    public void warm(java.util.Collection<PersonalEvaluation> evals) {
        long now = System.currentTimeMillis();
        java.util.Map<String, java.util.Map<String, AnnualEvaluationRating>> byPeriod = new java.util.HashMap<>();
        for (PersonalEvaluation e : evals) {
            if (e == null || e.getUserId() == null || e.getPeriod() == null) continue;
            Cached hit = cache.get(key(e));
            if (hit != null && now - hit.at() < TTL_MS) continue;
            byPeriod.computeIfAbsent(e.getPeriod().getId(), p -> new java.util.LinkedHashMap<>()).put(e.getUserId(), rating(e));
        }
        if (cache.size() > 5_000) cache.clear();
        byPeriod.forEach((periodId, ratings) -> eligibility.evaluatePersonalEligibilityMany(periodId, ratings)
                .forEach((userId, value) -> cache.put(userId + "|" + periodId + "|" + ratings.get(userId), new Cached(now, value))));
    }

    private static String key(PersonalEvaluation e) {
        return e.getUserId() + "|" + e.getPeriod().getId() + "|" + rating(e);
    }

    private static List<String> notEligible(EligibilityResult r) {
        if (r == null) return List.of("Không tra cứu được kết quả thẩm định");
        if (r.eligible()) return List.of();
        return !r.failedReasons().isEmpty() ? r.failedReasons() : r.pendingReasons();
    }
}
