package fit.iuh.evaluation.voting.service.impl;

import fit.iuh.evaluation.entity.EvaluationPeriod;
import fit.iuh.evaluation.repository.EmulationDossierRepository;
import fit.iuh.evaluation.repository.EmulationNominationRepository;
import fit.iuh.evaluation.repository.EvaluationPeriodRepository;
import fit.iuh.evaluation.voting.dto.*;
import fit.iuh.evaluation.voting.entity.*;
import fit.iuh.evaluation.voting.entity.enums.VoteChoice;
import fit.iuh.evaluation.voting.entity.enums.VoteSessionStatus;
import fit.iuh.evaluation.voting.entity.enums.VoteSessionKind;
import fit.iuh.evaluation.engine.EligibilityEngine;
import fit.iuh.evaluation.engine.enums.AnnualEvaluationRating;
import fit.iuh.evaluation.entity.PersonalEvaluation;
import fit.iuh.evaluation.entity.enums.PersonalEvaluationStatus;
import fit.iuh.evaluation.voting.repository.*;
import fit.iuh.evaluation.voting.service.VotingService;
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

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
@Slf4j
public class VotingServiceImpl implements VotingService {

    VoteSessionRepository sessionRepository;
    VoteCandidateRepository candidateRepository;
    VoteParticipationRepository participationRepository;
    BallotRepository ballotRepository;
    EvaluationPeriodRepository periodRepository;
    EmulationDossierRepository dossierRepository;
    EmulationNominationRepository nominationRepository;
    DepartmentRepository departmentRepository;
    UserRepository userRepository;
    fit.iuh.evaluation.repository.PersonalEvaluationRepository evaluationRepository;

    @Override
    @Transactional
    public VoteSessionResponseDto createSession(CreateVoteSessionRequest request, String actorId) {
        EvaluationPeriod period = periodRepository.findById(request.getPeriodId())
                .orElseThrow(() -> new AppException(ErrorCode.UNCATEGORIZED_EXCEPTION, "Không tìm thấy đợt đánh giá: " + request.getPeriodId()));

        Integer totalEligible = request.getTotalEligibleVoters();
        if (totalEligible == null || totalEligible <= 0) {
            // Mặc định quy mô Hội đồng cấp Trường là 15 thành viên theo quy chế IUH
            totalEligible = 15;
        }

        BigDecimal passRatio = request.getPassingRatio() != null ? request.getPassingRatio() : new BigDecimal("84.00");

        VoteSession session = VoteSession.builder()
                .periodId(period.getId())
                .title(request.getTitle())
                .academicYear(request.getAcademicYear() != null ? request.getAcademicYear() : period.getAcademicYear())
                .status(VoteSessionStatus.CREATED)
                .totalEligibleVoters(totalEligible)
                .totalParticipatedVoters(0)
                .passingRatio(passRatio)
                .createdBy(actorId)
                .createdAt(new Date())
                .note(request.getNote())
                .build();

        session = sessionRepository.save(session);

        // Nạp ứng viên: Tìm các đề xuất CSTĐCS trong đợt
        List<VoteCandidate> candidates = new ArrayList<>();
        int orderIndex = 1;

        if (request.getNominationIds() != null && !request.getNominationIds().isEmpty()) {
            var nominations = nominationRepository.findAllById(request.getNominationIds());
            for (var nom : nominations) {
                User u = nom.getUserId() != null ? userRepository.findById(nom.getUserId()).orElse(null) : null;
                String fullName = u != null ? u.getFullName() : "Cán bộ";
                String personalId = u != null ? u.getPersonalId() : (nom.getUserId() != null ? nom.getUserId() : "CB" + orderIndex);
                String deptId = nom.getDossier() != null ? nom.getDossier().getDepartmentId() : null;
                String deptName = "";
                if (deptId != null) {
                    var dept = departmentRepository.findById(deptId).orElse(null);
                    deptName = dept != null ? dept.getDepartmentName() : "";
                }

                candidates.add(VoteCandidate.builder()
                        .session(session)
                        .nominationId(nom.getId())
                        .nomineeId(personalId)
                        .nomineeName(fullName)
                        .departmentId(deptId)
                        .departmentName(deptName)
                        .awardTitle(nom.getAwardTitle() != null ? nom.getAwardTitle() : "CHIEN_SI_THI_DUA_CO_SO")
                        .orderIndex(orderIndex++)
                        .build());
            }
        } else {
            var dossiers = dossierRepository.findByPeriodId(period.getId());
            for (var d : dossiers) {
                String deptId = d.getDepartmentId();
                String deptName = "";
                if (deptId != null) {
                    var dept = departmentRepository.findById(deptId).orElse(null);
                    deptName = dept != null ? dept.getDepartmentName() : "";
                }
                var noms = nominationRepository.findByDossierId(d.getId());
                for (var nom : noms) {
                    if (("CHIEN_SI_THI_DUA_CO_SO".equalsIgnoreCase(nom.getAwardTitle()) || "TITLE_CSTDCS".equalsIgnoreCase(nom.getAwardTitle()))
                            && Boolean.TRUE.equals(nom.getIsRecommended())) {
                        User u = nom.getUserId() != null ? userRepository.findById(nom.getUserId()).orElse(null) : null;
                        String fullName = u != null ? u.getFullName() : "Cán bộ";
                        String personalId = u != null ? u.getPersonalId() : nom.getUserId();

                        candidates.add(VoteCandidate.builder()
                                .session(session)
                                .nominationId(nom.getId())
                                .nomineeId(personalId != null ? personalId : "CB" + orderIndex)
                                .nomineeName(fullName)
                                .departmentId(deptId)
                                .departmentName(deptName)
                                .awardTitle(nom.getAwardTitle())
                                .orderIndex(orderIndex++)
                                .build());
                    }
                }
            }
        }

        candidateRepository.saveAll(candidates);
        session.setCandidates(candidates);


        return toResponseDto(session, actorId);
    }

