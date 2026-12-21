package fit.iuh.innovation.service.innovation.impl;

import fit.iuh.innovation.dto.request.innovation.InnovationPhaseRequest;
import fit.iuh.innovation.dto.request.innovation.InnovationRoundCreationRequest;
import fit.iuh.innovation.dto.response.InnovationRoundCreationResponse;
import fit.iuh.innovation.dto.response.InnovationRoundResponse;
import fit.iuh.innovation.entity.*;
import fit.iuh.innovation.entity.enums.InnovationRoundStatus;
import fit.iuh.innovation.entity.enums.InnovationStatus;
import fit.iuh.innovation.mapper.*;
import fit.iuh.innovation.repository.council.CouncilInnovationRepository;
import fit.iuh.innovation.repository.council.CouncilRepository;
import fit.iuh.innovation.repository.form.TemplateVersionRepository;
import fit.iuh.innovation.repository.innovation.InnovationDecisionRepository;
import fit.iuh.innovation.repository.innovation.InnovationPhaseRepository;
import fit.iuh.innovation.repository.innovation.InnovationRepository;
import fit.iuh.innovation.repository.innovation.InnovationRoundRepository;
import fit.iuh.innovation.service.innovation.InnovationRoundService;
import fit.iuh.innovation.service.innovation.support.InnovationSchedule;
import fit.iuh.shared.dto.response.PageResponse;
import fit.iuh.shared.exception.AppException;
import fit.iuh.shared.exception.ErrorCode;
import fit.iuh.shared.service.storage.FileStorageService;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Cài đặt {@link InnovationRoundService}. */
@Service
@RequiredArgsConstructor
@Slf4j
public class InnovationRoundServiceImpl implements InnovationRoundService {
    private final InnovationRoundRepository innovationRoundRepository;
    private final InnovationRoundMapper innovationRoundMapper;
    private final InnovationDecisionMapper innovationDecisionMapper;
    private final InnovationPhaseMapper innovationPhaseMapper;
    private final InnovationDecisionRepository innovationDecisionRepository;
    private final CouncilRepository councilRepository;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    @lombok.experimental.NonFinal
    fit.iuh.innovation.service.innovation.support.UnassignedInnovationGuard unassignedGuard;

    private final CouncilInnovationRepository councilInnovationRepository;
    private final InnovationRepository innovationRepository;
    private final TemplateVersionRepository templateVersionRepository;
    private final FileStorageService fileStorageService;
    private final InnovationPhaseRepository innovationPhaseRepository;
    private final ScoringCriteriaMapper scoringCriteriaMapper;
    private final fit.iuh.innovation.service.innovation.ScoringRuleSetService ruleSets;
    private final fit.iuh.innovation.service.form.FormTemplateService formTemplates;

    /**
     * Chuyển giai đoạn xong thì chốt / công bố ngay như job hằng ngày (lazy: tránh vòng phụ thuộc).
     */
    @org.springframework.beans.factory.annotation.Autowired
    @org.springframework.context.annotation.Lazy
    private fit.iuh.innovation.service.innovation.InnovationRoundLifecycleService lifecycle;

    /**
     * Bộ tiêu chí gửi kèm (nếu có) phải đúng quy tắc {@link
     * fit.iuh.innovation.service.council.support.CouncilScoringRules#validateDefinition}.
     */
    private void validateRequestedCriteria(InnovationRoundCreationRequest request) {
        if (request.innovationDecisionRequest() == null
                || request.innovationDecisionRequest().scoringCriteriaRequests() == null) return;
        var mapped =
                scoringCriteriaMapper.toScoringCriteria(
                        request.innovationDecisionRequest().scoringCriteriaRequests());
        fit.iuh.innovation.service.council.support.CouncilScoringRules.validateDefinition(mapped);
    }

    @Override
    @Transactional(readOnly = true)
    public fit.iuh.innovation.dto.response.InnovationOperationWindowResponse getOperationWindow(
            String innovationRoundId) {
        var round =
                innovationRoundRepository
                        .findById(innovationRoundId)
                        .orElseThrow(() -> new AppException(ErrorCode.INNOVATION_ROUND_NOT_FOUND));
        var today = InnovationSchedule.today();
        return new fit.iuh.innovation.dto.response.InnovationOperationWindowResponse(
                round.getId(),
                today,
                InnovationSchedule.canSubmit(round, today),
                InnovationSchedule.canScore(
                        round, fit.iuh.innovation.entity.enums.ReviewCouncilLevelEnum.KHOA, today),
                InnovationSchedule.canScore(
                        round,
                        fit.iuh.innovation.entity.enums.ReviewCouncilLevelEnum.TRUONG,
                        today),
                InnovationSchedule.canPublish(round, today));
    }

    /**
     * Không cho hai đợt (chưa vô hiệu) trùng tên trong cùng năm học. Đợt khác / năm học khác được
     * chồng thời gian.
     */
    private void assertNoDuplicateRound(
            String excludeId, String name, String year, java.util.Date start, java.util.Date end) {
        // SQL thuần: không truyền null (Postgres không suy được kiểu tham số null)
        // — "" nghĩa là không loại trừ / không năm học
        excludeId = excludeId == null ? "" : excludeId;
        if (name != null
                && !name.isBlank()
                && innovationRoundRepository.existsSameName(
                        name, year == null ? "" : year, excludeId))
            throw new fit.iuh.shared.exception.AppException(
                    fit.iuh.shared.exception.ErrorCode.INNOVATION_ROUND_DUPLICATE_NAME);
    }

