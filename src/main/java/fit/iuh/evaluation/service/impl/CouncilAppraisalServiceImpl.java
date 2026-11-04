package fit.iuh.evaluation.service.impl;

import fit.iuh.evaluation.audit.AuditLogService;
import fit.iuh.evaluation.dto.*;
import fit.iuh.evaluation.entity.*;
import fit.iuh.evaluation.entity.enums.CouncilReviewStatus;
import fit.iuh.evaluation.entity.enums.EmulationDecisionStatus;
import fit.iuh.evaluation.entity.enums.EmulationDossierStatus;
import fit.iuh.evaluation.entity.enums.NominationType;
import fit.iuh.evaluation.entity.enums.PeriodStatus;
import fit.iuh.evaluation.repository.*;
import fit.iuh.evaluation.service.CouncilAppraisalService;
import fit.iuh.shared.entity.Department;
import fit.iuh.shared.entity.User;
import fit.iuh.shared.exception.AppException;
import fit.iuh.shared.exception.ErrorCode;
import fit.iuh.shared.repository.department.DepartmentRepository;
import fit.iuh.shared.repository.user.UserRepository;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.*;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class CouncilAppraisalServiceImpl implements CouncilAppraisalService {

    EvaluationPeriodRepository periodRepository;
    EmulationDossierRepository dossierRepository;
    EmulationNominationRepository nominationRepository;
    CouncilReviewRepository councilReviewRepository;
    PaperBallotResultRepository paperBallotRepository;
    EmulationDecisionRepository decisionRepository;
    UserRepository userRepository;
    DepartmentRepository departmentRepository;
    AuditLogService auditLogService;

    @Override
    @Transactional(readOnly = true)
    public CouncilAppraisalSummaryDto getAppraisalSummary(String periodId) {
        EvaluationPeriod period = periodRepository.findById(periodId)
                .orElseThrow(() -> new AppException(ErrorCode.PERIOD_NOT_FOUND));

        List<EmulationDossier> dossiers = dossierRepository.findByPeriodId(periodId);
        List<Department> allDepts = departmentRepository.findAll();
        Map<String, Department> deptMap = allDepts.stream()
                .collect(Collectors.toMap(Department::getId, d -> d, (d1, d2) -> d1));

        // Hồ sơ hợp lệ đã nộp lên Trường (bỏ qua bản DRAFT)
        List<EmulationDossier> submittedDossiers = dossiers.stream()
                .filter(d -> d.getStatus() != EmulationDossierStatus.DRAFT)
                .toList();

        // 1. Tổng số LĐTT toàn trường
        int totalLdttAllSchool = submittedDossiers.stream()
                .mapToInt(EmulationDossier::getTotalEligibleLdtt)
                .sum();

        // 2. Trần 20% CSTĐCS toàn trường theo CV 882 (Floor)
        int schoolCstdcsCeiling = (totalLdttAllSchool * 20) / 100;

        // 3. Tổng số CSTĐCS các đơn vị đề xuất
        int totalCstdcsNominatedAllSchool = submittedDossiers.stream()
                .mapToInt(EmulationDossier::getCstdcsNominatedCount)
                .sum();

        boolean isSchoolCeilingExceeded = totalCstdcsNominatedAllSchool > schoolCstdcsCeiling;

        // 4. Chi tiết từng đơn vị
        List<CouncilAppraisalSummaryDto.DepartmentAppraisalItemDto> deptItems = new ArrayList<>();
        for (EmulationDossier d : dossiers) {
            Department dept = deptMap.get(d.getDepartmentId());
            String deptName = dept != null ? dept.getDepartmentName() : "Đơn vị ID " + d.getDepartmentId();

            CouncilReview review = councilReviewRepository.findByDossierId(d.getId()).orElse(null);
            CouncilReviewResponseDto reviewDto = review != null ? toCouncilReviewResponseDto(review) : null;

            List<EmulationNomination> noms = nominationRepository.findByDossierId(d.getId());
            List<EmulationNominationDto> nomDtos = noms.stream().map(n -> {
                String fullName = "";
                String personalId = "";
                if (n.getUserId() != null) {
                    User u = userRepository.findById(n.getUserId()).orElse(null);
                    if (u != null) {
                        fullName = u.getFullName();
                        personalId = u.getPersonalId();
                    }
                }
                return EmulationNominationDto.builder()
                        .id(n.getId())
                        .userId(n.getUserId())
                        .userFullName(fullName)
                        .personalId(personalId)
                        .nominationType(n.getNominationType())
                        .awardTitle(n.getAwardTitle())
                        .isRecommended(n.getIsRecommended())
                        .voteCount(n.getVoteCount())
                        .voteTotal(n.getVoteTotal())
                        .votePercentage(n.getVotePercentage())
                        .note(n.getNote())
                        .build();
            }).toList();

            deptItems.add(CouncilAppraisalSummaryDto.DepartmentAppraisalItemDto.builder()
                    .departmentId(d.getDepartmentId())
                    .departmentName(deptName)
                    .dossierId(d.getId())
                    .status(d.getStatus())
                    .proposalNumber(d.getProposalNumber())
                    .proposalDate(d.getProposalDate())
                    .meetingMinutesNumber(d.getMeetingMinutesNumber())
                    .meetingDate(d.getMeetingDate())
                    .totalEligibleLdtt(d.getTotalEligibleLdtt())
                    .cstdcsQuota(d.getCstdcsQuota())
                    .cstdcsNominatedCount(d.getCstdcsNominatedCount())
                    .isCeilingExceeded(d.getIsCeilingExceeded())
                    .hasExceptionExplanation(d.getHasExceptionExplanation())
                    .exceptionExplanationText(d.getExceptionExplanationText())
                    .exceptionAttachmentUrl(d.getExceptionAttachmentUrl())
                    .scannedProposalUrl(d.getScannedProposalUrl())
                    .scannedMinutesUrl(d.getScannedMinutesUrl())
                    .councilReview(reviewDto)
                    .nominations(nomDtos)
                    .build());
        }

        // Ưu tiên đưa các đơn vị cảnh báo vượt trần hoặc chờ xét duyệt đặc cách lên đầu
        deptItems.sort((a, b) -> {
            boolean aAlert = Boolean.TRUE.equals(a.getIsCeilingExceeded()) || a.getStatus() == EmulationDossierStatus.PENDING_COUNCIL_EXCEPTION;
            boolean bAlert = Boolean.TRUE.equals(b.getIsCeilingExceeded()) || b.getStatus() == EmulationDossierStatus.PENDING_COUNCIL_EXCEPTION;
            if (aAlert && !bAlert) return -1;
            if (!aAlert && bAlert) return 1;
            return a.getDepartmentName().compareToIgnoreCase(b.getDepartmentName());
        });

        return CouncilAppraisalSummaryDto.builder()
                .periodId(periodId)
                .academicYear(period.getAcademicYear())
                .periodName(period.getName())
                .totalDepartments(allDepts.size())
                .totalDossiersSubmitted(submittedDossiers.size())
                .totalEligibleLdttAllSchool(totalLdttAllSchool)
                .schoolCstdcsCeiling(schoolCstdcsCeiling)
                .totalCstdcsNominatedAllSchool(totalCstdcsNominatedAllSchool)
                .isSchoolCeilingExceeded(isSchoolCeilingExceeded)
                .departments(deptItems)
                .build();
    }

    @Override
    @Transactional
    public CouncilReviewResponseDto reviewDossier(CouncilReviewRequestDto request, String actorPersonalId) {
        EmulationDossier dossier = dossierRepository.findById(request.getDossierId())
                .orElseThrow(() -> new AppException(ErrorCode.EMULATION_DOSSIER_NOT_FOUND));

        User actor = userRepository.findByPersonalId(actorPersonalId)
                .or(() -> userRepository.findById(actorPersonalId))
                .orElse(null);

        CouncilReview review = councilReviewRepository.findByDossierId(dossier.getId())
                .orElseGet(() -> CouncilReview.builder()
                        .dossier(dossier)
                        .period(dossier.getPeriod())
                        .departmentId(dossier.getDepartmentId())
                        .build());

        review.setReviewerId(actor != null ? actor.getId() : actorPersonalId);
        review.setReviewerName(actor != null ? actor.getFullName() : actorPersonalId);
        review.setReviewStatus(request.getReviewStatus());
        review.setComments(request.getComments());
        review.setIsExceptionAccepted(Boolean.TRUE.equals(request.getIsExceptionAccepted()));
        review.setExceptionReason(request.getExceptionReason());
        review.setReviewedAt(new Date());
        review.setUpdatedBy(actorPersonalId);

        // Cập nhật trạng thái hồ sơ thi đua theo quyết định của Hội đồng
        if (request.getReviewStatus() == CouncilReviewStatus.APPROVED) {
            dossier.setStatus(EmulationDossierStatus.COUNCIL_APPROVED);
            dossier.setCouncilNote(StringUtils.hasText(request.getComments()) ? request.getComments() : "Hội đồng cấp Trường đã thẩm định thông qua");
        } else if (request.getReviewStatus() == CouncilReviewStatus.EXCEPTION_ACCEPTED) {
            dossier.setStatus(EmulationDossierStatus.COUNCIL_APPROVED);
            dossier.setCouncilNote("Hội đồng chấp thuận đề xuất đặc cách: " + (StringUtils.hasText(request.getExceptionReason()) ? request.getExceptionReason() : request.getComments()));
        } else if (request.getReviewStatus() == CouncilReviewStatus.RETURNED) {
            dossier.setStatus(EmulationDossierStatus.RETURNED);
            dossier.setCouncilNote("Yêu cầu đơn vị điều chỉnh hồ sơ: " + request.getComments());
        } else if (request.getReviewStatus() == CouncilReviewStatus.REJECTED) {
            dossier.setStatus(EmulationDossierStatus.RETURNED);
            dossier.setCouncilNote("Hội đồng không phê duyệt hồ sơ: " + request.getComments());
        }

        dossierRepository.save(dossier);
        CouncilReview savedReview = councilReviewRepository.save(review);

        auditLogService.logAction(
                actorPersonalId,
                "ADMIN_TCHC",
                "COUNCIL_REVIEW_DOSSIER",
                "EmulationDossier",
                dossier.getId(),
                "127.0.0.1",
                "Backend-Service",
                "{\"status\":\"" + request.getReviewStatus() + "\",\"comments\":\"" + request.getComments() + "\"}"
        );

        return toCouncilReviewResponseDto(savedReview);
    }

    @Override
    @Transactional
    public List<PaperBallotResultDto> recordPaperBallotResults(String periodId, List<PaperBallotResultDto> items, String actorPersonalId) {
        EvaluationPeriod period = periodRepository.findById(periodId)
                .orElseThrow(() -> new AppException(ErrorCode.PERIOD_NOT_FOUND));

        List<PaperBallotResultDto> savedList = new ArrayList<>();
        for (PaperBallotResultDto dto : items) {
            PaperBallotResult entity = null;
            if (StringUtils.hasText(dto.getNominationId())) {
                entity = paperBallotRepository.findByNominationId(dto.getNominationId()).orElse(null);
            }
            if (entity == null) {
                entity = PaperBallotResult.builder()
                        .period(period)
                        .departmentId(dto.getDepartmentId())
                        .nomineeName(dto.getNomineeName())
                        .awardTitle(dto.getAwardTitle())
                        .build();
                if (StringUtils.hasText(dto.getNominationId())) {
                    nominationRepository.findById(dto.getNominationId()).ifPresent(entity::setNomination);
                }
                if (StringUtils.hasText(dto.getUserId())) {
                    entity.setUserId(dto.getUserId());
                }
            }

            int total = dto.getTotalVotes() != null ? dto.getTotalVotes() : 0;
            int agree = dto.getAgreeVotes() != null ? dto.getAgreeVotes() : 0;
            int disagree = dto.getDisagreeVotes() != null ? dto.getDisagreeVotes() : Math.max(0, total - agree);
            double ratio = total > 0 ? ((double) agree / total) * 100.0 : 0.0;

            entity.setTotalVotes(total);
            entity.setAgreeVotes(agree);
            entity.setDisagreeVotes(disagree);
            entity.setVoteRatio(Math.round(ratio * 10.0) / 10.0);
            entity.setIsPassed(ratio >= 50.0);
            entity.setBallotScanUrl(dto.getBallotScanUrl());
            entity.setMeetingDate(dto.getMeetingDate() != null ? dto.getMeetingDate() : new Date());
            entity.setNote(dto.getNote());
            entity.setCreatedBy(actorPersonalId);

            PaperBallotResult saved = paperBallotRepository.save(entity);
            savedList.add(toPaperBallotResultDto(saved));
        }

        auditLogService.logAction(
                actorPersonalId,
                "ADMIN_TCHC",
                "RECORD_PAPER_BALLOT_RESULTS",
                "EvaluationPeriod",
                periodId,
                "127.0.0.1",
                "Backend-Service",
                "{\"count\":" + savedList.size() + "}"
        );

        return savedList;
    }

    @Override
    @Transactional(readOnly = true)
    public List<PaperBallotResultDto> getPaperBallotResults(String periodId) {
        List<PaperBallotResult> list = paperBallotRepository.findByPeriodId(periodId);
        return list.stream().map(this::toPaperBallotResultDto).toList();
    }

    @Override
    @Transactional
    public EmulationDecisionResponseDto issueEmulationDecision(EmulationDecisionRequestDto request, String actorPersonalId) {
        if (decisionRepository.existsByPeriodId(request.getPeriodId())) {
            throw new AppException(ErrorCode.DECISION_ALREADY_ISSUED);
        }

        EvaluationPeriod period = periodRepository.findById(request.getPeriodId())
                .orElseThrow(() -> new AppException(ErrorCode.PERIOD_NOT_FOUND));

        // Thu thập toàn bộ các đề xuất đã được đơn vị nộp
        List<EmulationDossier> dossiers = dossierRepository.findByPeriodId(period.getId());
        List<EmulationNomination> allNominations = new ArrayList<>();
        for (EmulationDossier d : dossiers) {
            allNominations.addAll(nominationRepository.findByDossierId(d.getId()));
        }

        // Lọc danh sách cá nhân và tập thể trúng danh hiệu
        // Tiêu chuẩn: Đã được đề xuất (isRecommended=true) và không bị từ chối
        int countLdtt = 0;
        int countCstdcs = 0;
        int countCollective = 0;

        List<EmulationNominationDto> awardedIndividuals = new ArrayList<>();
        List<EmulationNominationDto> awardedCollectives = new ArrayList<>();

        for (EmulationNomination nom : allNominations) {
            if (!Boolean.TRUE.equals(nom.getIsRecommended())) continue;

            String title = nom.getAwardTitle() != null ? nom.getAwardTitle() : "";
            if (title.contains("CSTDCS")) {
                countCstdcs++;
            } else if (title.contains("LDTT")) {
                countLdtt++;
            }

            String fullName = "";
            String personalId = "";
            if (nom.getUserId() != null) {
                User u = userRepository.findById(nom.getUserId()).orElse(null);
                if (u != null) {
                    fullName = u.getFullName();
                    personalId = u.getPersonalId();
                }
            }

            EmulationNominationDto nomDto = EmulationNominationDto.builder()
                    .id(nom.getId())
                    .userId(nom.getUserId())
                    .userFullName(fullName)
                    .personalId(personalId)
                    .nominationType(nom.getNominationType())
                    .awardTitle(nom.getAwardTitle())
                    .isRecommended(nom.getIsRecommended())
                    .voteCount(nom.getVoteCount())
                    .voteTotal(nom.getVoteTotal())
                    .votePercentage(nom.getVotePercentage())
                    .note(nom.getNote())
                    .build();

            if (nom.getNominationType() == NominationType.COLLECTIVE) {
                countCollective++;
                awardedCollectives.add(nomDto);
            } else {
                awardedIndividuals.add(nomDto);
            }
        }

        // Tạo quyết định khen thưởng
        EmulationDecision decision = EmulationDecision.builder()
                .period(period)
                .decisionNumber(request.getDecisionNumber())
                .signDate(request.getSignDate())
                .signerName(request.getSignerName())
                .signerTitle(StringUtils.hasText(request.getSignerTitle()) ? request.getSignerTitle() : "Hiệu trưởng")
                .documentUrl(request.getDocumentUrl())
                .summary(request.getSummary())
                .totalLdttCount(countLdtt)
                .totalCstdcsCount(countCstdcs)
                .totalCollectiveCount(countCollective)
                .status(EmulationDecisionStatus.ISSUED)
                .issuedAt(new Date())
                .createdBy(actorPersonalId)
                .build();

        EmulationDecision savedDecision = decisionRepository.save(decision);

        // Khép kín chu trình: Cập nhật toàn bộ hồ sơ thi đua sang COUNCIL_APPROVED và đóng/lưu trữ đợt
        for (EmulationDossier d : dossiers) {
            if (d.getStatus() != EmulationDossierStatus.DRAFT) {
                d.setStatus(EmulationDossierStatus.COUNCIL_APPROVED);
            }
        }
        dossierRepository.saveAll(dossiers);

        // Chuyển trạng thái đợt sang ARCHIVED (Lưu trữ lịch sử) theo kịch bản Case 4.2.1
        period.setStatus(PeriodStatus.ARCHIVED);
        periodRepository.save(period);

        auditLogService.logAction(
                actorPersonalId,
                "ADMIN",
                "ISSUE_EMULATION_DECISION",
                "EmulationDecision",
                savedDecision.getId(),
                "127.0.0.1",
                "Backend-Service",
                "{\"decisionNumber\":\"" + request.getDecisionNumber() + "\",\"ldtt\":" + countLdtt + ",\"cstdcs\":" + countCstdcs + "}"
        );

        return toEmulationDecisionResponseDto(savedDecision, period, awardedIndividuals, awardedCollectives);
    }

    @Override
    @Transactional(readOnly = true)
    public EmulationDecisionResponseDto getEmulationDecision(String periodId) {
        EmulationDecision decision = decisionRepository.findByPeriodId(periodId)
                .orElseThrow(() -> new AppException(ErrorCode.EMULATION_DECISION_NOT_FOUND));

        EvaluationPeriod period = decision.getPeriod();
        List<EmulationDossier> dossiers = dossierRepository.findByPeriodId(periodId);
        List<EmulationNominationDto> awardedIndividuals = new ArrayList<>();
        List<EmulationNominationDto> awardedCollectives = new ArrayList<>();

        for (EmulationDossier d : dossiers) {
            for (EmulationNomination nom : nominationRepository.findByDossierId(d.getId())) {
                if (!Boolean.TRUE.equals(nom.getIsRecommended())) continue;

                String fullName = "";
                String personalId = "";
                if (nom.getUserId() != null) {
                    User u = userRepository.findById(nom.getUserId()).orElse(null);
                    if (u != null) {
                        fullName = u.getFullName();
                        personalId = u.getPersonalId();
                    }
                }

                EmulationNominationDto dto = EmulationNominationDto.builder()
                        .id(nom.getId())
                        .userId(nom.getUserId())
                        .userFullName(fullName)
                        .personalId(personalId)
                        .nominationType(nom.getNominationType())
                        .awardTitle(nom.getAwardTitle())
                        .isRecommended(nom.getIsRecommended())
                        .voteCount(nom.getVoteCount())
                        .voteTotal(nom.getVoteTotal())
                        .votePercentage(nom.getVotePercentage())
                        .note(nom.getNote())
                        .build();

                if (nom.getNominationType() == NominationType.COLLECTIVE) {
                    awardedCollectives.add(dto);
                } else {
                    awardedIndividuals.add(dto);
                }
            }
        }

        return toEmulationDecisionResponseDto(decision, period, awardedIndividuals, awardedCollectives);
    }

    // --- Private mappers ---

    private CouncilReviewResponseDto toCouncilReviewResponseDto(CouncilReview r) {
        return CouncilReviewResponseDto.builder()
                .id(r.getId())
                .dossierId(r.getDossier().getId())
                .periodId(r.getPeriod().getId())
                .departmentId(r.getDepartmentId())
                .reviewerId(r.getReviewerId())
                .reviewerName(r.getReviewerName())
                .reviewStatus(r.getReviewStatus())
                .comments(r.getComments())
                .isExceptionAccepted(r.getIsExceptionAccepted())
                .exceptionReason(r.getExceptionReason())
                .reviewedAt(r.getReviewedAt())
                .createdAt(r.getCreatedAt())
                .build();
    }

    private PaperBallotResultDto toPaperBallotResultDto(PaperBallotResult b) {
        String deptName = "";
        if (StringUtils.hasText(b.getDepartmentId())) {
            Department d = departmentRepository.findById(b.getDepartmentId()).orElse(null);
            if (d != null) deptName = d.getDepartmentName();
        }
        return PaperBallotResultDto.builder()
                .id(b.getId())
                .periodId(b.getPeriod().getId())
                .nominationId(b.getNomination() != null ? b.getNomination().getId() : null)
                .userId(b.getUserId())
                .departmentId(b.getDepartmentId())
                .departmentName(deptName)
                .nomineeName(b.getNomineeName())
                .awardTitle(b.getAwardTitle())
                .totalVotes(b.getTotalVotes())
                .agreeVotes(b.getAgreeVotes())
                .disagreeVotes(b.getDisagreeVotes())
                .voteRatio(b.getVoteRatio())
                .isPassed(b.getIsPassed())
                .ballotScanUrl(b.getBallotScanUrl())
                .meetingDate(b.getMeetingDate())
                .note(b.getNote())
                .createdAt(b.getCreatedAt())
                .build();
    }

    private EmulationDecisionResponseDto toEmulationDecisionResponseDto(
            EmulationDecision d, EvaluationPeriod p,
            List<EmulationNominationDto> ind, List<EmulationNominationDto> col) {
        return EmulationDecisionResponseDto.builder()
                .id(d.getId())
                .periodId(p.getId())
                .academicYear(p.getAcademicYear())
                .periodName(p.getName())
                .decisionNumber(d.getDecisionNumber())
                .signDate(d.getSignDate())
                .signerName(d.getSignerName())
                .signerTitle(d.getSignerTitle())
                .documentUrl(d.getDocumentUrl())
                .summary(d.getSummary())
                .totalLdttCount(d.getTotalLdttCount())
                .totalCstdcsCount(d.getTotalCstdcsCount())
                .totalCollectiveCount(d.getTotalCollectiveCount())
                .status(d.getStatus())
                .issuedAt(d.getIssuedAt())
                .createdAt(d.getCreatedAt())
                .awardedIndividuals(ind)
                .awardedCollectives(col)
                .build();
    }
}