    @Override
    @Transactional(readOnly = true)
    public List<VoteSessionResponseDto> getSessions(String periodId, String actorId) {
        List<VoteSession> sessions;
        if (periodId != null && !periodId.trim().isEmpty()) {
            sessions = sessionRepository.findByPeriodIdOrderByCreatedAtDesc(periodId);
        } else {
            sessions = sessionRepository.findAllByOrderByCreatedAtDesc();
        }
        sessions = sessions.stream().filter(s -> s.getDepartmentId() == null).toList();
        return sessions.stream().map(s -> toResponseDto(s, actorId)).collect(Collectors.toList());
    }

    @Override
    @Transactional(readOnly = true)
    public VoteSessionResponseDto getSessionDetail(String sessionId, String actorId) {
        VoteSession session = sessionRepository.findById(sessionId)
                .orElseThrow(() -> new AppException(ErrorCode.UNCATEGORIZED_EXCEPTION, "Không tìm thấy phiên bỏ phiếu: " + sessionId));
        return toResponseDto(session, actorId);
    }

    @Override
    @Transactional
    public VoteSessionResponseDto openSession(String sessionId, String actorId) {
        VoteSession session = sessionRepository.findById(sessionId)
                .orElseThrow(() -> new AppException(ErrorCode.UNCATEGORIZED_EXCEPTION, "Không tìm thấy phiên bỏ phiếu: " + sessionId));

        if (session.getStatus() != VoteSessionStatus.CREATED) {
            throw new AppException(ErrorCode.UNCATEGORIZED_EXCEPTION, "Phiên bỏ phiếu chỉ có thể mở khi ở trạng thái CREATED. Trạng thái hiện tại: " + session.getStatus());
        }

        session.setStatus(VoteSessionStatus.OPENED);
        session.setOpenedAt(new Date());
        VoteSession saved = sessionRepository.save(session);


        return toResponseDto(saved, actorId);
    }

    @Override
    @Transactional
    public VoteSessionResponseDto closeSession(String sessionId, String actorId) {
        VoteSession session = sessionRepository.findById(sessionId)
                .orElseThrow(() -> new AppException(ErrorCode.UNCATEGORIZED_EXCEPTION, "Không tìm thấy phiên bỏ phiếu: " + sessionId));

        if (session.getStatus() != VoteSessionStatus.OPENED) {
            throw new AppException(ErrorCode.UNCATEGORIZED_EXCEPTION, "Chỉ có thể đóng phiên bỏ phiếu đang mở (OPENED).");
        }

        session.setStatus(VoteSessionStatus.CLOSED);
        session.setClosedAt(new Date());

        // Tổng hợp và kiểm phiếu tự động
        tallyVotesForSession(session);

        VoteSession saved = sessionRepository.save(session);


        return toResponseDto(saved, actorId);
    }

    @Override
    @Transactional
    public VoteSessionResponseDto publishResults(String sessionId, String actorId) {
        VoteSession session = sessionRepository.findById(sessionId)
                .orElseThrow(() -> new AppException(ErrorCode.UNCATEGORIZED_EXCEPTION, "Không tìm thấy phiên bỏ phiếu: " + sessionId));

        if (session.getStatus() != VoteSessionStatus.CLOSED && session.getStatus() != VoteSessionStatus.PUBLISHED) {
            throw new AppException(ErrorCode.UNCATEGORIZED_EXCEPTION, "Phiên bỏ phiếu phải được đóng (CLOSED) trước khi công bố kết quả.");
        }

        session.setStatus(VoteSessionStatus.PUBLISHED);
        session.setPublishedAt(new Date());
        VoteSession saved = sessionRepository.save(session);


        return toResponseDto(saved, actorId);
    }