    @Override
    @Transactional
    @CacheEvict(
            value = {"innovation-rounds", "innovation-round"},
            allEntries = true)
    public InnovationRoundCreationResponse createInnovationRound(
            InnovationRoundCreationRequest request) {
        validateRequestedCriteria(request);
        InnovationSchedule.validate(
                request.startDate(), request.endDate(), request.innovationPhaseRequests());
        InnovationSchedule.requireDistinctPhases(request.innovationPhaseRequests());
        InnovationSchedule.requireLateDates(request.innovationPhaseRequests());
        assertNoDuplicateRound(
                null,
                request.name(),
                request.academicYear(),
                request.startDate(),
                request.endDate());
        InnovationRound innovationRound = innovationRoundMapper.toInnovationRound(request);
        innovationRound.setInnovationRoundStatus(InnovationRoundStatus.DRAFT);

        // Gắn phase vào round TRƯỚC khi lưu decision: decision cascade ALL sang round,
        // nên lưu decision sẽ persist round (kèm phase). Nếu gắn phase sau, lần save(round)
        // kế tiếp thành merge → copy phase, cộng thêm saveAll(phase) → mỗi giai đoạn lưu 2 lần.
        if (request.innovationPhaseRequests() != null
                && !request.innovationPhaseRequests().isEmpty()) {
            List<InnovationPhase> innovationPhases =
                    innovationPhaseMapper.toInnovationPhase(request.innovationPhaseRequests());
            innovationPhases.forEach(phase -> phase.setInnovationRound(innovationRound));
            innovationRound.setInnovationPhases(new HashSet<>(innovationPhases));
        }

        {
            InnovationDecision innovationDecision =
                    ruleSets.forRound(request.innovationDecisionRequest());
            innovationRound.setInnovationDecision(innovationDecision);
            innovationDecision.getInnovationRounds().add(innovationRound);

            if (innovationDecision.getScoringCriteria() != null) {
                innovationDecision
                        .getScoringCriteria()
                        .forEach(
                                criteria -> {
                                    criteria.setInnovationDecision(innovationDecision);
                                    if (criteria.getSubCriteria() == null) {
                                        criteria.setSubCriteria(new HashSet<>());
                                    } else {
                                        criteria.getSubCriteria()
                                                .forEach(sub -> sub.setScoringCriteria(criteria));
                                    }
                                });
            }
            innovationDecisionRepository.save(innovationDecision);
        }

        // Phase được persist qua cascade của round (hoặc của decision) — không saveAll riêng.
        // đợt luôn bắt đầu ở trạng thái Nháp:
        // ADMIN / QLKH bấm "Kích hoạt" mới chuyển sang Đang hoạt động
        InnovationRound savedRound = innovationRoundRepository.save(innovationRound);
        if (savedRound.getInnovationRoundStatus() == InnovationRoundStatus.ACTIVE)
            formTemplates.activateRoundTemplates(savedRound.getId(), false);
        return innovationRoundMapper.toInnovationRoundCreationResponse(savedRound);
    }

    @Override
    @Transactional
    @CacheEvict(
            value = {"innovation-rounds", "innovation-round"},
            allEntries = true)
    public void deleteInnovationRound(String innovationRoundId) {
        InnovationRound round =
                innovationRoundRepository
                        .findById(innovationRoundId)
                        .orElseThrow(() -> new AppException(ErrorCode.INNOVATION_ROUND_NOT_FOUND));

        // Kiểm tra xem đợt sáng kiến có hồ sơ sáng kiến đã nộp hoặc đang thẩm định hay không
        if (round.getInnovations() != null && !round.getInnovations().isEmpty()) {
            boolean hasActiveInnovations =
                    round.getInnovations().stream()
                            .anyMatch(
                                    i ->
                                            i.getStatus() != null
                                                    && i.getStatus() != InnovationStatus.DRAFT);
            if (hasActiveInnovations) {
                throw new AppException(
                        ErrorCode.INNOVATION_ROUND_CANNOT_BE_EDITED,
                        "Đợt đã có hồ sơ được nộp, không thể xóa.");
            }
            // Dọn dẹp các hồ sơ sáng kiến nháp thuộc đợt này
            for (Innovation inv : new ArrayList<>(round.getInnovations())) {
                councilInnovationRepository.deleteByInnovation_Id(inv.getId());
                innovationRepository.delete(inv);
            }
            round.getInnovations().clear();
        }

        // Gỡ liên kết hội đồng đang gắn với đợt sáng kiến này
        List<Council> tiedCouncils = councilRepository.findByInnovationRound_Id(round.getId());
        for (Council council : tiedCouncils) {
            council.setInnovationRound(null);
            councilRepository.save(council);
        }

        // Dọn dẹp các FormTemplates và các version, field, file đính kèm trong MinIO
        if (round.getFormTemplates() != null && !round.getFormTemplates().isEmpty()) {
            for (FormTemplate ft : new ArrayList<>(round.getFormTemplates())) {
                List<TemplateVersion> versions =
                        templateVersionRepository.findByFormTemplateIdOrderByVersionNumberDesc(
                                ft.getId());
                for (TemplateVersion v : versions) {
                    if (v.getFileKey() != null) {
                        try {
                            fileStorageService.delete(v.getFileKey());
                        } catch (Exception e) {
                            log.warn("Không thể xóa file template version: {}", v.getFileKey());
                        }
                    }
                    templateVersionRepository.delete(v);
                }
                if (ft.getTemplateFilePath() != null) {
                    try {
                        fileStorageService.delete(ft.getTemplateFilePath());
                    } catch (Exception e) {
                        log.warn("Không thể xóa file template: {}", ft.getTemplateFilePath());
                    }
                }
            }
        }

        // Gỡ liên kết quyết định ban hành và xóa quyết định nếu không còn đợt nào dùng chung
        InnovationDecision decision = round.getInnovationDecision();
        if (decision != null) {
            round.setInnovationDecision(null);
            decision.getInnovationRounds().remove(round);
            if (decision.getInnovationRounds().isEmpty()) {
                innovationDecisionRepository.delete(decision);
            }
        }

        // Xóa các giai đoạn (phases) thuộc đợt sáng kiến này
        innovationPhaseRepository.deleteByInnovationRound_Id(round.getId());
        if (round.getInnovationPhases() != null) {
            round.getInnovationPhases().clear();
        }

        innovationRoundRepository.delete(round);
        log.info("Innovation round deleted successfully: {}", innovationRoundId);
    }

