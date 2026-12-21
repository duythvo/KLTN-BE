package fit.iuh.innovation.service.innovation.impl;

import fit.iuh.innovation.dto.request.innovation.*;
import fit.iuh.innovation.entity.*;
import fit.iuh.innovation.mapper.ScoringCriteriaMapper;
import fit.iuh.innovation.repository.innovation.InnovationDecisionRepository;
import fit.iuh.innovation.service.council.support.CouncilScoringRules;
import fit.iuh.innovation.service.innovation.ScoringRuleSetService;
import fit.iuh.shared.exception.*;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

/**
 * Cài đặt {@link ScoringRuleSetService}. Khi khởi động, tạo bộ mặc định (đọc từ {@code
 * scoring/default-142.json}) nếu chưa có. Các thao tác ghi khóa thư viện để tránh hai bộ mặc định
 * cùng lúc.
 */
@Service
@Order(2)
@RequiredArgsConstructor
public class ScoringRuleSetServiceImpl implements CommandLineRunner, ScoringRuleSetService {
    /** Id cố định của bộ mặc định tạo sẵn. */
    public static final String DEFAULT_ID = "14200000-0000-4000-8000-000000000001";

    private final InnovationDecisionRepository decisions;
    private final ScoringCriteriaMapper mapper;
    private final ObjectMapper json;

    /** Lỗi cấu hình bộ quy tắc không hợp lệ. */
    private AppException invalid(String message) {
        return new AppException(ErrorCode.INVALID_KEY, message);
    }

    @Override
    @Transactional
    public void run(String... args) throws Exception {
        decisions.lockLibrary();
        if (decisions.findById(DEFAULT_ID).isPresent()) return;
        try (var input = new ClassPathResource("scoring/default-142.json").getInputStream()) {
            var definition = json.readValue(input.readAllBytes(), InnovationDecisionRequest.class);
            decisions.insertDefaultShell(DEFAULT_ID);
            var template = decisions.findById(DEFAULT_ID).orElseThrow();
            decisions.lockLibrary();
            template.setDefaultRule(
                    decisions
                            .findFirstByLibraryTemplateTrueAndDefaultRuleTrueAndArchivedFalse()
                            .isEmpty());
            configure(template, definition);
            decisions.saveAndFlush(template);
        }
    }

    @Transactional(readOnly = true)
    public List<RuleSet> list(boolean includeArchived) {
        return decisions.findByLibraryTemplateTrueOrderByCreatedAtDesc().stream()
                .filter(d -> includeArchived || !d.isArchived())
                .map(this::view)
                .toList();
    }

    @Transactional(readOnly = true)
    public fit.iuh.shared.dto.response.PageResponse<RuleSet> search(
            String keyword, String status, int page, int size) {
        String state = status == null ? "ALL" : status.trim().toUpperCase(Locale.ROOT);
        String term = plain(keyword);
        var matching =
                decisions.findByLibraryTemplateTrueOrderByCreatedAtDesc().stream()
                        .filter(
                                d ->
                                        switch (state) {
                                            case "ACTIVE" -> !d.isArchived();
                                            case "DEFAULT" -> d.isDefaultRule();
                                            case "ARCHIVED" -> d.isArchived();
                                            default -> true;
                                        })
                        .filter(
                                d ->
                                        term.isEmpty()
                                                || plain(
                                                                Objects.toString(d.getTitle(), "")
                                                                        + " "
                                                                        + Objects.toString(
                                                                                d
                                                                                        .getDecisionNumber(),
                                                                                ""))
                                                        .contains(term))
                        .toList();
        int pageSize = Math.clamp(size, 1, 50),
                pages = (int) Math.ceil(matching.size() / (double) pageSize),
                number = Math.max(0, page);
        int from = Math.min(number * pageSize, matching.size());
        return fit.iuh.shared.dto.response.PageResponse.<RuleSet>builder()
                .content(
                        matching.subList(from, Math.min(from + pageSize, matching.size())).stream()
                                .map(this::view)
                                .toList())
                .pageNumber(number)
                .pageSize(pageSize)
                .totalElements(matching.size())
                .totalPages(pages)
                .hasNext(number + 1 < pages)
                .hasPrevious(number > 0)
                .build();
    }