    @Override
    @Transactional
    public void submitBallot(String sessionId, SubmitBallotRequest request, String voterId) {
        VoteSession session = sessionRepository.findById(sessionId)
                .orElseThrow(() -> new AppException(ErrorCode.UNCATEGORIZED_EXCEPTION, "Không tìm thấy phiên bỏ phiếu: " + sessionId));

        if (closeIfExpired(session) || session.getStatus() != VoteSessionStatus.OPENED) {
            throw new AppException(ErrorCode.INVALID_REQUEST, "Phiên bỏ phiếu đã đóng hoặc chưa mở.");
        }
        User unitVoter = session.getDepartmentId() == null ? null : userRepository.findByPersonalId(voterId).orElse(null);
        if (session.getDepartmentId() != null && (unitVoter == null || unitVoter.getDepartment() == null
                || !session.getDepartmentId().equals(unitVoter.getDepartment().getId()))) {
            throw new AppException(ErrorCode.UNAUTHORIZED, "Chỉ viên chức của đơn vị mới được bỏ phiếu.");
        }

        // Kiểm tra chống bầu 2 lần (Idempotency check theo ADR-010)
        if (participationRepository.existsBySessionIdAndVoterId(sessionId, voterId)) {
            throw new AppException(ErrorCode.UNCATEGORIZED_EXCEPTION, "Bạn đã thực hiện bỏ phiếu cho phiên này rồi! Hệ thống không cho phép bỏ phiếu lần hai.");
        }

        // Thông tin cử tri để kiểm tra Recusal Rules
        User voter = userRepository.findByPersonalId(voterId).orElse(null);
        String voterName = voter != null ? voter.getFullName() : voterId;

        // Lưu bản ghi điểm danh (VoteParticipation)
        VoteParticipation participation = VoteParticipation.builder()
                .sessionId(sessionId)
                .voterId(voterId)
                .voterName(voterName)
                .votedAt(new Date())
                .build();
        participationRepository.save(participation);

        // Lấy danh sách ứng viên trong session
        List<VoteCandidate> candidates = candidateRepository.findBySessionIdOrderByOrderIndexAsc(sessionId);
        Map<String, VoteCandidate> candidateMap = candidates.stream()
                .collect(Collectors.toMap(VoteCandidate::getId, c -> c));

        // Chuẩn bị danh sách phiếu bầu ẩn danh (Ballot)
        List<Ballot> ballots = new ArrayList<>();

        for (var item : request.getVotes()) {
            VoteCandidate candidate = candidateMap.get(item.getCandidateId());
            if (candidate == null) continue;

            // Kiểm tra Recusal Rule: Nếu đương sự tự bầu hoặc là Trưởng khoa của ứng viên -> Bỏ qua phiếu bầu cho ứng viên này
            if (isRecused(candidate, voter, session.getDepartmentId() != null)) {
                log.info("[VOTING] Cử tri {} bị miễn trừ quyền bỏ phiếu cho ứng viên {} ({})", voterId, candidate.getNomineeName(), candidate.getNomineeId());
                continue;
            }

            VoteChoice choice = item.getVoteChoice() != null ? item.getVoteChoice() : VoteChoice.ABSTAIN;

            ballots.add(Ballot.builder()
                    .sessionId(sessionId)
                    .candidateId(candidate.getId())
                    .nomineeId(candidate.getNomineeId())
                    .voteChoice(choice)
                    // TUYỆT ĐỐI KHÔNG CÓ voterId HOẶC createdAt ĐỂ ĐẢM BẢO ẨN DANH VẬT LÝ
                    .build());
        }

        // XÁO TRỘN NGẪU NHIÊN THỨ TỰ PHIẾU BẦU TRƯỚC KHI GHI VÀO DB ĐỂ CHỐNG TIMING / CORRELATION ATTACK (ADR-010)
        Collections.shuffle(ballots);
        ballotRepository.saveAll(ballots);

        // Cập nhật số lượng người đã tham gia bỏ phiếu
        session.setTotalParticipatedVoters(session.getTotalParticipatedVoters() + 1);
        sessionRepository.save(session);

    }