    @Override
    @Transactional
    @CacheEvict(
            value = {"innovation-rounds", "innovation-round"},
            allEntries = true)
    public InnovationRoundCreationResponse updateInnovationRound(
            String innovationRoundId, InnovationRoundCreationRequest request) {
        InnovationRound round =
                innovationRoundRepository
                        .findById(innovationRoundId)
                        .orElseThrow(
                                () ->
                                        new fit.iuh.shared.exception.AppException(
                                                fit.iuh.shared.exception.ErrorCode
                                                        .INNOVATION_ROUND_NOT_FOUND));

        // Đợt đang hoạt động: chỉ được gia hạn (xem extendActiveRound)
        if (round.getInnovationRoundStatus() == InnovationRoundStatus.ACTIVE) {
            return extendActiveRound(round, request);
        }
        // Chỉ đợt ở trạng thái Bản nháp (DRAFT) mới được phép chỉnh sửa
        if (round.getInnovationRoundStatus() != InnovationRoundStatus.DRAFT
                || request.innovationRoundStatus() != null
                        && request.innovationRoundStatus() != InnovationRoundStatus.DRAFT) {
            throw new fit.iuh.shared.exception.AppException(
                    fit.iuh.shared.exception.ErrorCode.INNOVATION_ROUND_CANNOT_BE_EDITED);
        }

        var effectivePhases =
                request.innovationPhaseRequests() != null
                        ? request.innovationPhaseRequests()
                        : innovationPhaseRepository.findByInnovationRound_Id(round.getId()).stream()
                                .sorted(
                                        Comparator.comparing(
                                                InnovationPhase::getPhaseOrder,
                                                Comparator.nullsLast(Comparator.naturalOrder())))
                                .map(
                                        p ->
                                                new InnovationPhaseRequest(
                                                        p.getName(),
                                                        p.getPhaseType(),
                                                        p.getStartDate(),
                                                        p.getEndDate(),
                                                        p.getDescription(),
                                                        p.getReviewCouncilLevel(),
                                                        p.getPhaseOrder(),
                                                        p.isDeadline(),
                                                        p.isAllowLateSubmission(),
                                                        p.getLateSubmissionUntil()))
                                .toList();
        InnovationSchedule.validate(
                request.startDate() != null ? request.startDate() : round.getStartDate(),
                request.endDate() != null ? request.endDate() : round.getEndDate(),
                effectivePhases);
        if (request.innovationPhaseRequests() != null) {
            InnovationSchedule.requireDistinctPhases(request.innovationPhaseRequests());
            InnovationSchedule.requireLateDates(request.innovationPhaseRequests());
        }

        assertNoDuplicateRound(
                round.getId(),
                request.name() != null ? request.name() : round.getName(),
                request.academicYear() != null ? request.academicYear() : round.getAcedamicYear(),
                request.startDate() != null ? request.startDate() : round.getStartDate(),
                request.endDate() != null ? request.endDate() : round.getEndDate());

        // Gia hạn giai đoạn chấm luôn an toàn;
        // rút ngắn/dời thì phải không làm "rơi" hội đồng nào ra ngoài.
        // Kiểm TRƯỚC mọi thao tác ghi để không phải dựa vào rollback.
        if (request.innovationPhaseRequests() != null) {
            assertCouncilsStillFitScoringPhases(round.getId(), effectivePhases);
        }

        if (request.name() != null) round.setName(request.name());
        if (request.startDate() != null) round.setStartDate(request.startDate());
        if (request.endDate() != null) round.setEndDate(request.endDate());
        if (request.description() != null) round.setDescription(request.description());
        if (request.academicYear() != null) {
            round.setAcedamicYear(request.academicYear());
        }

        validateRequestedCriteria(request);
        if (request.innovationDecisionRequest() != null) {
            if (councilRepository
                            .findByInnovationRound_IdAndStatusIn(
                                    round.getId(),
                                    java.util.EnumSet.allOf(
                                            fit.iuh.innovation.entity.enums.CouncilStatus.class))
                            .stream()
                            .anyMatch(
                                    council ->
                                            council.getStatus()
                                                            != fit.iuh.innovation.entity.enums
                                                                    .CouncilStatus.NEW
                                                    || !council.getCouncilInnovations().isEmpty())
                    || round.getInnovationDecision() != null
                            && round.getInnovationDecision().getInnovationRounds().size() > 1) {
                throw new AppException(
                        ErrorCode.INNOVATION_ROUND_CANNOT_BE_EDITED,
                        "Bộ tiêu chí đã được hội đồng sử dụng hoặc thuộc nhiều đợt. Hãy cấu hình tiêu chí ở đợt mới.");
            }
        }
        // Cập nhật quyết định / bộ tiêu chí nếu có gửi
        if (request.innovationDecisionRequest() != null) {
            var dReq = request.innovationDecisionRequest();
            InnovationDecision decision = round.getInnovationDecision();
            if (decision == null) {
                decision = ruleSets.forRound(dReq);
                round.setInnovationDecision(decision);
                decision.getInnovationRounds().add(round);
            } else {
                ruleSets.configure(decision, dReq);
            }
            innovationDecisionRepository.save(decision);
        }

        // Cập nhật danh sách giai đoạn nếu có gửi
        if (request.innovationPhaseRequests() != null) {
            innovationPhaseRepository.deleteByInnovationRound_Id(round.getId());
            if (round.getInnovationPhases() != null) {
                round.getInnovationPhases().clear();
            } else {
                round.setInnovationPhases(new HashSet<>());
            }
            if (!request.innovationPhaseRequests().isEmpty()) {
                List<InnovationPhase> newPhases =
                        innovationPhaseMapper.toInnovationPhase(request.innovationPhaseRequests());
                final InnovationRound finalRound = round;
                newPhases.forEach(phase -> phase.setInnovationRound(finalRound));
                innovationPhaseRepository.saveAll(newPhases);
                round.getInnovationPhases().addAll(newPhases);
            }
        }

        round = innovationRoundRepository.save(round);
        if (round.getInnovationRoundStatus() == InnovationRoundStatus.ACTIVE)
            formTemplates.activateRoundTemplates(round.getId(), false);
        return innovationRoundMapper.toInnovationRoundCreationResponse(round);
    }

