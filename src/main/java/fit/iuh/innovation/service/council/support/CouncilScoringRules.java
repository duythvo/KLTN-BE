package fit.iuh.innovation.service.council.support;

import fit.iuh.innovation.entity.*;
import fit.iuh.shared.entity.User;
import fit.iuh.shared.exception.AppException;
import fit.iuh.shared.exception.ErrorCode;
import java.util.*;
import java.util.stream.Collectors;
import tools.jackson.databind.JsonNode;

/**
 * Quy tắc chấm điểm dùng chung cho: nhập phiếu chấm, tiến độ chấm và kết luận của hội đồng.
 *
 * <p>Gồm: xác định tác giả, thành viên đủ điều kiện chấm, kiểm tra bộ tiêu chí của đợt, tính tổng
 * điểm từ phiếu chấm (JSON) và xếp loại. Lớp tiện ích tĩnh, không giữ trạng thái.
 */
public final class CouncilScoringRules {
    private CouncilScoringRules() {}

    /**
     * Kiểm tra người dùng có phải tác giả hoặc đồng tác giả của sáng kiến không.
     *
     * <p>Sáng kiến cũ có thể chưa gắn {@code user}: khi đó so theo mã nhân sự người tạo ({@code
     * createdBy}).
     *
     * @param innovation sáng kiến cần kiểm tra (có thể {@code null})
     * @param user người dùng cần kiểm tra (có thể {@code null})
     * @return {@code true} nếu là tác giả chính hoặc đồng tác giả
     */
    public static boolean isAuthor(Innovation innovation, User user) {
        if (innovation == null || user == null) return false;
        if (sameUser(innovation.getUser(), user)) return true;
        if (innovation.getUser() == null
                && user.getPersonalId() != null
                && user.getPersonalId().equals(innovation.getCreatedBy())) return true;
        return innovation.getCoInnovation() != null
                && innovation.getCoInnovation().stream().anyMatch(c -> sameUser(c.getUser(), user));
    }

    /** Id người dùng của tác giả chính và các đồng tác giả có tài khoản. */
    public static List<String> authorUserIds(Innovation innovation) {
        if (innovation == null) return List.of();
        List<String> ids = new ArrayList<>();
        if (innovation.getUser() != null && innovation.getUser().getId() != null)
            ids.add(innovation.getUser().getId());
        if (innovation.getCoInnovation() != null)
            innovation
                    .getCoInnovation()
                    .forEach(
                            c -> {
                                if (c.getUser() != null
                                        && c.getUser().getId() != null
                                        && !ids.contains(c.getUser().getId()))
                                    ids.add(c.getUser().getId());
                            });
        return ids;
    }

    /** Hai người dùng là một khi trùng id hoặc trùng mã nhân sự (dữ liệu cũ có thể thiếu id). */
    private static boolean sameUser(User a, User b) {
        return a != null
                && b != null
                && (a.getId() != null && a.getId().equals(b.getId())
                        || a.getPersonalId() != null
                                && a.getPersonalId().equals(b.getPersonalId()));
    }

    /**
     * Cảnh báo (không chặn) khi thành viên chấm sáng kiến của chính mình — từ 2026-12-12 tác giả
     * vẫn được chấm.
     */
    public static final String AUTHOR_WARNING =
            "Bạn là tác giả hoặc đồng tác giả của sáng kiến này — vẫn được chấm, điểm được tính như thành viên khác.";