    @Override
    @Transactional(readOnly = true)
    public VotingResultsSummaryDto getResultsSummary(String sessionId, String actorId) {
        VoteSession session = sessionRepository.findById(sessionId)
                .orElseThrow(() -> new AppException(ErrorCode.UNCATEGORIZED_EXCEPTION, "Không tìm thấy phiên bỏ phiếu: " + sessionId));

        List<VoteCandidate> candidates = candidateRepository.findBySessionIdOrderByOrderIndexAsc(sessionId);

        List<VoteCandidateDto> passedList = new ArrayList<>();
        List<VoteCandidateDto> failedList = new ArrayList<>();

        User caller = userRepository.findByPersonalId(actorId).orElse(null);

        for (VoteCandidate c : candidates) {
            VoteCandidateDto dto = toCandidateDto(c, caller, session.getStatus());
            if (Boolean.TRUE.equals(c.getIsPassed())) {
                passedList.add(dto);
            } else {
                failedList.add(dto);
            }
        }

        int totalEligible = session.getTotalEligibleVoters() != null ? session.getTotalEligibleVoters() : 15;
        int totalParticipated = session.getTotalParticipatedVoters() != null ? session.getTotalParticipatedVoters() : 0;

        BigDecimal participationRate = totalEligible > 0
                ? BigDecimal.valueOf(totalParticipated * 100.0 / totalEligible).setScale(2, RoundingMode.HALF_UP)
                : BigDecimal.ZERO;

        return VotingResultsSummaryDto.builder()
                .sessionId(session.getId())
                .periodId(session.getPeriodId())
                .sessionTitle(session.getTitle())
                .academicYear(session.getAcademicYear())
                .status(session.getStatus())
                .totalEligibleVoters(totalEligible)
                .totalParticipatedVoters(totalParticipated)
                .voterParticipationRate(participationRate)
                .passingRatioThreshold(session.getPassingRatio())
                .closedAt(session.getClosedAt())
                .totalCandidates(candidates.size())
                .passedCandidatesCount(passedList.size())
                .failedCandidatesCount(failedList.size())
                .passedCandidates(passedList)
                .failedCandidates(failedList)
                .build();
    }

    @Override
    @Transactional
    public VoteSessionResponseDto simulateCouncilVotes(String sessionId, String actorId) {
        VoteSession session = sessionRepository.findById(sessionId)
                .orElseThrow(() -> new AppException(ErrorCode.UNCATEGORIZED_EXCEPTION, "Không tìm thấy phiên bỏ phiếu: " + sessionId));

        if (session.getStatus() == VoteSessionStatus.CREATED) {
            session.setStatus(VoteSessionStatus.OPENED);
            session.setOpenedAt(new Date());
            sessionRepository.save(session);
        }

        List<VoteCandidate> candidates = candidateRepository.findBySessionIdOrderByOrderIndexAsc(sessionId);
        if (candidates.isEmpty()) {
            throw new AppException(ErrorCode.UNCATEGORIZED_EXCEPTION, "Phiên bỏ phiếu chưa có ứng viên.");
        }

        // Xóa phiếu bầu và điểm danh cũ của phiên nếu có (để làm mới mô phỏng)
        ballotRepository.deleteBySessionId(sessionId);
        participationRepository.deleteBySessionId(sessionId);

        int totalVoters = session.getTotalEligibleVoters() != null ? session.getTotalEligibleVoters() : 15;

        // Tạo danh sách 15 cử tri Hội đồng tham gia bỏ phiếu
        List<VoteParticipation> parts = new ArrayList<>();
        for (int i = 1; i <= totalVoters; i++) {
            parts.add(VoteParticipation.builder()
                    .sessionId(sessionId)
                    .voterId(String.format("HDTV_%02d", i))
                    .voterName(String.format("Thành viên Hội đồng %02d", i))
                    .votedAt(new Date())
                    .build());
        }
        participationRepository.saveAll(parts);
        session.setTotalParticipatedVoters(totalVoters);

        // Sinh 15 phiếu bầu ẩn danh cho từng ứng viên theo tỷ lệ thực tế
        List<Ballot> ballots = new ArrayList<>();
        for (int candIdx = 0; candIdx < candidates.size(); candIdx++) {
            VoteCandidate cand = candidates.get(candIdx);
            int agreeTarget;
            if (candIdx == 0) agreeTarget = 14;      // 14/15 = 93.33% (ĐẠT CSTĐCS)
            else if (candIdx == 1) agreeTarget = 13; // 13/15 = 86.67% (ĐẠT CSTĐCS)
            else if (candIdx == 2) agreeTarget = 12; // 12/15 = 80.00% (KHÔNG ĐẠT vì < 84%)
            else agreeTarget = 14;                   // 14/15 = 93.33% (ĐẠT CSTĐCS)

            for (int v = 0; v < totalVoters; v++) {
                VoteChoice choice = (v < agreeTarget) ? VoteChoice.AGREE : VoteChoice.DISAGREE;
                ballots.add(Ballot.builder()
                        .sessionId(sessionId)
                        .candidateId(cand.getId())
                        .nomineeId(cand.getNomineeId())
                        .voteChoice(choice)
                        .build());
            }
        }

        Collections.shuffle(ballots);
        ballotRepository.saveAll(ballots);

        // Đóng hòm phiếu và kiểm phiếu tự động
        session.setStatus(VoteSessionStatus.PUBLISHED);
        session.setClosedAt(new Date());
        session.setPublishedAt(new Date());
        tallyVotesForSession(session);
        VoteSession saved = sessionRepository.save(session);


        return toResponseDto(saved, actorId);
    }

