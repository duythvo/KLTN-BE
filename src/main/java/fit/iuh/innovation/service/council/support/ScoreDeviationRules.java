package fit.iuh.innovation.service.council.support;

import fit.iuh.innovation.entity.ScoringCriteria;
import fit.iuh.innovation.entity.SubCriteria;
import java.util.*;
import tools.jackson.databind.JsonNode;

/**
 * Phát hiện phiếu chấm lệch của một sáng kiến trong một hội đồng.
 *
 * <p>Mỗi phiếu j được so với <b>trung vị</b> phiếu của cả hội đồng cho sáng kiến đó: {@code d_j =
 * x_j − median(x)}. Trung vị bền với ngoại lệ — một người chấm quá tay không kéo lệch mốc so sánh
 * (khác với trung bình), nên chỉ phiếu ngoại lệ bị đánh dấu, các phiếu đồng thuận thì không. Phiếu
 * bị đánh dấu lệch khi:
 *
 * <ul>
 *   <li>{@code |d_j| ≥ ngưỡng tổng} (QLKH đặt trong bộ quy tắc, mặc định 15/100), hoặc
 *   <li>có tiêu chí c mà {@code |c_j − median_c| ≥ ngưỡng % × điểm tối đa của c} (mặc định 40%).
 * </ul>
 *
 * Kèm thông tin (không tự đánh dấu): phiếu có làm lật kết quả Đạt/Không đạt không — bỏ phiếu j ra
 * thì trung bình đổi phía so với ngưỡng đạt. Cần ít nhất 2 phiếu; với đúng 2 phiếu không có đa số
 * để so, nên mỗi phiếu được so trực tiếp với phiếu kia: lệch nhau quá ngưỡng thì cả hai bị đánh
 * dấu.
 */
public final class ScoreDeviationRules {
    private ScoreDeviationRules() {}

    /** Một phiếu: tổng điểm và điểm từng tiêu chí cha (id tiêu chí → điểm). */
    public record Sheet(String id, int total, Map<String, Integer> criteria) {}

    /** Định nghĩa tối thiểu của tiêu chí cha để so lệch. */
    public record Criterion(String id, String name, int maxScore) {}

    /**
     * Một tiêu chí lệch quá ngưỡng trong phiếu: điểm của phiếu, trung vị so sánh và độ lệch ({@code
     * gap = score − median}).
     */
    public record CriterionGap(
            String criterionId, String name, int score, double median, double gap, int maxScore) {}

    /**
     * Kết quả phân tích một phiếu.
     *
     * @param sheetId id phiếu chấm
     * @param flagged phiếu bị đánh dấu lệch (lệch tổng hoặc có tiêu chí lệch)
     * @param deviation độ lệch tổng điểm so với mốc (có dấu)
     * @param median mốc so sánh tổng điểm (trung vị, hoặc điểm phiếu còn lại khi chỉ có 2 phiếu)
     * @param criteria các tiêu chí lệch quá ngưỡng
     * @param flipsResult bỏ phiếu này ra thì kết quả Đạt/Không đạt bị đảo (chỉ để thông tin)
     */
    public record Finding(
            String sheetId,
            boolean flagged,
            double deviation,
            double median,
            List<CriterionGap> criteria,
            boolean flipsResult) {}