    /**
     * Mọi thành viên hội đồng đều chấm; tác giả / đồng tác giả ngồi trong hội đồng chỉ được cảnh
     * báo, không bị loại.
     */
    public static Set<String> eligibleMembers(Council council, Innovation innovation) {
        return council.getCouncilMembers().stream()
                .filter(m -> m.getUser() != null)
                .map(CouncilMember::getId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
    }

    /**
     * Lọc các phiếu đã có điểm của thành viên đủ điều kiện chấm (bỏ phiếu trống, phiếu của người đã
     * rời hội đồng).
     *
     * @param council hội đồng chấm
     * @param innovation sáng kiến được chấm
     * @param scores toàn bộ phiếu của sáng kiến trong hội đồng
     * @return các phiếu hợp lệ để tính điểm
     */
    public static List<ReviewScore> eligibleScores(
            Council council, Innovation innovation, List<ReviewScore> scores) {
        Set<String> eligible = eligibleMembers(council, innovation);
        return scores.stream()
                .filter(
                        s ->
                                s.getActualScore() != null
                                        && s.getCouncilMember() != null
                                        && eligible.contains(s.getCouncilMember().getId()))
                .toList();
    }

    /**
     * Bắt buộc mọi thành viên đủ điều kiện đã chấm xong sáng kiến trước khi hội đồng kết luận.
     *
     * @throws AppException {@code COUNCIL_INNOVATION_NOT_ALL_SCORED} khi hội đồng không có ai chấm
     *     được hoặc còn thành viên chưa chấm
     */
    public static void requireComplete(
            Council council, Innovation innovation, List<ReviewScore> scores) {
        Set<String> eligible = eligibleMembers(council, innovation);
        if (eligible.isEmpty())
            throw new AppException(
                    ErrorCode.COUNCIL_INNOVATION_NOT_ALL_SCORED,
                    "Không có thành viên đủ điều kiện chấm. Vui lòng điều chỉnh phân công hội đồng.");
        Set<String> scored =
                eligibleScores(council, innovation, scores).stream()
                        .map(s -> s.getCouncilMember().getId())
                        .collect(Collectors.toSet());
        if (!scored.containsAll(eligible))
            throw new AppException(ErrorCode.COUNCIL_INNOVATION_NOT_ALL_SCORED);
    }

    /**
     * Bộ tiêu chí chấm của đợt (lấy theo quyết định/quy định gắn với đợt); trả về rỗng nếu đợt chưa
     * có.
     */
    public static Collection<ScoringCriteria> criteria(InnovationRound round) {
        return round == null
                        || round.getInnovationDecision() == null
                        || round.getInnovationDecision().getScoringCriteria() == null
                ? List.of()
                : round.getInnovationDecision().getScoringCriteria();
    }

    /**
     * Kiểm tra bộ tiêu chí trước khi dùng để chấm.
     *
     * <p>Ràng buộc:
     *
     * <ul>
     *   <li>mỗi tiêu chí có tên, điểm tối đa nguyên 1–100, chế độ {@code SUM} hoặc {@code LEVEL};
     *   <li>{@code SUM}: tổng điểm tối đa các mục con không vượt mục cha;
     *   <li>{@code LEVEL}: có ít nhất một mức, mức cao nhất đúng bằng điểm tối đa tiêu chí;
     *   <li>tổng điểm tối đa các mục cha phải đúng 100.
     * </ul>
     *
     * @throws AppException {@code SCORE_OUT_OF_RANGE} khi vi phạm một trong các ràng buộc trên
     */
    public static void validateDefinition(Collection<ScoringCriteria> criteria) {
        if (criteria == null || criteria.isEmpty()) throw invalid("Chưa có tiêu chí chấm điểm.");
        long total = 0;
        for (ScoringCriteria c : criteria) {
            requireMaximum(c.getName(), c.getMaxScore());
            if (!Set.of("SUM", "LEVEL").contains(mode(c)))
                throw invalid("Chế độ chấm không hợp lệ.");
            if ("LEVEL".equals(mode(c))
                    && (c.getSubCriteria() == null || c.getSubCriteria().isEmpty()))
                throw invalid("Tiêu chí chọn mức phải có ít nhất một mức đánh giá.");
            total += c.getMaxScore();
            long children = 0;
            if (c.getSubCriteria() != null)
                for (SubCriteria sub : c.getSubCriteria()) {
                    if ("LEVEL".equals(mode(c))) {
                        if (sub.getName() == null
                                || sub.getName().isBlank()
                                || sub.getMaxScore() == null
                                || sub.getMaxScore() < 0
                                || sub.getMaxScore() > c.getMaxScore())
                            throw invalid(
                                    "Mức đánh giá phải có tên và điểm từ 0 đến điểm tối đa tiêu chí.");
                    } else requireMaximum(sub.getName(), sub.getMaxScore());
                    children += sub.getMaxScore();
                }
            if ("SUM".equals(mode(c)) && children > c.getMaxScore())
                throw invalid("Tổng điểm tối đa mục con vượt mục cha: " + c.getName());
            if ("LEVEL".equals(mode(c))
                    && c.getSubCriteria().stream()
                                    .mapToInt(SubCriteria::getMaxScore)
                                    .max()
                                    .orElse(0)
                            != c.getMaxScore())
                throw invalid("Mức cao nhất phải bằng điểm tối đa tiêu chí.");
        }
        if (total != 100) throw invalid("Tổng điểm tối đa các mục cha phải bằng 100.");
    }

    /**
     * Chế độ chấm của tiêu chí: {@code SUM} (cộng điểm mục con, mặc định) hoặc {@code LEVEL} (chọn
     * một mức).
     */
    public static String mode(ScoringCriteria criterion) {
        return criterion.getScoringMode() == null ? "SUM" : criterion.getScoringMode();
    }

    /** Điểm đạt của đợt; mặc định 80 khi quy định chưa đặt. */
    public static int passingScore(InnovationRound round) {
        return round == null
                        || round.getInnovationDecision() == null
                        || round.getInnovationDecision().getPassingScore() == null
                ? 80
                : round.getInnovationDecision().getPassingScore();
    }

    /** Ngưỡng lệch tổng điểm (điểm) để đánh dấu phiếu chấm lệch; mặc định 15. */
    public static int deviationThreshold(InnovationDecision d) {
        return d == null || d.getDeviationThreshold() == null ? 15 : d.getDeviationThreshold();
    }

    /** Ngưỡng lệch theo từng tiêu chí (% điểm tối đa tiêu chí); mặc định 40%. */
    public static int criterionDeviationPct(InnovationDecision d) {
        return d == null || d.getCriterionDeviationPct() == null
                ? 40
                : d.getCriterionDeviationPct();
    }

    /**
     * Ngưỡng lệch tổng điểm theo quy định của đợt (xem {@link
     * #deviationThreshold(InnovationDecision)}).
     */
    public static int deviationThreshold(InnovationRound round) {
        return deviationThreshold(round == null ? null : round.getInnovationDecision());
    }

    /**
     * Ngưỡng lệch theo tiêu chí theo quy định của đợt (xem {@link
     * #criterionDeviationPct(InnovationDecision)}).
     */
    public static int criterionDeviationPct(InnovationRound round) {
        return criterionDeviationPct(round == null ? null : round.getInnovationDecision());
    }

    /** Trạng thái "đang chờ hội đồng chấm" của sáng kiến theo cấp hội đồng. */
    public static fit.iuh.innovation.entity.enums.InnovationStatus pendingStatus(
            fit.iuh.innovation.entity.enums.ReviewCouncilLevelEnum level) {
        return level == fit.iuh.innovation.entity.enums.ReviewCouncilLevelEnum.TRUONG
                ? fit.iuh.innovation.entity.enums.InnovationStatus.PENDING_TRUONG_REVIEW
                : fit.iuh.innovation.entity.enums.InnovationStatus.PENDING_KHOA_REVIEW;
    }

    /**
     * Sáng kiến đạt khi điểm trung bình các phiếu ≥ điểm đạt của đợt.
     *
     * <p>So sánh bằng tổng (tổng ≥ điểm đạt × số phiếu) để tránh sai số làm tròn của phép chia.
     */
    public static boolean passes(InnovationRound round, Collection<ReviewScore> scores) {
        return !scores.isEmpty()
                && scores.stream().mapToLong(ReviewScore::getActualScore).sum()
                        >= (long) passingScore(round) * scores.size();
    }

    /** Tiêu chí/mục con phải có tên và điểm tối đa nguyên trong khoảng 1–100. */
    private static void requireMaximum(String name, Integer max) {
        if (name == null || name.isBlank() || max == null || max <= 0 || max > 100)
            throw invalid("Tiêu chí phải có tên và điểm tối đa nguyên từ 1 đến 100.");
    }

    /**
     * Tính tổng điểm của một phiếu chấm và kiểm tra phiếu khớp đúng bộ tiêu chí của đợt.
     *
     * <p>Định dạng {@code content}: {@code criteriaScores} là danh sách {@code {id, score}} (tiêu
     * chí không có mục con), {@code {id, subCriteriaScores: [{id, score}]}} (tiêu chí {@code SUM}
     * có mục con – điểm mục cha do server tự cộng) hoặc {@code {id, selectedLevelId}} (tiêu chí
     * {@code LEVEL}). {@code comment} tùy chọn.
     *
     * <p>Không được thiếu, thừa hay trùng tiêu chí/mục con; điểm phải là số nguyên trong giới hạn.
     *
     * @param round đợt sáng kiến (lấy bộ tiêu chí)
     * @param content nội dung phiếu chấm client gửi lên
     * @return tổng điểm (0–100)
     * @throws AppException {@code SCORE_OUT_OF_RANGE} khi phiếu không hợp lệ
     */
    public static int total(InnovationRound round, JsonNode content) {
        Collection<ScoringCriteria> definition = criteria(round);
        validateDefinition(definition);
        if (content == null || !content.isObject())
            throw invalid("Thiếu điểm chi tiết theo tiêu chí của đợt.");
        JsonNode comment = content.get("comment");
        if (comment != null
                && !comment.isNull()
                && (!comment.isString() || comment.asString().length() > 10000))
            throw invalid("Nhận xét phải là văn bản, tối đa 10000 ký tự.");
        Map<String, JsonNode> submitted = entries(content.get("criteriaScores"));
        Set<String> expected = new HashSet<>();
        int total = 0;
        for (ScoringCriteria c : definition) {
            expected.add(c.getId());
            JsonNode entry = submitted.get(c.getId());
            if (entry == null) throw invalid("Thiếu điểm tiêu chí: " + c.getName());
            int parent;
            if ("LEVEL".equals(mode(c))) {
                var selected = entry.get("selectedLevelId");
                if (selected == null
                        || !selected.isString()
                        || entry.has("score")
                        || entry.has("subCriteriaScores"))
                    throw invalid("Chọn đúng một mức đánh giá cho mỗi tiêu chí.");
                parent =
                        c.getSubCriteria().stream()
                                .filter(s -> Objects.equals(s.getId(), selected.asString()))
                                .findFirst()
                                .orElseThrow(
                                        () -> invalid("Mức đánh giá không thuộc tiêu chí của đợt."))
                                .getMaxScore();
            } else if (c.getSubCriteria() == null || c.getSubCriteria().isEmpty()) {
                if (entry.has("subCriteriaScores") && !entry.get("subCriteriaScores").isEmpty())
                    throw invalid("Tiêu chí không có mục con.");
                parent = points(entry.get("score"), c.getMaxScore());
            } else {
                Map<String, JsonNode> children = entries(entry.get("subCriteriaScores"));
                Set<String> expectedChildren = new HashSet<>();
                parent = 0;
                for (SubCriteria sub : c.getSubCriteria()) {
                    expectedChildren.add(sub.getId());
                    JsonNode child = children.get(sub.getId());
                    if (child == null) throw invalid("Thiếu điểm mục con: " + sub.getName());
                    parent += points(child.get("score"), sub.getMaxScore());
                }
                if (!children.keySet().equals(expectedChildren))
                    throw invalid("Mục con không thuộc bộ tiêu chí của đợt.");
                if (entry.has("score"))
                    throw invalid("Điểm mục cha có mục con được hệ thống tự cộng.");
            }
            if (parent > c.getMaxScore()) throw invalid("Điểm mục con vượt điểm mục cha.");
            total += parent;
        }
        if (!submitted.keySet().equals(expected))
            throw invalid("Tiêu chí không thuộc bộ tiêu chí của đợt.");
        return total;
    }

    /** Các mục nhận xét bắt buộc của phiếu chấm cấp Khoa: {khóa JSON, nhãn hiển thị}. */
    public static final List<String[]> EVALUATION_FIELDS =
            List.of(
                    new String[] {"strengths", "Ưu điểm"},
                    new String[] {"weaknesses", "Hạn chế"},
                    new String[] {"recommendations", "Kiến nghị"});

    /** Độ dài tối đa (ký tự) của mỗi mục nhận xét. */
    public static final int EVALUATION_MAX = 5000;

    /** Độ dài tối đa (ký tự) của ghi chú theo từng tiêu chí. */
    public static final int CRITERION_NOTE_MAX = 2000;

    /** Bắt buộc nhập Ưu điểm, Hạn chế, Kiến nghị; ghi chú theo từng tiêu chí là tùy chọn. */
    public static void requireEvaluation(JsonNode content) {
        if (content == null || !content.isObject()) throw invalid("Thiếu nội dung đánh giá.");
        for (String[] field : EVALUATION_FIELDS) {
            JsonNode value = content.get(field[0]);
            if (value == null || !value.isString() || value.asString().isBlank())
                throw invalid(
                        "Vui lòng nhập " + field[1].toLowerCase(Locale.ROOT) + " của sáng kiến.");
            if (value.asString().length() > EVALUATION_MAX)
                throw invalid(field[1] + " tối đa " + EVALUATION_MAX + " ký tự.");
        }
        JsonNode criteria = content.get("criteriaScores");
        if (criteria != null && criteria.isArray())
            for (JsonNode entry : criteria) {
                JsonNode note = entry.get("note");
                if (note != null
                        && !note.isNull()
                        && (!note.isString() || note.asString().length() > CRITERION_NOTE_MAX))
                    throw invalid("Nhận xét tiêu chí tối đa " + CRITERION_NOTE_MAX + " ký tự.");
            }
    }

    /**
     * Xếp loại theo tổng điểm: dưới điểm đạt luôn là "Không đạt"; từ 90 là Xuất sắc, từ 80 là Tốt
     * (hai mốc này không thấp hơn điểm đạt của đợt).
     *
     * @return {@code KHONG_DAT}, {@code DAT}, {@code TOT} hoặc {@code XUAT_SAC}
     */
    public static String rating(InnovationRound round, int total) {
        int passing = passingScore(round);
        if (total < passing) return "KHONG_DAT";
        if (total >= Math.max(90, passing)) return "XUAT_SAC";
        if (total >= Math.max(80, passing)) return "TOT";
        return "DAT";
    }

    /**
     * Kiểm tra phần nhận xét, rồi ghi xếp loại do server tính vào nội dung phiếu (client không tự
     * đặt được).
     */
    public static void applyEvaluation(InnovationRound round, JsonNode content, int total) {
        requireEvaluation(content);
        if (content instanceof tools.jackson.databind.node.ObjectNode object) {
            object.put("rating", rating(round, total));
            for (String[] field : EVALUATION_FIELDS)
                object.put(field[0], content.get(field[0]).asString().trim());
        }
    }

    /** Chuyển danh sách {@code [{id, ...}]} thành map theo id; id thiếu hoặc trùng là lỗi. */
    private static Map<String, JsonNode> entries(JsonNode nodes) {
        if (nodes == null || !nodes.isArray()) throw invalid("Điểm chi tiết phải là danh sách.");
        Map<String, JsonNode> result = new HashMap<>();
        for (JsonNode node : nodes) {
            JsonNode id = node.get("id");
            if (!node.isObject()
                    || id == null
                    || !id.isString()
                    || id.asString().isBlank()
                    || result.putIfAbsent(id.asString(), node) != null)
                throw invalid("ID tiêu chí thiếu hoặc trùng.");
        }
        return result;
    }

    /** Đọc điểm nguyên trong khoảng 0..{@code max}. */
    private static int points(JsonNode node, int max) {
        if (node == null
                || !node.isIntegralNumber()
                || !node.canConvertToInt()
                || node.intValue() < 0
                || node.intValue() > max)
            throw invalid("Điểm phải là số nguyên từ 0 đến " + max + ".");
        return node.intValue();
    }

    /** Lỗi phiếu chấm không hợp lệ (mã {@code SCORE_OUT_OF_RANGE}) với thông điệp cụ thể. */
    private static AppException invalid(String message) {
        return new AppException(ErrorCode.SCORE_OUT_OF_RANGE, message);
    }
}