    /**
     * Tự động tổng hợp và kiểm phiếu khi đóng phiên
     */
    private void tallyVotesForSession(VoteSession session) {
        List<VoteCandidate> candidates = candidateRepository.findBySessionIdOrderByOrderIndexAsc(session.getId());
        List<Object[]> groupedVotes = ballotRepository.countVotesGroupedByCandidateAndChoice(session.getId());

        // Map candidateId -> Map<VoteChoice, Long>
        Map<String, Map<VoteChoice, Long>> tallyMap = new HashMap<>();
        for (Object[] row : groupedVotes) {
            String candId = (String) row[0];
            VoteChoice choice = (VoteChoice) row[1];
            Long count = (Long) row[2];
            tallyMap.computeIfAbsent(candId, k -> new HashMap<>()).put(choice, count);
        }

        // unit meeting rounds count against the ballots actually cast
        int totalVotersBasis = session.getKind() != null ? Math.max(1, session.getTotalParticipatedVoters())
                : session.getTotalEligibleVoters() != null && session.getTotalEligibleVoters() > 0
                ? session.getTotalEligibleVoters()
                : (session.getTotalParticipatedVoters() > 0 ? session.getTotalParticipatedVoters() : 1);

        BigDecimal threshold = session.getPassingRatio() != null ? session.getPassingRatio() : new BigDecimal("84.00");

        for (VoteCandidate cand : candidates) {
            Map<VoteChoice, Long> choiceCounts = tallyMap.getOrDefault(cand.getId(), Collections.emptyMap());
            int agree = choiceCounts.getOrDefault(VoteChoice.AGREE, 0L).intValue();
            int disagree = choiceCounts.getOrDefault(VoteChoice.DISAGREE, 0L).intValue();
            int abstain = choiceCounts.getOrDefault(VoteChoice.ABSTAIN, 0L).intValue();

            cand.setAgreeVotes(agree);
            cand.setDisagreeVotes(disagree);
            cand.setAbstainVotes(abstain);

            BigDecimal ratio = BigDecimal.valueOf(agree * 100.0 / totalVotersBasis).setScale(2, RoundingMode.HALF_UP);
            cand.setVoteRatio(ratio);

            // Điều 13 NĐ 98/2023/NĐ-CP: Đạt khi tỷ lệ tán thành >= 84% tổng số thành viên Hội đồng
            // unit rounds need strictly more than the threshold (> 50%)
            cand.setIsPassed(session.getKind() != null ? ratio.compareTo(threshold) > 0 : ratio.compareTo(threshold) >= 0);
        }

        if (session.getKind() != null) settleUnitRound(session, candidates);
        candidateRepository.saveAll(candidates);
    }

    /**
     * Quy tắc miễn trừ bỏ phiếu (Recusal Rules theo ADR-010)
     */
    private boolean isRecused(VoteCandidate candidate, User voter, boolean unitVote) {
        if (voter == null || candidate == null) return false;
        // in a unit vote the head of the unit votes for their own staff; only self-votes are excluded
        if (unitVote) return voter.getPersonalId() != null && voter.getPersonalId().equalsIgnoreCase(candidate.getNomineeId());

        // 1. Thành viên hội đồng chính là đối tượng đang được xét khen thưởng
        if (voter.getPersonalId() != null && voter.getPersonalId().equalsIgnoreCase(candidate.getNomineeId())) {
            return true;
        }

        // 2. Thành viên hội đồng là Trưởng đơn vị của ứng viên đó
        if (voter.getDepartment() != null && candidate.getDepartmentId() != null) {
            boolean isSameDept = voter.getDepartment().getId().equals(candidate.getDepartmentId());
            boolean isManager = Boolean.TRUE.equals(voter.getIsManager()) ||
                    (voter.getRoles() != null && voter.getRoles().stream()
                            .anyMatch(r -> "TRUONG_KHOA".equals(r.getName()) || "TRUONG_DON_VI".equals(r.getName())));
            if (isSameDept && isManager) {
                return true;
            }
        }

        return false;
    }

    private VoteSessionResponseDto toResponseDto(VoteSession session, String actorId) {
        User caller = userRepository.findByPersonalId(actorId).orElse(null);
        boolean hasVoted = participationRepository.existsBySessionIdAndVoterId(session.getId(), actorId);
        Date votedAt = null;
        if (hasVoted) {
            var part = participationRepository.findBySessionIdAndVoterId(session.getId(), actorId);
            if (part.isPresent()) {
                votedAt = part.get().getVotedAt();
            }
        }

        List<VoteCandidate> candidates = candidateRepository.findBySessionIdOrderByOrderIndexAsc(session.getId());
        List<VoteCandidateDto> candidateDtos = candidates.stream()
                .map(c -> toCandidateDto(c, caller, session.getStatus()))
                .collect(Collectors.toList());

        return VoteSessionResponseDto.builder()
                .id(session.getId())
                .periodId(session.getPeriodId())
                .title(session.getTitle())
                .academicYear(session.getAcademicYear())
                .status(session.getStatus())
                .totalEligibleVoters(session.getTotalEligibleVoters())
                .totalParticipatedVoters(session.getTotalParticipatedVoters())
                .passingRatio(session.getPassingRatio())
                .createdBy(session.getCreatedBy())
                .departmentId(session.getDepartmentId())
                .expiresAt(session.getExpiresAt())
                .kind(session.getKind())
                .createdAt(session.getCreatedAt())
                .openedAt(session.getOpenedAt())
                .closedAt(session.getClosedAt())
                .publishedAt(session.getPublishedAt())
                .note(session.getNote())
                .hasVoted(hasVoted)
                .votedAt(votedAt)
                .candidates(candidateDtos)
                .build();
    }

