package fit.iuh.evaluation.service.impl;

import fit.iuh.shared.util.JsonUtils;
import fit.iuh.evaluation.dto.EmulationDossierRequestDto;
import fit.iuh.evaluation.dto.EmulationDossierResponseDto;
import fit.iuh.evaluation.dto.EmulationNominationDto;
import fit.iuh.evaluation.engine.EligibilityEngine;
import fit.iuh.evaluation.engine.enums.AnnualEvaluationRating;
import fit.iuh.evaluation.entity.EmulationDossier;
import fit.iuh.evaluation.entity.EmulationNomination;
import fit.iuh.evaluation.entity.EvaluationPeriod;
import fit.iuh.evaluation.entity.PersonalEvaluation;
import fit.iuh.evaluation.entity.enums.EmulationDossierStatus;
import fit.iuh.evaluation.entity.enums.NominationType;
import fit.iuh.evaluation.entity.enums.PeriodStatus;
import fit.iuh.evaluation.entity.enums.PersonalEvaluationStatus;
import fit.iuh.evaluation.repository.EmulationDossierRepository;
import fit.iuh.evaluation.repository.EmulationNominationRepository;
import fit.iuh.evaluation.repository.EvaluationPeriodRepository;
import fit.iuh.evaluation.repository.PersonalEvaluationRepository;
import fit.iuh.evaluation.service.EmulationDossierService;
import fit.iuh.shared.entity.Department;
import fit.iuh.shared.entity.User;
import fit.iuh.shared.exception.AppException;
import fit.iuh.shared.exception.ErrorCode;
import fit.iuh.shared.repository.department.DepartmentRepository;
import fit.iuh.shared.repository.user.UserRepository;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