    /**
     * Gia hạn đợt đang hoạt động: chỉ lùi ngày kết thúc của đợt / giai đoạn; ngày bắt đầu của giai
     * đoạn chỉ được dời muộn hơn khi giai đoạn đó chưa bắt đầu. Không đổi cấu trúc giai đoạn hay bộ
     * tiêu chí.
     */
    private InnovationRoundCreationResponse extendActiveRound(
            InnovationRound round, InnovationRoundCreationRequest request) {
        if (request.innovationDecisionRequest() != null
                || request.innovationRoundStatus() != null
                        && request.innovationRoundStatus() != InnovationRoundStatus.ACTIVE) {
            throw extensionDenied(
                    "Đợt đang hoạt động chỉ được gia hạn; không đổi bộ tiêu chí hay trạng thái.");
        }
        var today = InnovationSchedule.today();
        if (request.startDate() != null
                && !InnovationSchedule.day(request.startDate())
                        .equals(InnovationSchedule.day(round.getStartDate()))) {
            throw extensionDenied("Không được đổi ngày bắt đầu của đợt đang hoạt động.");
        }
        Date newEnd = request.endDate() != null ? request.endDate() : round.getEndDate();
        if (InnovationSchedule.day(newEnd).isBefore(InnovationSchedule.day(round.getEndDate()))) {
            throw extensionDenied("Chỉ được lùi ngày kết thúc của đợt, không được rút ngắn.");
        }
        List<InnovationPhase> current =
                innovationPhaseRepository.findByInnovationRound_Id(round.getId()).stream()
                        .sorted(
                                Comparator.comparing(
                                        InnovationPhase::getPhaseOrder,
                                        Comparator.nullsLast(Comparator.naturalOrder())))
                        .toList();
        List<InnovationPhaseRequest> requested = request.innovationPhaseRequests();
        if (requested != null) {
            if (requested.size() != current.size())
                throw extensionDenied("Không được thêm hoặc bớt giai đoạn của đợt đang hoạt động.");
            // kéo dài một giai đoạn làm chồng lên giai đoạn sau chưa bắt đầu:
            // dời các giai đoạn sau lùi theo (cả ngày kết thúc đợt)
            requested = cascadeNotStarted(current, requested, today);
            Date lastEnd = requested.get(requested.size() - 1).endDate();
            if (lastEnd != null
                    && InnovationSchedule.day(lastEnd).isAfter(InnovationSchedule.day(newEnd)))
                newEnd = lastEnd;
            for (int i = 0; i < current.size(); i++) {
                InnovationPhase old = current.get(i);
                InnovationPhaseRequest next = requested.get(i);
                if (!java.util.Objects.equals(old.getName(), next.name())
                        || old.getPhaseType() != next.phaseTypeEnum()
                        // cấp hội đồng chỉ có nghĩa với giai đoạn chấm
                        // (Nộp / Công bố có thể lưu trống hoặc KHOA tuỳ nơi tạo)
                        || (old.getPhaseType()
                                        == fit.iuh.innovation.entity.enums.PhaseTypeEnum.SCORING
                                && old.getReviewCouncilLevel() != next.reviewCouncilLevel())
                        || !java.util.Objects.equals(old.getPhaseOrder(), next.phaseOrer())
                        || old.isDeadline() != next.isDeadline()
                        || old.isAllowLateSubmission() != next.allowLateSubmission()) {
                    throw extensionDenied(
                            "Chỉ được đổi ngày của giai đoạn \"" + old.getName() + "\".");
                }
                if (next.startDate() == null
                        || next.endDate() == null
                        || InnovationSchedule.day(next.endDate())
                                .isBefore(InnovationSchedule.day(old.getEndDate()))) {
                    throw extensionDenied(
                            "Không được rút ngắn giai đoạn \"" + old.getName() + "\".");
                }
                if (old.isAllowLateSubmission()
                        && old.getLateSubmissionUntil() != null
                        && (next.lateSubmissionUntil() == null
                                || InnovationSchedule.day(next.lateSubmissionUntil())
                                        .isBefore(
                                                InnovationSchedule.day(
                                                        old.getLateSubmissionUntil())))) {
                    throw extensionDenied(
                            "Không được rút ngắn hạn nộp trễ của giai đoạn \""
                                    + old.getName()
                                    + "\".");
                }
                var oldStart = InnovationSchedule.day(old.getStartDate());
                var newStart = InnovationSchedule.day(next.startDate());
                boolean unchanged = newStart.equals(oldStart);
                boolean postponedBeforeStart =
                        today.isBefore(oldStart) && newStart.isAfter(oldStart);
                if (!unchanged && !postponedBeforeStart) {
                    throw extensionDenied(
                            "Chỉ được dời ngày bắt đầu của giai đoạn chưa diễn ra: \""
                                    + old.getName()
                                    + "\".");
                }
            }
        }
        var effectivePhases =
                requested != null
                        ? requested
                        : current.stream()
                                .map(
                                        p ->
                                                new InnovationPhaseRequest(
                                                        p.getName(),
                                                        p.getPhaseType(),
                                                        p.getStartDate(),
                                                        p.getEndDate(),
                                                        p.getDescription(),
                                                        p.getReviewCouncilLevel(),
                                                        p.getPhaseOrder(),
                                                        p.isDeadline(),
                                                        p.isAllowLateSubmission(),
                                                        p.getLateSubmissionUntil()))
                                .toList();
        InnovationSchedule.validate(round.getStartDate(), newEnd, effectivePhases);
        // hội đồng đang mở theo lịch đợt đi theo giai đoạn chấm mới
        // (trước đây hội đồng vẫn chốt vào ngày cũ)
        var councilWindows = followingCouncilWindows(round, current, effectivePhases);
        assertCouncilsStillFitScoringPhases(round.getId(), effectivePhases, councilWindows);

        if (request.name() != null) round.setName(request.name());
        if (request.description() != null) round.setDescription(request.description());
        if (request.academicYear() != null) round.setAcedamicYear(request.academicYear());
        round.setEndDate(newEnd);
        var oldFacultyEnd = facultyScoringEnd(current);
        if (requested != null) {
            for (int i = 0; i < current.size(); i++) {
                current.get(i).setStartDate(requested.get(i).startDate());
                current.get(i).setEndDate(requested.get(i).endDate());
                current.get(i)
                        .setLateSubmissionUntil(
                                requested.get(i).allowLateSubmission()
                                        ? requested.get(i).lateSubmissionUntil()
                                        : null);
            }
            innovationPhaseRepository.saveAll(current);
        }
        councilWindows.forEach(
                (council, w) -> {
                    council.setStartDate(w.startDate());
                    council.setEndDate(w.endDate());
                    council.setFinishAt(w.finishAt());
                    councilRepository.save(council);
                });
        followFacultySchedules(round, oldFacultyEnd, facultyScoringEnd(current));
        return innovationRoundMapper.toInnovationRoundCreationResponse(
                innovationRoundRepository.save(round));
    }