    private VoteCandidateDto toCandidateDto(VoteCandidate c, User caller, VoteSessionStatus status) {
        boolean recused = isRecused(c, caller, c.getSession() != null && c.getSession().getDepartmentId() != null);
        String recusalReason = recused
                ? "Miễn trừ bỏ phiếu: Thành viên là ứng viên hoặc là Trưởng đơn vị quản lý ứng viên."
                : null;

        boolean showTallies = (status == VoteSessionStatus.CLOSED || status == VoteSessionStatus.PUBLISHED);

        return VoteCandidateDto.builder()
                .id(c.getId())
                .nominationId(c.getNominationId())
                .nomineeId(c.getNomineeId())
                .nomineeName(c.getNomineeName())
                .departmentId(c.getDepartmentId())
                .departmentName(c.getDepartmentName())
                .awardTitle(c.getAwardTitle())
                .isRecused(recused)
                .recusalReason(recusalReason)
                .agreeVotes(showTallies ? c.getAgreeVotes() : null)
                .disagreeVotes(showTallies ? c.getDisagreeVotes() : null)
                .abstainVotes(showTallies ? c.getAbstainVotes() : null)
                .voteRatio(showTallies ? c.getVoteRatio() : null)
                .isPassed(showTallies ? c.getIsPassed() : null)
                .orderIndex(c.getOrderIndex())
                .evaluationId(c.getEvaluationId())
                .rating(c.getRating())
                .build();
    }

    // ── Unit meeting: round 1 (agree with self rating) and round 2 (elect CSTĐCS) ─────────────

    private static final Set<AnnualEvaluationRating> GOOD = EnumSet.of(
            AnnualEvaluationRating.HOAN_THANH_TOT_NHIEM_VU, AnnualEvaluationRating.HOAN_THANH_XUAT_SAC_NHIEM_VU);
    private static final Set<String> SCHOOL_VOTERS = Set.of("ADMIN", "ADMIN_TCHC", "QUAN_TRI_VIEN_HE_THONG",
            "CHU_TICH_HD_TRUONG", "TV_HOI_DONG_TRUONG", "TV_HOI_DONG");

    /** Closes and tallies an open unit vote whose time is up; true when it did. */
    private boolean closeIfExpired(VoteSession session) {
        if (session.getStatus() != VoteSessionStatus.OPENED || session.getExpiresAt() == null || session.getExpiresAt().after(new Date())) return false;
        session.setStatus(VoteSessionStatus.CLOSED);
        session.setClosedAt(session.getExpiresAt());
        tallyVotesForSession(session);
        sessionRepository.save(session);
        return true;
    }

    private Optional<VoteSession> latest(String periodId, String departmentId, VoteSessionKind kind) {
        var s = sessionRepository.findFirstByPeriodIdAndDepartmentIdAndKindOrderByCreatedAtDesc(periodId, departmentId, kind);
        s.ifPresent(this::closeIfExpired);
        return s;
    }

    private List<PersonalEvaluation> declared(String periodId, List<User> staff) {
        return evaluationRepository.findByPeriodIdAndUserIdIn(periodId, staff.stream().map(User::getId).toList()).stream()
                .filter(e -> e.getStatus() != PersonalEvaluationStatus.DRAFT && e.getStatus() != PersonalEvaluationStatus.RETURNED)
                .toList();
    }

    private static boolean registered(PersonalEvaluation e, String title) {
        return e.getRegisteredTitlesJson() != null && e.getRegisteredTitlesJson().contains(title);
    }