    /** Chuẩn hóa để tìm kiếm không dấu, không phân biệt hoa thường. */
    private static String plain(String text) {
        if (text == null) return "";
        return java.text.Normalizer.normalize(text.trim(), java.text.Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .replace('đ', 'd')
                .replace('Đ', 'D')
                .toLowerCase(Locale.ROOT);
    }

    @Transactional(readOnly = true)
    public RuleSet get(String id) {
        return view(library(id));
    }

    @Transactional(readOnly = true)
    public RuleSet defaults() {
        return view(defaultEntity());
    }

    /** Bộ mặc định hiện tại. */
    private InnovationDecision defaultEntity() {
        return decisions
                .findFirstByLibraryTemplateTrueAndDefaultRuleTrueAndArchivedFalse()
                .orElseThrow(() -> invalid("Chưa có bộ quy tắc mặc định."));
    }

    /** Bộ trong thư viện theo id (báo lỗi nếu không phải bộ thư viện). */
    private InnovationDecision library(String id) {
        return decisions
                .findById(id)
                .filter(InnovationDecision::isLibraryTemplate)
                .orElseThrow(() -> invalid("Không tìm thấy bộ quy tắc."));
    }

    /** Bộ đã được đợt nào dùng hoặc đã được sao chép. */
    private boolean used(InnovationDecision d) {
        return !d.getInnovationRounds().isEmpty() || decisions.existsBySourceDecisionId(d.getId());
    }

    /** Chuyển quyết định sang dữ liệu hiển thị. */
    private RuleSet view(InnovationDecision d) {
        return new RuleSet(
                d.getId(),
                d.getDecisionNumber(),
                d.getTitle(),
                d.getIssuedDate(),
                d.getContentGuide(),
                d.getPassingScore(),
                d.isDefaultRule(),
                d.isArchived(),
                used(d),
                ordered(d).stream().map(mapper::toResponse).toList(),
                d.getDecisionFileName(),
                CouncilScoringRules.deviationThreshold(d),
                CouncilScoringRules.criterionDeviationPct(d));
    }

    /** Tiêu chí của quyết định theo thứ tự hiển thị. */
    public static List<ScoringCriteria> ordered(InnovationDecision d) {
        return d == null
                ? List.of()
                : d.getScoringCriteria().stream()
                        .sorted(
                                Comparator.comparing(
                                                ScoringCriteria::getSortOrder,
                                                Comparator.nullsLast(Integer::compareTo))
                                        .thenComparing(ScoringCriteria::getName))
                        .toList();
    }

    @Transactional
    public RuleSet create(InnovationDecisionRequest request) {
        var d = InnovationDecision.builder().libraryTemplate(true).build();
        configure(d, request);
        return view(decisions.saveAndFlush(d));
    }

    @Transactional
    public RuleSet update(String id, InnovationDecisionRequest request) {
        decisions.lockLibrary();
        var d = library(id);
        if (used(d) || d.isArchived())
            throw invalid("Bộ đã được sử dụng hoặc ngừng dùng. Hãy tạo bộ mới từ bộ này.");
        configure(d, request);
        return view(decisions.saveAndFlush(d));
    }

    @Transactional
    public RuleSet makeDefault(String id) {
        var all = decisions.lockLibrary();
        var target = library(id);
        if (target.isArchived()) throw invalid("Không thể đặt bộ đã ngừng sử dụng làm mặc định.");
        all.forEach(d -> d.setDefaultRule(false));
        decisions.flush();
        target.setDefaultRule(true);
        return view(decisions.saveAndFlush(target));
    }

    @Transactional
    public RuleSet archive(String id) {
        decisions.lockLibrary();
        var d = library(id);
        if (d.isDefaultRule())
            throw invalid("Hãy chọn bộ mặc định khác trước khi ngừng sử dụng bộ này.");
        d.setArchived(true);
        return view(decisions.save(d));
    }

    @Transactional
    public InnovationDecision forRound(InnovationDecisionRequest request) {
        var target = InnovationDecision.builder().build();
        configure(target, request == null ? requestOf(defaultEntity()) : request);
        return target;
    }

    public void configure(InnovationDecision target, InnovationDecisionRequest request) {
        if (request == null) throw invalid("Vui lòng cấu hình bộ quy tắc.");
        decisions.lockLibrary();
        InnovationDecision source =
                request.sourceDecisionId() == null || request.sourceDecisionId().isBlank()
                        ? null
                        : library(request.sourceDecisionId());
        if (source != null
                && source.isArchived()
                && !Objects.equals(target.getSourceDecisionId(), source.getId()))
            throw invalid("Bộ nguồn đã ngừng sử dụng. Vui lòng chọn bộ khác.");
        if (source != null
                && (target.getId() == null
                        || !Objects.equals(target.getSourceDecisionId(), source.getId()))
                && !target.isLibraryTemplate()) {
            target.setDecisionFilePath(source.getDecisionFilePath());
            target.setDecisionFileName(source.getDecisionFileName());
        }
        if (source != null && target.getId() == null) {
            target.setTitle(source.getTitle());
            target.setDecisionNumber(source.getDecisionNumber());
            target.setIssuedDate(source.getIssuedDate());
            target.setContentGuide(source.getContentGuide());
        }
        if (request.title() != null) target.setTitle(request.title().trim());
        if (request.decisionNumber() != null)
            target.setDecisionNumber(request.decisionNumber().trim());
        if (request.issuedDate() != null) target.setIssuedDate(request.issuedDate());
        if (request.yearDecision() != null) target.setYearDecision(request.yearDecision());
        if (request.contentGuide() != null) target.setContentGuide(request.contentGuide());
        if (source != null && !target.isLibraryTemplate())
            target.setSourceDecisionId(source.getId());
        int threshold =
                request.passingScore() == null
                        ? (source != null
                                ? source.getPassingScore()
                                : Objects.requireNonNullElse(target.getPassingScore(), 80))
                        : request.passingScore();
        if (threshold < 1 || threshold > 100) throw invalid("Ngưỡng đạt phải từ 1 đến 100.");
        target.setPassingScore(threshold);
        int deviation =
                request.deviationThreshold() != null
                        ? request.deviationThreshold()
                        : source != null
                                ? CouncilScoringRules.deviationThreshold(source)
                                : CouncilScoringRules.deviationThreshold(target);
        if (deviation < 1 || deviation > 100)
            throw invalid("Ngưỡng chấm lệch phải từ 1 đến 100 điểm.");
        target.setDeviationThreshold(deviation);
        int criterionPct =
                request.criterionDeviationPct() != null
                        ? request.criterionDeviationPct()
                        : source != null
                                ? CouncilScoringRules.criterionDeviationPct(source)
                                : CouncilScoringRules.criterionDeviationPct(target);
        if (criterionPct < 1 || criterionPct > 100)
            throw invalid("Ngưỡng lệch theo tiêu chí phải từ 1% đến 100%.");
        target.setCriterionDeviationPct(criterionPct);
        var definitions = request.scoringCriteriaRequests();
        if (definitions == null && source != null)
            definitions = requestOf(source).scoringCriteriaRequests();
        if (definitions != null) {
            var mapped = new LinkedHashSet<ScoringCriteria>();
            int i = 0;
            for (var item : definitions) {
                if (item == null) throw invalid("Tiêu chí không hợp lệ.");
                var c =
                        ScoringCriteria.builder()
                                .name(item.name())
                                .maxScore(item.maxScore())
                                .scoringMode(
                                        item.scoringMode() == null ? "SUM" : item.scoringMode())
                                .sortOrder(i++)
                                .innovationDecision(target)
                                .build();
                int j = 0;
                if (item.subCriteriaRequests() != null)
                    for (var child : item.subCriteriaRequests()) {
                        if (child == null) throw invalid("Mức điểm không hợp lệ.");
                        c.getSubCriteria()
                                .add(
                                        SubCriteria.builder()
                                                .name(child.name())
                                                .maxScore(child.maxScore())
                                                .sortOrder(j++)
                                                .scoringCriteria(c)
                                                .build());
                    }
                mapped.add(c);
            }
            CouncilScoringRules.validateDefinition(mapped);
            target.getScoringCriteria().clear();
            target.getScoringCriteria().addAll(mapped);
        }
        if (target.isLibraryTemplate()
                && (target.getTitle() == null || target.getTitle().isBlank()))
            throw invalid("Vui lòng nhập tên bộ quy tắc.");
        CouncilScoringRules.validateDefinition(target.getScoringCriteria());
    }

    /** Dựng lại yêu cầu cấu hình từ một quyết định có sẵn (để chép bộ mặc định cho đợt). */
    private InnovationDecisionRequest requestOf(InnovationDecision d) {
        return new InnovationDecisionRequest(
                d.getDecisionNumber(),
                d.getYearDecision(),
                d.getIssuedDate(),
                d.getTitle(),
                d.getContentGuide(),
                ordered(d).stream()
                        .map(
                                c ->
                                        new ScoringCriteriaRequest(
                                                c.getName(),
                                                c.getMaxScore(),
                                                c.getSubCriteria().stream()
                                                        .sorted(
                                                                Comparator.comparing(
                                                                        SubCriteria::getSortOrder,
                                                                        Comparator.nullsLast(
                                                                                Integer
                                                                                        ::compareTo)))
                                                        .map(
                                                                s ->
                                                                        new SubCriteriaReqquest(
                                                                                s.getName(),
                                                                                s.getMaxScore()))
                                                        .toList(),
                                                CouncilScoringRules.mode(c)))
                        .toList(),
                d.getPassingScore(),
                d.getId(),
                CouncilScoringRules.deviationThreshold(d),
                CouncilScoringRules.criterionDeviationPct(d));
    }
}