@Service
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class EmulationDossierServiceImpl implements EmulationDossierService {

    EmulationDossierRepository dossierRepository;
    EmulationNominationRepository nominationRepository;
    EvaluationPeriodRepository periodRepository;
    DepartmentRepository departmentRepository;
    UserRepository userRepository;
    PersonalEvaluationRepository personalEvaluationRepository;
    fit.iuh.evaluation.voting.repository.VoteSessionRepository voteSessionRepository;
    fit.iuh.evaluation.voting.repository.VoteCandidateRepository voteCandidateRepository;

    @Override
    @Transactional
    public EmulationDossierResponseDto getDossier(String periodId, String departmentId, String actorPersonalId) {
        EvaluationPeriod period = getPeriodById(periodId);
        Department dept = getDepartmentById(departmentId);

        EmulationDossier dossier = dossierRepository
                .findByPeriodIdAndDepartmentId(period.getId(), dept.getId())
                .orElseGet(() -> {
                    EmulationDossier newDossier = EmulationDossier.builder()
                            .period(period)
                            .departmentId(dept.getId())
                            .status(EmulationDossierStatus.DRAFT)
                            .createdBy(actorPersonalId)
                            .build();
                    return dossierRepository.save(newDossier);
                });

        refreshCeilingAndNominations(dossier, period, dept);
        return toResponseDto(dossier, dept, period);
    }

    @Override
    @Transactional
    public EmulationDossierResponseDto saveDraft(EmulationDossierRequestDto request, String actorPersonalId) {
        EvaluationPeriod period = getPeriodById(request.getPeriodId());
        Department dept = getDepartmentById(request.getDepartmentId());

        EmulationDossier dossier = dossierRepository
                .findByPeriodIdAndDepartmentId(period.getId(), dept.getId())
                .orElseGet(() -> EmulationDossier.builder()
                        .period(period)
                        .departmentId(dept.getId())
                        .status(EmulationDossierStatus.DRAFT)
                        .createdBy(actorPersonalId)
                        .build());

        updateFields(dossier, request);
        dossier.setStatus(EmulationDossierStatus.DRAFT);
        dossier.setUpdatedBy(actorPersonalId);

        saveNominations(dossier, request.getNominations());

        EmulationDossier saved = dossierRepository.save(dossier);
        return toResponseDto(saved, dept, period);
    }

    @Override
    @Transactional
    public EmulationDossierResponseDto submitDossier(EmulationDossierRequestDto request, String actorPersonalId) {
        EvaluationPeriod period = getPeriodById(request.getPeriodId());
        Department dept = getDepartmentById(request.getDepartmentId());

        // 1. Kiểm tra hạn chót nộp cấp Đơn vị (20/7 16h00)
        if (period.getStatus() != PeriodStatus.OPEN) {
            throw new AppException(ErrorCode.INVALID_REQUEST, "Đợt đánh giá hiện không ở trạng thái mở");
        }
        if (period.getUnitDeadline() != null && new Date().after(period.getUnitDeadline())) {
            throw new AppException(ErrorCode.PERIOD_DEADLINE_EXCEEDED, "Đã quá hạn chót nộp hồ sơ thi đua cấp đơn vị (20/7 16h00)");
        }

        // 2. Lấy bản ghi với khóa bi quan PESSIMISTIC_WRITE chống tranh chấp submit đồng thời
        EmulationDossier dossier = dossierRepository
                .findByPeriodIdAndDepartmentIdWithLock(period.getId(), dept.getId())
                .orElseGet(() -> EmulationDossier.builder()
                        .period(period)
                        .departmentId(dept.getId())
                        .createdBy(actorPersonalId)
                        .build());

        updateFields(dossier, request);

        // 3. Kiểm tra bản scan biên bản họp hoặc tờ trình
        boolean hasScan = (dossier.getScannedMinutesUrl() != null && !dossier.getScannedMinutesUrl().isBlank()) ||
                          (dossier.getScannedProposalUrl() != null && !dossier.getScannedProposalUrl().isBlank()) ||
                          (dossier.getScannedQualityMinutesUrl() != null && !dossier.getScannedQualityMinutesUrl().isBlank()) ||
                          (dossier.getScannedCollectiveReportUrl() != null && !dossier.getScannedCollectiveReportUrl().isBlank()) ||
                          (dossier.getScannedIndividualMinutesUrl() != null && !dossier.getScannedIndividualMinutesUrl().isBlank()) ||
                          (dossier.getScannedSummaryListUrl() != null && !dossier.getScannedSummaryListUrl().isBlank());
        if (!hasScan) {
            throw new AppException(ErrorCode.INVALID_REQUEST, "Bắt buộc phải đính kèm đường dẫn bản scan Biên bản họp hoặc Tờ trình thi đua có chữ ký của đơn vị");
        }

        // 4. Kiểm tra trần 15% CSTĐCS và cơ chế Soft-block
        int totalLdtt = calculateEligibleLdtt(period, dept);
        int cstdcsQuota = EligibilityEngine.calculateUnitCstdcsCeiling(memberCount(dept), null);
        dossier.setTotalEligibleLdtt(totalLdtt);
        dossier.setCstdcsQuota(cstdcsQuota);

        long cstdcsNominated = (request.getNominations() == null) ? 0 : request.getNominations().stream()
                .filter(n -> "TITLE_CSTĐCS".equalsIgnoreCase(n.getAwardTitle()) || "TITLE_CSTDCS".equalsIgnoreCase(n.getAwardTitle()))
                .filter(n -> Boolean.TRUE.equals(n.getIsRecommended()))
                .count();

        dossier.setCstdcsNominatedCount((int) cstdcsNominated);
        boolean isExceeded = cstdcsNominated > cstdcsQuota;
        dossier.setIsCeilingExceeded(isExceeded);

        if (isExceeded) {
            boolean hasExplanation = Boolean.TRUE.equals(request.getHasExceptionExplanation()) &&
                                     request.getExceptionExplanationText() != null &&
                                     !request.getExceptionExplanationText().isBlank();
            if (hasExplanation) {
                // Soft-block: Chấp nhận chuyển sang PENDING_COUNCIL_EXCEPTION để Hội đồng Trường xét
                dossier.setStatus(EmulationDossierStatus.PENDING_COUNCIL_EXCEPTION);
            } else {
                throw new AppException(
                        ErrorCode.CEILING_15_PERCENT_EXCEEDED,
                        String.format("Số lượng CSTĐCS đề xuất (%d) vượt quá chỉ tiêu trần 15%% quy định (%d chỉ tiêu từ %d thành viên đơn vị). Vui lòng điều chỉnh hoặc cung cấp văn bản giải trình đặc cách theo CV 882.",
                                cstdcsNominated, cstdcsQuota, memberCount(dept))
                );
            }
        } else {
            dossier.setStatus(EmulationDossierStatus.SUBMITTED);
        }

        dossier.setSubmittedAt(new Date());
        dossier.setSubmittedBy(actorPersonalId);
        dossier.setUpdatedBy(actorPersonalId);

        saveNominations(dossier, request.getNominations());
        EmulationDossier saved = dossierRepository.save(dossier);
        markUnitReviewed(period, dept);


        return toResponseDto(saved, dept, period);
    }

    @Override
    @Transactional
    public EmulationDossierResponseDto approveDossier(String id, String councilNote, String actorPersonalId) {
        EmulationDossier dossier = dossierRepository.findById(id)
                .orElseThrow(() -> new AppException(ErrorCode.EMULATION_DOSSIER_NOT_FOUND));

        dossier.setStatus(EmulationDossierStatus.COUNCIL_APPROVED);
        dossier.setCouncilNote(councilNote);
        dossier.setUpdatedBy(actorPersonalId);

        EmulationDossier saved = dossierRepository.save(dossier);
        Department dept = getDepartmentById(saved.getDepartmentId());
        return toResponseDto(saved, dept, saved.getPeriod());
    }

    @Override
    @Transactional
    public EmulationDossierResponseDto returnDossier(String id, String reason, String actorPersonalId) {
        EmulationDossier dossier = dossierRepository.findById(id)
                .orElseThrow(() -> new AppException(ErrorCode.EMULATION_DOSSIER_NOT_FOUND));

        dossier.setStatus(EmulationDossierStatus.RETURNED);
        dossier.setCouncilNote("TRẢ VỀ HỒ SƠ: " + reason);
        dossier.setUpdatedBy(actorPersonalId);

        EmulationDossier saved = dossierRepository.save(dossier);
        Department dept = getDepartmentById(saved.getDepartmentId());
        return toResponseDto(saved, dept, saved.getPeriod());
    }

    @Override
    @Transactional(readOnly = true)
    public List<EmulationDossierResponseDto> getDossiersByPeriod(String periodId) {
        EvaluationPeriod period = getPeriodById(periodId);
        List<EmulationDossier> list = dossierRepository.findByPeriodId(period.getId());
        return list.stream().map(d -> {
            Department dept = departmentRepository.findById(d.getDepartmentId()).orElse(null);
            return toResponseDto(d, dept, period);
        }).toList();
    }

    // ── Helper Logic ─────────────────────────────────────────────────────────

    private void updateFields(EmulationDossier dossier, EmulationDossierRequestDto req) {
        dossier.setProposalNumber(req.getProposalNumber());
        dossier.setProposalDate(req.getProposalDate());
        dossier.setUnitTitleProposed(req.getUnitTitleProposed() != null ? req.getUnitTitleProposed() : "NONE");
        dossier.setMeetingMinutesNumber(req.getMeetingMinutesNumber());
        dossier.setMeetingDate(req.getMeetingDate());
        dossier.setAttendeeCount(req.getAttendeeCount() != null ? req.getAttendeeCount() : 0);
        dossier.setAbsentCount(req.getAbsentCount() != null ? req.getAbsentCount() : 0);
        dossier.setHasExceptionExplanation(Boolean.TRUE.equals(req.getHasExceptionExplanation()));
        dossier.setExceptionExplanationText(req.getExceptionExplanationText());
        dossier.setExceptionAttachmentUrl(req.getExceptionAttachmentUrl());
        dossier.setScannedCollectiveReportUrl(req.getScannedCollectiveReportUrl());
        dossier.setScannedProposalUrl(req.getScannedProposalUrl());
        dossier.setScannedIndividualMinutesUrl(req.getScannedIndividualMinutesUrl());
        dossier.setScannedQualityMinutesUrl(req.getScannedQualityMinutesUrl());
        dossier.setScannedMinutesUrl(req.getScannedMinutesUrl());
        dossier.setScannedSummaryListUrl(req.getScannedSummaryListUrl());
        dossier.setCollectiveReportJson(req.getCollectiveReportJson());
    }

    /** The unit meeting has reviewed its staff once the unit submits its emulation dossier. */
    private void markUnitReviewed(EvaluationPeriod period, Department dept) {
        List<String> userIds = userRepository.findByDepartment_Id(dept.getId()).stream().map(User::getId).toList();
        if (userIds.isEmpty()) return;
        List<PersonalEvaluation> evals = personalEvaluationRepository.findByPeriodIdAndUserIdIn(period.getId(), userIds).stream()
                .filter(e -> e.getStatus() == PersonalEvaluationStatus.SUBMITTED || e.getStatus() == PersonalEvaluationStatus.PARTY_REVIEWED)
                .toList();
        evals.forEach(e -> e.setStatus(PersonalEvaluationStatus.UNIT_REVIEWED));
        personalEvaluationRepository.saveAll(evals);
    }

    // nominations cascade (ALL + orphanRemoval) with the dossier: saving them on their own failed for a dossier not yet persisted
    private void saveNominations(EmulationDossier dossier, List<EmulationNominationDto> dtoList) {
        dossier.getNominations().clear();

        if (dtoList == null || dtoList.isEmpty()) return;

        List<EmulationNomination> entities = new ArrayList<>();
        for (EmulationNominationDto dto : dtoList) {
            EmulationNomination nom = EmulationNomination.builder()
                    .dossier(dossier)
                    .userId(dto.getUserId())
                    .nominationType(dto.getNominationType() != null ? dto.getNominationType() : NominationType.INDIVIDUAL)
                    .awardTitle(dto.getAwardTitle())
                    .isRecommended(dto.getIsRecommended() != null ? dto.getIsRecommended() : true)
                    .voteCount(dto.getVoteCount() != null ? dto.getVoteCount() : 0)
                    .voteTotal(dto.getVoteTotal() != null ? dto.getVoteTotal() : 0)
                    .votePercentage(dto.getVotePercentage() != null ? dto.getVotePercentage() : 0.0)
                    .note(dto.getNote())
                    .build();
            entities.add(nom);
        }
        dossier.getNominations().addAll(entities);
    }

    private void refreshCeilingAndNominations(EmulationDossier dossier, EvaluationPeriod period, Department dept) {
        int totalLdtt = calculateEligibleLdtt(period, dept);
        int quota = EligibilityEngine.calculateUnitCstdcsCeiling(memberCount(dept), null);
        dossier.setTotalEligibleLdtt(totalLdtt);
        dossier.setCstdcsQuota(quota);

        List<User> staff = userRepository.findByDepartment_Id(dept.getId());
        List<String> userIds = staff.stream().map(User::getId).toList();
        List<PersonalEvaluation> evals = userIds.isEmpty() ? List.of() :
                personalEvaluationRepository.findByPeriodIdAndUserIdIn(period.getId(), userIds);

        Map<String, PersonalEvaluationStatus> statusMap = new HashMap<>();
        for (PersonalEvaluation ev : evals) {
            statusMap.put(ev.getUserId(), ev.getStatus());
        }

        // Bỏ các đề xuất thuộc về nhân sự đang có hồ sơ DRAFT hoặc RETURNED hoặc chưa nộp
        if (dossier.getNominations() != null && !dossier.getNominations().isEmpty()) {
            dossier.getNominations().removeIf(n -> {
                if (n.getUserId() == null) return false;
                PersonalEvaluationStatus st = statusMap.get(n.getUserId());
                return st == null || st == PersonalEvaluationStatus.DRAFT || st == PersonalEvaluationStatus.RETURNED;
            });
        }

        // Tự động nạp đề xuất cho các bản đánh giá hợp lệ (SUBMITTED, PARTY_REVIEWED, UNIT_REVIEWED, FINAL_APPROVED)
        // mà chưa có trong danh sách đề xuất
        if (!userIds.isEmpty()) {
            Set<String> existingNominatedUserIds = new HashSet<>();
            if (dossier.getNominations() != null) {
                for (EmulationNomination n : dossier.getNominations()) {
                    if (n.getUserId() != null) {
                        existingNominatedUserIds.add(n.getUserId());
                    }
                }
            }

            List<PersonalEvaluation> validEvals = evals.stream()
                    .filter(e -> e.getStatus() != null && e.getStatus() != PersonalEvaluationStatus.DRAFT && e.getStatus() != PersonalEvaluationStatus.RETURNED)
                    .filter(e -> !existingNominatedUserIds.contains(e.getUserId()))
                    .toList();

            List<EmulationNomination> newNoms = new ArrayList<>();
            for (PersonalEvaluation ev : validEvals) {
                User u = userRepository.findById(ev.getUserId()).orElse(null);
                if (u == null) continue;
                if (ev.getRegisteredTitlesJson() != null) {
                    if (ev.getRegisteredTitlesJson().contains("TITLE_LDTT_CN")) {
                        newNoms.add(EmulationNomination.builder()
                                .dossier(dossier)
                                .userId(u.getId())
                                .nominationType(NominationType.INDIVIDUAL)
                                .awardTitle("TITLE_LDTT_CN")
                                .isRecommended(true)
                                .voteCount(10)
                                .voteTotal(10)
                                .votePercentage(100.0)
                                .build());
                    }
                    boolean hasCstdcs = ev.getRegisteredTitlesJson().contains("TITLE_CSTĐCS") ||
                                        ev.getRegisteredTitlesJson().contains("TITLE_CSTDCS");
                    if (hasCstdcs) {
                        newNoms.add(EmulationNomination.builder()
                                .dossier(dossier)
                                .userId(u.getId())
                                .nominationType(NominationType.INDIVIDUAL)
                                .awardTitle("TITLE_CSTDCS")
                                .isRecommended(false)
                                .voteCount(0)
                                .voteTotal(0)
                                .votePercentage(0.0)
                                .build());
                    }
                }
            }
            if (!newNoms.isEmpty()) {
                nominationRepository.saveAll(newNoms);
                dossier.getNominations().addAll(newNoms);
            }
        }

        applyCstdcsVote(dossier, period, dept, evals);

        long cstdcsCount = dossier.getNominations().stream()
                .filter(n -> "TITLE_CSTĐCS".equalsIgnoreCase(n.getAwardTitle()) || "TITLE_CSTDCS".equalsIgnoreCase(n.getAwardTitle()))
                .filter(n -> Boolean.TRUE.equals(n.getIsRecommended()))
                .count();
        dossier.setCstdcsNominatedCount((int) cstdcsCount);
        dossier.setIsCeilingExceeded(cstdcsCount > quota);
    }

    /** Copies the unit meeting's CSTĐCS vote (round 2) onto the CSTĐCS nominations once it is closed. */
    private void applyCstdcsVote(EmulationDossier dossier, EvaluationPeriod period, Department dept, List<PersonalEvaluation> evals) {
        var round2 = voteSessionRepository.findFirstByPeriodIdAndDepartmentIdAndKindOrderByCreatedAtDesc(
                period.getId(), dept.getId(), fit.iuh.evaluation.voting.entity.enums.VoteSessionKind.UNIT_CSTDCS);
        if (round2.isEmpty() || round2.get().getStatus() == fit.iuh.evaluation.voting.entity.enums.VoteSessionStatus.OPENED) return;
        Map<String, String> userByEval = new HashMap<>();
        for (PersonalEvaluation ev : evals) userByEval.put(ev.getId(), ev.getUserId());
        Map<String, fit.iuh.evaluation.voting.entity.VoteCandidate> byUser = new HashMap<>();
        for (var c : voteCandidateRepository.findBySessionIdOrderByOrderIndexAsc(round2.get().getId())) {
            String userId = userByEval.get(c.getEvaluationId());
            if (userId != null) byUser.put(userId, c);
        }
        int cast = round2.get().getTotalParticipatedVoters() == null ? 0 : round2.get().getTotalParticipatedVoters();
        for (EmulationNomination n : dossier.getNominations()) {
            if (!"TITLE_CSTDCS".equalsIgnoreCase(n.getAwardTitle()) && !"TITLE_CSTĐCS".equalsIgnoreCase(n.getAwardTitle())) continue;
            var c = byUser.get(n.getUserId());
            int agree = c == null || c.getAgreeVotes() == null ? 0 : c.getAgreeVotes();
            n.setVoteCount(agree);
            n.setVoteTotal(cast);
            n.setVotePercentage(cast == 0 ? 0.0 : Math.round(agree * 10000.0 / cast) / 100.0);
            n.setIsRecommended(c != null && Boolean.TRUE.equals(c.getIsPassed()));
        }
    }

    /** CSTĐCS quota base: active members of the unit (quota = 15% of them, rounded down). */
    private int memberCount(Department dept) {
        return (int) userRepository.findByDepartment_Id(dept.getId()).stream().filter(u -> !u.isDisabled()).count();
    }

    private int calculateEligibleLdtt(EvaluationPeriod period, Department dept) {
        List<User> staff = userRepository.findByDepartment_Id(dept.getId());
        List<String> userIds = staff.stream().map(User::getId).toList();
        if (userIds.isEmpty()) return 0;

        List<PersonalEvaluation> evals = personalEvaluationRepository.findByPeriodIdAndUserIdIn(period.getId(), userIds);
        return (int) evals.stream()
                .filter(e -> e.getStatus() != null && e.getStatus() != PersonalEvaluationStatus.DRAFT && e.getStatus() != PersonalEvaluationStatus.RETURNED)
                .filter(e -> {
                    AnnualEvaluationRating r = e.getUnitRating() != null ? e.getUnitRating() : e.getSelfRating();
                    return r == AnnualEvaluationRating.HOAN_THANH_TOT_NHIEM_VU || r == AnnualEvaluationRating.HOAN_THANH_XUAT_SAC_NHIEM_VU;
                })
                .filter(e -> e.getRegisteredTitlesJson() != null && e.getRegisteredTitlesJson().contains("TITLE_LDTT_CN"))
                .count();
    }

    private EmulationDossierResponseDto toResponseDto(EmulationDossier d, Department dept, EvaluationPeriod period) {
        List<EmulationNominationDto> nomDtos = d.getNominations().stream().map(n -> {
            User u = n.getUserId() != null ? userRepository.findById(n.getUserId()).orElse(null) : null;
            return EmulationNominationDto.builder()
                    .id(n.getId())
                    .userId(n.getUserId())
                    .userFullName(u != null ? u.getFullName() : (n.getNominationType() == NominationType.COLLECTIVE ? dept.getDepartmentName() : "—"))
                    .personalId(u != null ? u.getPersonalId() : "")
                    .nominationType(n.getNominationType())
                    .awardTitle(n.getAwardTitle())
                    .isRecommended(n.getIsRecommended())
                    .voteCount(n.getVoteCount())
                    .voteTotal(n.getVoteTotal())
                    .votePercentage(n.getVotePercentage())
                    .note(n.getNote())
                    .build();
        }).toList();

        return EmulationDossierResponseDto.builder()
                .id(d.getId())
                .periodId(period != null ? period.getId() : null)
                .academicYear(period != null ? period.getAcademicYear() : null)
                .periodName(period != null ? period.getName() : null)
                .departmentId(dept != null ? dept.getId() : d.getDepartmentId())
                .departmentName(dept != null ? dept.getDepartmentName() : "")
                .status(d.getStatus())
                .proposalNumber(d.getProposalNumber())
                .proposalDate(d.getProposalDate())
                .unitTitleProposed(d.getUnitTitleProposed())
                .meetingMinutesNumber(d.getMeetingMinutesNumber())
                .meetingDate(d.getMeetingDate())
                .attendeeCount(d.getAttendeeCount())
                .absentCount(d.getAbsentCount())
                .totalEligibleLdtt(d.getTotalEligibleLdtt())
                .cstdcsQuota(d.getCstdcsQuota())
                .cstdcsNominatedCount(d.getCstdcsNominatedCount())
                .isCeilingExceeded(d.getIsCeilingExceeded())
                .hasExceptionExplanation(d.getHasExceptionExplanation())
                .exceptionExplanationText(d.getExceptionExplanationText())
                .exceptionAttachmentUrl(d.getExceptionAttachmentUrl())
                .scannedCollectiveReportUrl(d.getScannedCollectiveReportUrl())
                .scannedProposalUrl(d.getScannedProposalUrl())
                .scannedIndividualMinutesUrl(d.getScannedIndividualMinutesUrl())
                .scannedQualityMinutesUrl(d.getScannedQualityMinutesUrl())
                .scannedMinutesUrl(d.getScannedMinutesUrl())
                .scannedSummaryListUrl(d.getScannedSummaryListUrl())
                .collectiveReportJson(d.getCollectiveReportJson())
                .councilNote(d.getCouncilNote())
                .nominations(nomDtos)
                .version(d.getVersion())
                .submittedAt(d.getSubmittedAt())
                .submittedBy(d.getSubmittedBy())
                .createdAt(d.getCreatedAt())
                .updatedAt(d.getUpdatedAt())
                .build();
    }

    private EvaluationPeriod getPeriodById(String id) {
        return periodRepository.findById(id)
                .orElseThrow(() -> new AppException(ErrorCode.PERIOD_NOT_FOUND));
    }

    private Department getDepartmentById(String id) {
        return departmentRepository.findById(id)
                .orElseThrow(() -> new AppException(ErrorCode.DEPARTMENT_NOT_EXISTED));
    }
}