    @Override
    @Transactional
    public VoteSessionResponseDto startUnitSession(String periodId, String departmentId, VoteSessionKind kind, int durationMinutes, String actorId) {
        if (kind == null) throw new AppException(ErrorCode.INVALID_REQUEST, "Thiếu vòng bỏ phiếu.");
        if (durationMinutes < 1 || durationMinutes > 240) throw new AppException(ErrorCode.INVALID_REQUEST, "Thời lượng bỏ phiếu từ 1 đến 240 phút.");
        EvaluationPeriod period = periodRepository.findById(periodId)
                .orElseThrow(() -> new AppException(ErrorCode.INVALID_REQUEST, "Không tìm thấy đợt đánh giá."));
        var department = departmentRepository.findById(departmentId)
                .orElseThrow(() -> new AppException(ErrorCode.INVALID_REQUEST, "Không tìm thấy đơn vị."));
        var running = latest(periodId, departmentId, kind);
        if (running.isPresent()) {
            if (running.get().getStatus() == VoteSessionStatus.OPENED) return toResponseDto(running.get(), actorId);
            throw new AppException(ErrorCode.INVALID_REQUEST, "Vòng bỏ phiếu này đã kết thúc.");
        }

        List<User> staff = userRepository.findByDepartment_Id(departmentId).stream().filter(u -> !u.isDisabled()).toList();
        var byId = staff.stream().collect(Collectors.toMap(User::getId, u -> u));
        List<PersonalEvaluation> evaluations = declared(periodId, staff);
        if (kind == VoteSessionKind.UNIT_CSTDCS) {
            var round1 = latest(periodId, departmentId, VoteSessionKind.UNIT_RATING)
                    .filter(s -> s.getStatus() != VoteSessionStatus.OPENED && s.getStatus() != VoteSessionStatus.CREATED)
                    .orElseThrow(() -> new AppException(ErrorCode.INVALID_REQUEST, "Phải đóng vòng bỏ phiếu xếp loại trước."));
            Set<String> inRound1 = candidateRepository.findBySessionIdOrderByOrderIndexAsc(round1.getId()).stream()
                    .map(VoteCandidate::getEvaluationId).filter(Objects::nonNull).collect(Collectors.toSet());
            long pending = evaluations.stream().filter(e -> inRound1.contains(e.getId()) && e.getUnitRating() == null).count();
            if (pending > 0) throw new AppException(ErrorCode.INVALID_REQUEST, "Còn " + pending + " người chưa được xếp loại lại.");
            evaluations = evaluations.stream()
                    .filter(e -> registered(e, "TITLE_CSTDCS") && registered(e, "TITLE_LDTT_CN") && GOOD.contains(e.getUnitRating())).toList();
        }
        if (evaluations.isEmpty()) throw new AppException(ErrorCode.INVALID_REQUEST, "Chưa có hồ sơ nào để bỏ phiếu.");

        Date now = new Date();
        boolean ratingRound = kind == VoteSessionKind.UNIT_RATING;
        VoteSession session = sessionRepository.save(VoteSession.builder()
                .periodId(periodId).departmentId(departmentId).kind(kind).academicYear(period.getAcademicYear())
                .title((ratingRound ? "Biểu quyết xếp loại " : "Bầu Chiến sĩ thi đua cơ sở ") + department.getDepartmentName())
                .status(VoteSessionStatus.OPENED).openedAt(now)
                .expiresAt(new Date(now.getTime() + durationMinutes * 60_000L))
                .passingRatio(ratingRound ? new BigDecimal("50.00") : BigDecimal.ZERO)
                .totalEligibleVoters(Math.max(1, staff.size())).totalParticipatedVoters(0)
                .createdBy(actorId).createdAt(now).build());

        List<VoteCandidate> candidates = new ArrayList<>();
        int order = 1;
        for (var e : evaluations) {
            User u = byId.get(e.getUserId());
            if (u == null) continue;
            candidates.add(VoteCandidate.builder().session(session).evaluationId(e.getId())
                    .rating(e.getSelfRating() == null ? null : e.getSelfRating().name())
                    .nomineeId(u.getPersonalId()).nomineeName(u.getFullName())
                    .departmentId(departmentId).departmentName(department.getDepartmentName())
                    .awardTitle(ratingRound ? "XEP_LOAI" : "CHIEN_SI_THI_DUA_CO_SO").orderIndex(order++).build());
        }
        candidateRepository.saveAll(candidates);
        session.setCandidates(candidates);
        return toResponseDto(session, actorId);
    }

    /** Applies the meeting outcome after a unit round is tallied. */
    void settleUnitRound(VoteSession session, List<VoteCandidate> candidates) {
        if (session.getKind() == VoteSessionKind.UNIT_RATING) {
            for (var c : candidates) {
                if (c.getEvaluationId() == null) continue;
                evaluationRepository.findById(c.getEvaluationId()).ifPresent(e -> {
                    // passed: the meeting keeps the self rating; failed: wait for the unit to re-rate
                    e.setUnitRating(Boolean.TRUE.equals(c.getIsPassed()) ? e.getSelfRating() : null);
                    e.setUnitRatingNote(null);
                    evaluationRepository.save(e);
                });
            }
            return;
        }
        // UNIT_CSTDCS: rank by agree votes (ties keep list order); at most 15% of the unit's members
        int members = (int) userRepository.findByDepartment_Id(session.getDepartmentId()).stream().filter(u -> !u.isDisabled()).count();
        int quota = EligibilityEngine.calculateUnitCstdcsCeiling(members, null);
        List<VoteCandidate> ranked = new ArrayList<>(candidates);
        ranked.sort(Comparator.comparing((VoteCandidate c) -> c.getAgreeVotes() == null ? 0 : c.getAgreeVotes()).reversed());
        for (int i = 0; i < ranked.size(); i++) {
            VoteCandidate c = ranked.get(i);
            c.setIsPassed(i < quota && c.getAgreeVotes() != null && c.getAgreeVotes() > 0);
        }
        session.setNote("Chỉ tiêu CSTĐCS: " + quota + " (15% của " + members + " thành viên khoa)");
    }