    /**
     * Giai đoạn i kết thúc vào hoặc sau ngày bắt đầu giai đoạn i+1 chưa diễn ra: dời giai đoạn i+1
     * (và các giai đoạn sau nữa nếu lại chồng) lùi đúng số ngày bị chồng, giữ nguyên độ dài. Giai
     * đoạn đã bắt đầu thì để nguyên (validate sẽ báo chồng ngày).
     */
    public static List<InnovationPhaseRequest> cascadeNotStarted(
            List<InnovationPhase> current,
            List<InnovationPhaseRequest> requested,
            java.time.LocalDate today) {
        List<InnovationPhaseRequest> out = new java.util.ArrayList<>(requested);
        for (int i = 1; i < out.size(); i++) {
            var prev = out.get(i - 1);
            var p = out.get(i);
            if (prev.endDate() == null || p.startDate() == null || p.endDate() == null) continue;
            var prevEnd = InnovationSchedule.day(prev.endDate());
            var start = InnovationSchedule.day(p.startDate());
            if (start.isAfter(prevEnd)) continue;
            if (!today.isBefore(InnovationSchedule.day(current.get(i).getStartDate())))
                continue; // đã bắt đầu
            long days = java.time.temporal.ChronoUnit.DAYS.between(start, prevEnd) + 1;
            out.set(
                    i,
                    new InnovationPhaseRequest(
                            p.name(),
                            p.phaseTypeEnum(),
                            plusDays(p.startDate(), days),
                            plusDays(p.endDate(), days),
                            p.description(),
                            p.reviewCouncilLevel(),
                            p.phaseOrer(),
                            p.isDeadline(),
                            p.allowLateSubmission(),
                            p.lateSubmissionUntil() == null
                                    ? null
                                    : plusDays(p.lateSubmissionUntil(), days)));
        }
        return out;
    }

    /** Cộng thêm {@code days} ngày. */
    private static Date plusDays(Date date, long days) {
        return dateOf(InnovationSchedule.day(date).plusDays(days));
    }

    /**
     * Lịch mới của các hội đồng đang mở theo lịch đợt (bỏ hội đồng khoa có lịch riêng) khi giai
     * đoạn chấm cùng cấp đổi ngày: hội đồng đang kết thúc cùng ngày với giai đoạn cũ thì kết thúc
     * theo giai đoạn mới; bắt đầu không sớm hơn giai đoạn mới.
     */
    private java.util.Map<
                    Council, fit.iuh.innovation.service.council.support.CouncilSchedule.Window>
            followingCouncilWindows(
                    InnovationRound round,
                    List<InnovationPhase> current,
                    List<InnovationPhaseRequest> next) {
        java.util.Map<Council, fit.iuh.innovation.service.council.support.CouncilSchedule.Window>
                out = new java.util.LinkedHashMap<>();
        if (next == null || next.size() != current.size()) return out;
        for (Council c :
                councilRepository.findByInnovationRound_IdAndStatusIn(
                        round.getId(),
                        java.util.EnumSet.of(
                                fit.iuh.innovation.entity.enums.CouncilStatus.NEW,
                                fit.iuh.innovation.entity.enums.CouncilStatus.IN_PROGRESS))) {
            if (c.getStartDate() == null || c.getEndDate() == null) continue;
            if (c.getReviewCouncilLevelEnum()
                            == fit.iuh.innovation.entity.enums.ReviewCouncilLevelEnum.KHOA
                    && c.getDepartment() != null
                    && round.scheduleOf(c.getDepartment().getId()) != null)
                continue; // khoa có lịch riêng: "Giai đoạn khoa" lo
            for (int i = 0; i < current.size(); i++) {
                var old = current.get(i);
                if (old.getPhaseType() != fit.iuh.innovation.entity.enums.PhaseTypeEnum.SCORING
                        || old.getReviewCouncilLevel() != c.getReviewCouncilLevelEnum()) continue;
                var oldEnd = InnovationSchedule.day(old.getEndDate());
                var newStart = InnovationSchedule.day(next.get(i).startDate());
                var newEnd = InnovationSchedule.day(next.get(i).endDate());
                var start = InnovationSchedule.day(c.getStartDate());
                var end = InnovationSchedule.day(c.getEndDate());
                var s2 = start.isBefore(newStart) ? newStart : start;
                var e2 = end.equals(oldEnd) || end.isAfter(newEnd) ? newEnd : end;
                if (e2.isBefore(s2)) e2 = s2;
                if (!s2.equals(start) || !e2.equals(end))
                    out.put(
                            c,
                            new fit.iuh.innovation.service.council.support.CouncilSchedule.Window(
                                    s2, e2));
            }
        }
        return out;
    }