    /**
     * Phân tích toàn bộ phiếu của một sáng kiến trong hội đồng (quy tắc ở mô tả lớp).
     *
     * @param sheets các phiếu đã chấm; dưới 2 phiếu thì không phân tích
     * @param criteria tiêu chí cha để so lệch theo tiêu chí
     * @param threshold ngưỡng lệch tổng điểm (điểm)
     * @param criterionPct ngưỡng lệch theo tiêu chí (% điểm tối đa của tiêu chí)
     * @param passingScore điểm đạt của đợt (để tính {@code flipsResult})
     * @return một {@link Finding} cho mỗi phiếu, cùng thứ tự với {@code sheets}
     */
    public static List<Finding> analyse(
            List<Sheet> sheets,
            List<Criterion> criteria,
            int threshold,
            int criterionPct,
            int passingScore) {
        if (sheets == null || sheets.size() < 2) return List.of();
        double average = sheets.stream().mapToInt(Sheet::total).average().orElse(0);
        boolean passesAll = average >= passingScore;
        List<Finding> out = new ArrayList<>();
        boolean pair = sheets.size() == 2;
        double medianAll = median(sheets.stream().map(s -> (double) s.total()).toList());
        for (Sheet sheet : sheets) {
            List<Sheet> others = sheets.stream().filter(s -> s != sheet).toList();
            // mốc so sánh: trung vị cả hội đồng; hai phiếu thì so với phiếu còn lại
            List<Sheet> reference = pair ? others : sheets;
            double median = pair ? others.getFirst().total() : medianAll;
            double deviation = sheet.total() - median;
            List<CriterionGap> gaps = new ArrayList<>();
            for (Criterion c : criteria == null ? List.<Criterion>of() : criteria) {
                Integer mine = sheet.criteria() == null ? null : sheet.criteria().get(c.id());
                if (mine == null || c.maxScore() <= 0) continue;
                List<Double> theirs =
                        reference.stream()
                                .map(s -> s.criteria() == null ? null : s.criteria().get(c.id()))
                                .filter(Objects::nonNull)
                                .map(Integer::doubleValue)
                                .toList();
                if (theirs.isEmpty()) continue;
                double m = median(theirs);
                double gap = mine - m;
                if (Math.abs(gap) * 100 >= (double) criterionPct * c.maxScore())
                    gaps.add(new CriterionGap(c.id(), c.name(), mine, m, gap, c.maxScore()));
            }
            double averageWithout =
                    others.stream().mapToInt(Sheet::total).average().orElse(average);
            boolean flips = (averageWithout >= passingScore) != passesAll;
            boolean flagged = Math.abs(deviation) >= threshold || !gaps.isEmpty();
            out.add(new Finding(sheet.id(), flagged, deviation, median, List.copyOf(gaps), flips));
        }
        return out;
    }

    /**
     * Trung vị của danh sách (số phần tử chẵn thì lấy trung bình hai phần tử giữa); danh sách rỗng
     * trả về 0.
     */
    public static double median(List<Double> values) {
        if (values.isEmpty()) return 0;
        List<Double> sorted = new ArrayList<>(values);
        Collections.sort(sorted);
        int n = sorted.size();
        return n % 2 == 1 ? sorted.get(n / 2) : (sorted.get(n / 2 - 1) + sorted.get(n / 2)) / 2.0;
    }

    /**
     * Điểm từng tiêu chí cha của một phiếu (nội dung đã được {@link CouncilScoringRules#total} kiểm
     * tra).
     */
    public static Map<String, Integer> criterionPoints(
            Collection<ScoringCriteria> definition, JsonNode content) {
        Map<String, Integer> out = new HashMap<>();
        if (definition == null
                || content == null
                || content.get("criteriaScores") == null
                || !content.get("criteriaScores").isArray()) return out;
        Map<String, JsonNode> byId = new HashMap<>();
        for (JsonNode node : content.get("criteriaScores")) {
            JsonNode id = node.get("id");
            if (id != null && id.isString()) byId.put(id.asString(), node);
        }
        for (ScoringCriteria c : definition) {
            JsonNode entry = byId.get(c.getId());
            if (entry == null) continue;
            int points = 0;
            if ("LEVEL".equals(CouncilScoringRules.mode(c))) {
                JsonNode selected = entry.get("selectedLevelId");
                if (selected == null || !selected.isString()) continue;
                points =
                        c.getSubCriteria().stream()
                                .filter(s -> Objects.equals(s.getId(), selected.asString()))
                                .mapToInt(SubCriteria::getMaxScore)
                                .findFirst()
                                .orElse(0);
            } else if (c.getSubCriteria() == null || c.getSubCriteria().isEmpty()) {
                JsonNode score = entry.get("score");
                points = score != null && score.isIntegralNumber() ? score.intValue() : 0;
            } else if (entry.get("subCriteriaScores") != null
                    && entry.get("subCriteriaScores").isArray()) {
                for (JsonNode child : entry.get("subCriteriaScores")) {
                    JsonNode score = child.get("score");
                    if (score != null && score.isIntegralNumber()) points += score.intValue();
                }
            }
            out.put(c.getId(), points);
        }
        return out;
    }
}
