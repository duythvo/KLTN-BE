package fit.iuh.evaluation.voting.service.impl;

import fit.iuh.evaluation.audit.AuditLogService;
import fit.iuh.evaluation.entity.EvaluationPeriod;
import fit.iuh.evaluation.repository.EmulationDossierRepository;
import fit.iuh.evaluation.repository.EmulationNominationRepository;
import fit.iuh.evaluation.repository.EvaluationPeriodRepository;
import fit.iuh.evaluation.voting.dto.*;
import fit.iuh.evaluation.voting.entity.*;
import fit.iuh.evaluation.voting.entity.enums.VoteChoice;
import fit.iuh.evaluation.voting.entity.enums.VoteSessionStatus;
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
    AuditLogService auditLogService;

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
                    if ("CHIEN_SI_THI_DUA_CO_SO".equalsIgnoreCase(nom.getAwardTitle())) {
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

            // Nếu DB chưa có nomination nào, tạo 2 ứng viên mẫu để sẵn sàng bỏ phiếu
            if (candidates.isEmpty()) {
                candidates.add(VoteCandidate.builder()
                        .session(session)
                        .nomineeId("01003001")
                        .nomineeName("TS. Nguyễn Văn Giảng")
                        .departmentId("d-cntt-001")
                        .departmentName("Khoa Công nghệ Thông tin")
                        .awardTitle("CHIEN_SI_THI_DUA_CO_SO")
                        .orderIndex(1)
                        .build());
                candidates.add(VoteCandidate.builder()
                        .session(session)
                        .nomineeId("01003002")
                        .nomineeName("ThS. Trần Thị Giảng")
                        .departmentId("d-cntt-001")
                        .departmentName("Khoa Công nghệ Thông tin")
                        .awardTitle("CHIEN_SI_THI_DUA_CO_SO")
                        .orderIndex(2)
                        .build());
            }
        }

        candidateRepository.saveAll(candidates);
        session.setCandidates(candidates);

        auditLogService.logAction(actorId, "COUNCIL_ADMIN", "CREATE_VOTE_SESSION",
                "ees_vote_sessions", session.getId(), null, null,
                String.format("{\"title\":\"%s\",\"totalEligible\":%d}", session.getTitle(), session.getTotalEligibleVoters()));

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

        auditLogService.logAction(actorId, "COUNCIL_CHAIR", "OPEN_VOTE_SESSION",
                "ees_vote_sessions", saved.getId(), null, null, "{\"status\":\"OPENED\"}");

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

        auditLogService.logAction(actorId, "COUNCIL_CHAIR", "CLOSE_VOTE_SESSION",
                "ees_vote_sessions", saved.getId(), null, null,
                String.format("{\"status\":\"CLOSED\",\"participated\":%d}", saved.getTotalParticipatedVoters()));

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

        auditLogService.logAction(actorId, "COUNCIL_CHAIR", "PUBLISH_VOTE_RESULTS",
                "ees_vote_sessions", saved.getId(), null, null, "{\"status\":\"PUBLISHED\"}");

        return toResponseDto(saved, actorId);
    }

    @Override
    @Transactional
    public void submitBallot(String sessionId, SubmitBallotRequest request, String voterId) {
        VoteSession session = sessionRepository.findById(sessionId)
                .orElseThrow(() -> new AppException(ErrorCode.UNCATEGORIZED_EXCEPTION, "Không tìm thấy phiên bỏ phiếu: " + sessionId));

        if (session.getStatus() != VoteSessionStatus.OPENED) {
            throw new AppException(ErrorCode.UNCATEGORIZED_EXCEPTION, "Phiên bỏ phiếu hiện không mở để nhận phiếu. Trạng thái: " + session.getStatus());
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
            if (isRecused(candidate, voter)) {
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

        // Ghi AuditLog bảo vệ an toàn thông tin (chỉ ghi hành động nộp phiếu, tuyệt đối không ghi nội dung phiếu bầu)
        auditLogService.logAction(voterId, "COUNCIL_MEMBER", "SUBMIT_ANONYMOUS_BALLOT",
                "ees_vote_sessions", sessionId, null, null, "{\"action\":\"BALLOT_CAST_SUCCESS\"}");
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

        auditLogService.logAction(actorId, "COUNCIL_CHAIR", "SIMULATE_COUNCIL_VOTES",
                "ees_vote_sessions", saved.getId(), null, null,
                String.format("{\"totalVoters\":%d,\"candidates\":%d,\"status\":\"PUBLISHED\"}", totalVoters, candidates.size()));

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

        int totalVotersBasis = session.getTotalEligibleVoters() != null && session.getTotalEligibleVoters() > 0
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
            cand.setIsPassed(ratio.compareTo(threshold) >= 0);
        }

        candidateRepository.saveAll(candidates);
    }

    /**
     * Quy tắc miễn trừ bỏ phiếu (Recusal Rules theo ADR-010)
     */
    private boolean isRecused(VoteCandidate candidate, User voter) {
        if (voter == null || candidate == null) return false;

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
        boolean recused = isRecused(c, caller);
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
                .build();
    }
}