    /** Ngày kết thúc giai đoạn Chấm cấp Khoa của đợt (khung lịch khoa); null nếu không có. */
    private static java.time.LocalDate facultyScoringEnd(List<InnovationPhase> phases) {
        return phases.stream()
                .filter(
                        p ->
                                p.getPhaseType()
                                                == fit.iuh.innovation.entity.enums.PhaseTypeEnum
                                                        .SCORING
                                        && p.getReviewCouncilLevel()
                                                == fit.iuh.innovation.entity.enums
                                                        .ReviewCouncilLevelEnum.KHOA
                                        && p.getEndDate() != null)
                .map(p -> InnovationSchedule.day(p.getEndDate()))
                .max(Comparator.naturalOrder())
                .orElse(null);
    }

    /**
     * Lịch riêng của các khoa đi theo khi QLKH đổi hết Chấm cấp Khoa của đợt (khung lịch khoa): kéo
     * dài — khoa đang kết thúc đúng ngày cũ lùi theo (khoa đặt sớm hơn / đã Kết thúc Chấm thì giữ);
     * rút về (chuyển giai đoạn sớm) — mọi ngày của khoa thu về trong khung mới. Hội đồng khoa đang
     * mở dời lịch theo khoa.
     */
    public void followFacultySchedules(
            InnovationRound round, java.time.LocalDate oldEnd, java.time.LocalDate newEnd) {
        if (oldEnd == null
                || newEnd == null
                || oldEnd.equals(newEnd)
                || round.getDepartmentSchedules() == null) return;
        for (var s : round.getDepartmentSchedules()) {
            boolean changed = false;
            if (newEnd.isAfter(oldEnd)) {
                if (oldEnd.equals(s.getScoringEnd())) {
                    s.setScoringEnd(newEnd);
                    changed = true;
                }
            } else {
                if (s.getScoringEnd().isAfter(newEnd)) {
                    s.setScoringEnd(newEnd);
                    changed = true;
                }
                if (s.getScoringStart().isAfter(newEnd)) {
                    s.setScoringStart(newEnd);
                    changed = true;
                }
                if (s.getSubmissionEnd().isAfter(newEnd)) {
                    s.setSubmissionEnd(newEnd);
                    changed = true;
                }
                if (s.getSubmissionStart().isAfter(newEnd)) {
                    s.setSubmissionStart(newEnd);
                    changed = true;
                }
            }
            if (!changed) continue;
            s.setUpdatedAt(new Date());
            var window =
                    new fit.iuh.innovation.service.council.support.CouncilSchedule.Window(
                            s.getScoringStart(), s.getScoringEnd());
            for (Council c :
                    councilRepository.findByInnovationRound_IdAndStatusIn(
                            round.getId(),
                            java.util.EnumSet.of(
                                    fit.iuh.innovation.entity.enums.CouncilStatus.NEW,
                                    fit.iuh.innovation.entity.enums.CouncilStatus.IN_PROGRESS))) {
                if (c.getReviewCouncilLevelEnum()
                                != fit.iuh.innovation.entity.enums.ReviewCouncilLevelEnum.KHOA
                        || c.getDepartment() == null
                        || !c.getDepartment().getId().equals(s.departmentId())) continue;
                c.setStartDate(window.startDate());
                c.setEndDate(window.endDate());
                c.setFinishAt(window.finishAt());
                councilRepository.save(c);
            }
        }
    }