    @Override
    @Transactional
    public PersonalEvaluation rerate(String evaluationId, AnnualEvaluationRating rating, String note, String actorId) {
        if (rating == null) throw new AppException(ErrorCode.INVALID_REQUEST, "Chọn mức xếp loại.");
        String reason = note == null ? "" : note.trim();
        if (!GOOD.contains(rating) && reason.isEmpty())
            throw new AppException(ErrorCode.INVALID_REQUEST, "Xếp loại Hoàn thành / Không hoàn thành nhiệm vụ phải có ghi chú lý do.");
        PersonalEvaluation e = evaluationRepository.findById(evaluationId)
                .orElseThrow(() -> new AppException(ErrorCode.INVALID_REQUEST, "Không tìm thấy hồ sơ."));
        User owner = userRepository.findById(e.getUserId())
                .orElseThrow(() -> new AppException(ErrorCode.INVALID_REQUEST, "Không tìm thấy viên chức."));
        String deptId = owner.getDepartment() == null ? null : owner.getDepartment().getId();
        String periodId = e.getPeriod().getId();
        VoteSession round1 = latest(periodId, deptId, VoteSessionKind.UNIT_RATING)
                .filter(s -> s.getStatus() == VoteSessionStatus.CLOSED || s.getStatus() == VoteSessionStatus.PUBLISHED)
                .orElseThrow(() -> new AppException(ErrorCode.INVALID_REQUEST, "Vòng biểu quyết xếp loại chưa kết thúc."));
        if (latest(periodId, deptId, VoteSessionKind.UNIT_CSTDCS).isPresent())
            throw new AppException(ErrorCode.INVALID_REQUEST, "Đã mở bầu CSTĐCS, không xếp loại lại được.");
        boolean failed = candidateRepository.findBySessionIdOrderByOrderIndexAsc(round1.getId()).stream()
                .anyMatch(c -> evaluationId.equals(c.getEvaluationId()) && !Boolean.TRUE.equals(c.getIsPassed()));
        if (!failed) throw new AppException(ErrorCode.INVALID_REQUEST, "Chỉ xếp loại lại người không đạt quá 50% đồng ý.");
        e.setUnitRating(rating);
        e.setUnitRatingNote(reason.isEmpty() ? null : reason);
        return evaluationRepository.save(e);
    }

    @Override
    @Transactional
    public VoteSessionResponseDto currentUnitSession(String periodId, String departmentId, VoteSessionKind kind, String actorId) {
        return latest(periodId, departmentId, kind).map(s -> toResponseDto(s, actorId)).orElse(null);
    }

    @Override
    @Transactional
    public List<VoteSessionResponseDto> openForMe(String actorId) {
        User me = userRepository.findByPersonalId(actorId).orElse(null);
        if (me == null) return List.of();
        String deptId = me.getDepartment() == null ? null : me.getDepartment().getId();
        boolean schoolVoter = me.getRoles() != null && me.getRoles().stream().anyMatch(r -> SCHOOL_VOTERS.contains(r.getName()));
        return sessionRepository.findByStatus(VoteSessionStatus.OPENED).stream()
                .filter(s -> !closeIfExpired(s))
                .filter(s -> s.getDepartmentId() == null ? schoolVoter : s.getDepartmentId().equals(deptId))
                .map(s -> toResponseDto(s, actorId)).toList();
    }

    @Override
    @Transactional
    public VoteSessionResponseDto extendUnitSession(String sessionId, int minutes, String actorId) {
        if (minutes < 1 || minutes > 120) throw new AppException(ErrorCode.INVALID_REQUEST, "Gia hạn từ 1 đến 120 phút.");
        VoteSession session = sessionRepository.findById(sessionId)
                .orElseThrow(() -> new AppException(ErrorCode.INVALID_REQUEST, "Không tìm thấy phiên bỏ phiếu."));
        if (session.getDepartmentId() == null || closeIfExpired(session) || session.getStatus() != VoteSessionStatus.OPENED)
            throw new AppException(ErrorCode.INVALID_REQUEST, "Chỉ gia hạn được phiên bỏ phiếu đơn vị đang mở.");
        session.setExpiresAt(new Date(session.getExpiresAt().getTime() + minutes * 60_000L));
        return toResponseDto(sessionRepository.save(session), actorId);
    }
}