    /**
     * QLKH chuyển đợt sang giai đoạn kế tiếp ngay hôm nay: giai đoạn hiện tại kết thúc hôm qua,
     * giai đoạn kế tiếp bắt đầu hôm nay. Đang ở khoảng trống giữa hai giai đoạn: mở sớm giai đoạn
     * kế tiếp. Hội đồng của giai đoạn vừa đóng được chốt ngay (như job hằng ngày).
     */
    @Override
    @Transactional
    @CacheEvict(
            value = {
                "innovation-rounds",
                "innovation-round",
                "innovations",
                "innovation",
                "councils"
            },
            allEntries = true)
    public InnovationRoundCreationResponse advancePhase(String roundId) {
        var round =
                innovationRoundRepository
                        .findById(roundId)
                        .orElseThrow(() -> new AppException(ErrorCode.INNOVATION_ROUND_NOT_FOUND));
        if (round.getInnovationRoundStatus() != InnovationRoundStatus.ACTIVE)
            throw extensionDenied("Chỉ chuyển giai đoạn của đợt đang hoạt động.");
        var today = InnovationSchedule.today();
        List<InnovationPhase> phases =
                innovationPhaseRepository.findByInnovationRound_Id(roundId).stream()
                        .sorted(
                                Comparator.comparing(
                                        InnovationPhase::getPhaseOrder,
                                        Comparator.nullsLast(Comparator.naturalOrder())))
                        .toList();
        int current = -1;
        for (int i = 0; i < phases.size(); i++) {
            var p = phases.get(i);
            if (!today.isBefore(InnovationSchedule.day(p.getStartDate()))
                    && !today.isAfter(InnovationSchedule.day(p.getEndDate()))) current = i;
        }
        int next = current + 1;
        if (current < 0) { // khoảng trống: giai đoạn đầu tiên chưa bắt đầu
            next = -1;
            for (int i = 0; i < phases.size(); i++)
                if (today.isBefore(InnovationSchedule.day(phases.get(i).getStartDate()))) {
                    next = i;
                    break;
                }
        }
        if (next < 0 || next >= phases.size())
            throw extensionDenied("Đợt đang ở giai đoạn cuối, không còn giai đoạn để chuyển.");
        if (current >= 0
                && unassignedGuard != null
                && phases.get(current).getPhaseType()
                        == fit.iuh.innovation.entity.enums.PhaseTypeEnum.SCORING
                && phases.get(current).getReviewCouncilLevel()
                        == fit.iuh.innovation.entity.enums.ReviewCouncilLevelEnum.KHOA)
            unassignedGuard.requireNone(roundId, null);
        var oldFacultyEnd = facultyScoringEnd(phases);
        if (current >= 0) {
            var cur = phases.get(current);
            var end = today.minusDays(1);
            if (end.isBefore(InnovationSchedule.day(cur.getStartDate())))
                throw extensionDenied(
                        "Giai đoạn \""
                                + cur.getName()
                                + "\" vừa bắt đầu hôm nay, chưa thể chuyển.");
            cur.setEndDate(dateOf(end));
        }
        var nxt = phases.get(next);
        nxt.setStartDate(dateOf(today));
        if (InnovationSchedule.day(nxt.getEndDate()).isBefore(today)) nxt.setEndDate(dateOf(today));
        var requests =
                phases.stream()
                        .map(
                                p ->
                                        new InnovationPhaseRequest(
                                                p.getName(),
                                                p.getPhaseType(),
                                                p.getStartDate(),
                                                p.getEndDate(),
                                                p.getDescription(),
                                                p.getReviewCouncilLevel(),
                                                p.getPhaseOrder(),
                                                p.isDeadline(),
                                                p.isAllowLateSubmission(),
                                                p.getLateSubmissionUntil()))
                        .toList();
        InnovationSchedule.validate(round.getStartDate(), round.getEndDate(), requests);
        // hội đồng của giai đoạn chấm vừa đóng:
        // thu lịch làm việc về trong giai đoạn để job chốt theo phiếu đã có
        if (current >= 0
                && phases.get(current).getPhaseType()
                        == fit.iuh.innovation.entity.enums.PhaseTypeEnum.SCORING) {
            var level = phases.get(current).getReviewCouncilLevel();
            var end = InnovationSchedule.day(phases.get(current).getEndDate());
            for (Council c :
                    councilRepository.findByInnovationRound_IdAndStatusIn(
                            roundId,
                            java.util.EnumSet.of(
                                    fit.iuh.innovation.entity.enums.CouncilStatus.NEW,
                                    fit.iuh.innovation.entity.enums.CouncilStatus.IN_PROGRESS))) {
                if (c.getReviewCouncilLevelEnum() != level || c.getEndDate() == null) continue;
                if (level == fit.iuh.innovation.entity.enums.ReviewCouncilLevelEnum.KHOA
                        && c.getDepartment() != null
                        && round.scheduleOf(c.getDepartment().getId()) != null)
                    continue; // khoa có lịch riêng: khoa tự kết thúc
                var start =
                        InnovationSchedule.day(c.getStartDate()).isAfter(end)
                                ? end
                                : InnovationSchedule.day(c.getStartDate());
                var w =
                        new fit.iuh.innovation.service.council.support.CouncilSchedule.Window(
                                start,
                                InnovationSchedule.day(c.getEndDate()).isAfter(end)
                                        ? end
                                        : InnovationSchedule.day(c.getEndDate()));
                c.setStartDate(w.startDate());
                c.setEndDate(w.endDate());
                c.setFinishAt(w.finishAt());
                councilRepository.save(c);
            }
        }
        followFacultySchedules(round, oldFacultyEnd, facultyScoringEnd(phases));
        innovationPhaseRepository.saveAll(phases);
        innovationPhaseRepository.flush();
        if (lifecycle != null) lifecycle.runDaily();
        return innovationRoundMapper.toInnovationRoundCreationResponse(
                innovationRoundRepository.findById(roundId).orElseThrow());
    }

    @Override
    @CacheEvict(
            value = {"innovation-rounds", "innovation-round"},
            allEntries = true)
    public String announcementTemplate(String innovationRoundId, String templateType) {
        return formTemplates.announcementTemplate(innovationRoundId, templateType);
    }

    /** Đổi ngày lịch sang {@link Date} lúc 0 giờ UTC. */
    private static Date dateOf(java.time.LocalDate day) {
        return Date.from(day.atStartOfDay(java.time.ZoneOffset.UTC).toInstant());
    }

    /** Lỗi gia hạn không hợp lệ cho đợt đang hoạt động. */
    private static AppException extensionDenied(String message) {
        return new AppException(ErrorCode.INNOVATION_ROUND_CANNOT_BE_EDITED, message);
    }

    @Override
    @Transactional
    @CacheEvict(
            value = {"innovation-rounds", "innovation-round"},
            allEntries = true)
    public InnovationRoundCreationResponse activateInnovationRound(String innovationRoundId) {
        var round =
                innovationRoundRepository
                        .findById(innovationRoundId)
                        .orElseThrow(() -> new AppException(ErrorCode.INNOVATION_ROUND_NOT_FOUND));
        if (round.getInnovationRoundStatus() != InnovationRoundStatus.DRAFT) {
            throw new AppException(ErrorCode.INNOVATION_ROUND_CANNOT_BE_EDITED);
        }
        var phases =
                innovationPhaseRepository.findByInnovationRound_Id(round.getId()).stream()
                        .sorted(
                                Comparator.comparing(
                                        InnovationPhase::getPhaseOrder,
                                        Comparator.nullsLast(Comparator.naturalOrder())))
                        .map(
                                p ->
                                        new InnovationPhaseRequest(
                                                p.getName(),
                                                p.getPhaseType(),
                                                p.getStartDate(),
                                                p.getEndDate(),
                                                p.getDescription(),
                                                p.getReviewCouncilLevel(),
                                                p.getPhaseOrder(),
                                                p.isDeadline(),
                                                p.isAllowLateSubmission(),
                                                p.getLateSubmissionUntil()))
                        .toList();
        InnovationSchedule.validate(round.getStartDate(), round.getEndDate(), phases);
        formTemplates.activateRoundTemplates(round.getId(), true);
        round.setInnovationRoundStatus(InnovationRoundStatus.ACTIVE);
        return innovationRoundMapper.toInnovationRoundCreationResponse(
                innovationRoundRepository.save(round));
    }

    /**
     * Chặn thay đổi giai đoạn chấm khiến hội đồng đang hoạt động (NEW/IN_PROGRESS) nằm ngoài giai
     * đoạn chấm cùng cấp. Chủ động từ chối thay vì tự co lịch hội đồng: việc đổi lịch làm việc của
     * hội đồng là quyết định nghiệp vụ của người quản lý hội đồng.
     */
    private void assertCouncilsStillFitScoringPhases(
            String roundId, List<InnovationPhaseRequest> phases) {
        assertCouncilsStillFitScoringPhases(roundId, phases, java.util.Map.of());
    }

    /**
     * {@code adjusted}: lịch mới của các hội đồng sẽ được dời theo giai đoạn — kiểm tra theo lịch
     * mới đó.
     */
    private void assertCouncilsStillFitScoringPhases(
            String roundId,
            List<InnovationPhaseRequest> phases,
            java.util.Map<
                            Council,
                            fit.iuh.innovation.service.council.support.CouncilSchedule.Window>
                    adjusted) {
        List<Council> conflicts =
                councilRepository
                        .findByInnovationRound_IdAndStatusIn(
                                roundId,
                                java.util.EnumSet.of(
                                        fit.iuh.innovation.entity.enums.CouncilStatus.NEW,
                                        fit.iuh.innovation.entity.enums.CouncilStatus.IN_PROGRESS))
                        .stream()
                        // hội đồng Khoa của khoa có lịch riêng chạy theo cửa sổ Chấm của khoa
                        // (đã kiểm tra trong khung đợt)
                        .filter(
                                c ->
                                        !(c.getReviewCouncilLevelEnum()
                                                        == fit.iuh.innovation.entity.enums
                                                                .ReviewCouncilLevelEnum.KHOA
                                                && c.getDepartment() != null
                                                && c.getInnovationRound() != null
                                                && c.getInnovationRound()
                                                                .scheduleOf(
                                                                        c.getDepartment().getId())
                                                        != null))
                        .filter(
                                c ->
                                        !fit.iuh.innovation.service.council.support.CouncilSchedule
                                                .fitsPhaseRequests(
                                                        phases,
                                                        c.getReviewCouncilLevelEnum(),
                                                        adjusted.containsKey(c)
                                                                ? adjusted.get(c)
                                                                : fit.iuh.innovation.service.council
                                                                        .support.CouncilSchedule
                                                                        .windowOf(c)))
                        .toList();
        if (!conflicts.isEmpty()) {
            log.warn(
                    "Round {} phase change rejected, councils out of scoring phase: {}",
                    roundId,
                    conflicts.stream().map(Council::getCode).toList());
            throw new AppException(ErrorCode.ROUND_PHASE_CONFLICTS_WITH_COUNCIL);
        }
    }

    @Override
    @Transactional(readOnly = true)
    // Khóa cache "v3": bỏ qua cache cũ còn chứa giá trị enum OPEN đã gỡ.
    @Cacheable(
            value = "innovation-rounds",
            key =
                    "'list:v3:' + #keyword + ':' + #status + ':' + #year + ':' + #active + ':' + #pageable.pageNumber + ':' + #pageable.pageSize")
    public PageResponse<InnovationRoundResponse> getAll(
            String keyword, String status, String year, Boolean active, Pageable pageable) {
        var page =
                innovationRoundRepository
                        .searchInnovationRounds(keyword, status, year, active, pageable)
                        .map(innovationRoundMapper::toInnovationRoundResponse);
        return PageResponse.from(page);
    }

    @Override
    @Transactional(readOnly = true)
    public InnovationRoundCreationResponse getInnovationRoundDetail(String innovationRoundId) {
        InnovationRound innovationRound =
                innovationRoundRepository
                        .findById(innovationRoundId)
                        .orElseThrow(
                                () ->
                                        new fit.iuh.shared.exception.AppException(
                                                fit.iuh.shared.exception.ErrorCode
                                                        .INNOVATION_ROUND_NOT_FOUND));
        List<InnovationPhase> phases =
                innovationPhaseRepository.findByInnovationRound_Id(innovationRoundId);
        if (phases != null) {
            innovationRound.setInnovationPhases(new HashSet<>(phases));
        }
        if (innovationRound.getInnovationDecision() != null
                && innovationRound.getInnovationDecision().getScoringCriteria() != null) {
            innovationRound
                    .getInnovationDecision()
                    .getScoringCriteria()
                    .forEach(
                            c -> {
                                if (c.getSubCriteria() != null) c.getSubCriteria().size();
                            });
        }
        return innovationRoundMapper.toInnovationRoundCreationResponse(innovationRound);
    }
}
