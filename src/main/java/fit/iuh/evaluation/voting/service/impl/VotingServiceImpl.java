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

    fit.iuh.evaluation.policy.EvaluationAccessPolicy access;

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

    /** Báo cán bộ đơn vị khi mở vòng bỏ phiếu điện tử (PHASE-10 WP6). */
    @lombok.experimental.NonFinal
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    org.springframework.context.ApplicationEventPublisher eventPublisher;

    /** Khóa dòng phiên khi nộp phiếu / đóng phiên (field injection để không đổi constructor dùng trong test). */
    @lombok.experimental.NonFinal
    @jakarta.persistence.PersistenceContext
    jakarta.persistence.EntityManager em;

    /** Xét lại LĐTT / CSTĐCS sau họp theo mức đơn vị chốt (PHASE-10 WP2). */
    @lombok.experimental.NonFinal
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    fit.iuh.evaluation.service.MeetingOutcome outcome;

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
        rejectSchoolUnit(session);
        if (session.getDepartmentId() != null) access.requireDepartment(session.getDepartmentId());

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
        VoteSession session = lock(sessionRepository.findById(sessionId)
                .orElseThrow(() -> new AppException(ErrorCode.UNCATEGORIZED_EXCEPTION, "Không tìm thấy phiên bỏ phiếu: " + sessionId)));
        rejectSchoolUnit(session);
        if (unitRound(session)) access.requireMeetingOperator(session.getPeriodId(), session.getDepartmentId());
        else if (session.getDepartmentId() != null) access.requireDepartment(session.getDepartmentId());
        else if (!access.isSchool() && !access.isCouncilMember())
            throw new AppException(ErrorCode.UNAUTHORIZED, "Chỉ Phòng TC-HC / Hội đồng trường đóng được phiên cấp Trường.");

        if (session.getStatus() != VoteSessionStatus.OPENED) {
            throw new AppException(ErrorCode.UNCATEGORIZED_EXCEPTION, "Chỉ có thể đóng phiên bỏ phiếu đang mở (OPENED).");
        }
        if (schoolRound(session)) {
            requireSchoolVoteOpen(session.getPeriodId());
            session.setAttendeeCount((int) participationRepository.countBySessionId(sessionId));
        } else if (session.getKind() != null) {
            requireMeetingOpen(session.getPeriodId(), session.getDepartmentId());
            // Trưởng khoa kết thúc sớm vòng (bình xét online): tính trên số phiếu đã nộp — không ai bỏ phiếu thì không ai đạt
            int cast = (int) participationRepository.countBySessionId(sessionId);
            session.setAttendeeCount(cast);
            session.setNote((session.getNote() == null ? "" : session.getNote() + " — ") + "Trưởng khoa kết thúc sớm.");
        }

        session.setStatus(VoteSessionStatus.CLOSED);
        session.setClosedAt(new Date());

        // Tổng hợp và kiểm phiếu tự động
        tallyVotesForSession(session);

        VoteSession saved = sessionRepository.save(session);
        if (unitRound(saved)) {
            notifyMeetingResults(saved.getPeriodId(), saved.getDepartmentId());
            // vòng sau mở theo lịch (vòng 2 mở ngay nếu vừa xếp loại lại xong…)
            if (dossierRepository != null)
                dossierRepository.findByPeriodIdAndDepartmentIdWithLock(saved.getPeriodId(), saved.getDepartmentId()).ifPresent(this::advance);
        }


        return toResponseDto(saved, actorId);
    }

    @Override
    @Transactional
    public VoteSessionResponseDto publishResults(String sessionId, String actorId) {
        VoteSession session = sessionRepository.findById(sessionId)
                .orElseThrow(() -> new AppException(ErrorCode.UNCATEGORIZED_EXCEPTION, "Không tìm thấy phiên bỏ phiếu: " + sessionId));
        rejectSchoolUnit(session);
        if (session.getDepartmentId() != null) access.requireDepartment(session.getDepartmentId());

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
        // Khóa phiên: các phiếu nộp cùng lúc và việc đóng phiên / hết giờ được xử lý lần lượt (R11, PHASE-10 WP1)
        VoteSession session = lock(sessionRepository.findById(sessionId)
                .orElseThrow(() -> new AppException(ErrorCode.UNCATEGORIZED_EXCEPTION, "Không tìm thấy phiên bỏ phiếu: " + sessionId)));
        rejectSchoolUnit(session);

        if (closeIfExpired(session) || session.getStatus() != VoteSessionStatus.OPENED) {
            throw new AppException(ErrorCode.INVALID_REQUEST, "Phiên bỏ phiếu đã đóng hoặc chưa mở.");
        }
        User unitVoter = session.getDepartmentId() == null ? null : userRepository.findByPersonalId(voterId).orElse(null);
        if (unitRound(session)) requireMeetingOpen(session.getPeriodId(), session.getDepartmentId());
        if (unitRound(session) && session.getJoinCode() != null
                && (request.getJoinCode() == null || !session.getJoinCode().equalsIgnoreCase(request.getJoinCode().trim())))
            throw new AppException(ErrorCode.UNAUTHORIZED, "Mã phòng bỏ phiếu không đúng — quét mã QR đang chiếu tại cuộc họp.");
        if (schoolRound(session) && !councilMember(userRepository.findByPersonalId(voterId).orElse(null)))
            throw new AppException(ErrorCode.UNAUTHORIZED, "Chỉ thành viên Hội đồng Thi đua – Khen thưởng trường được bỏ phiếu.");
        if (session.getDepartmentId() != null && (unitVoter == null || unitVoter.isDisabled() || unitVoter.getDepartment() == null
                || !session.getDepartmentId().equals(unitVoter.getDepartment().getId()))) {
            throw new AppException(ErrorCode.UNAUTHORIZED, "Chỉ viên chức của đơn vị mới được bỏ phiếu.");
        }

        // Vòng CSTĐCS (2 / 3): ứng viên không bỏ phiếu
        if (cstdcsRound(session) && voterId != null && nomineesOf(session).contains(voterId.toUpperCase()))
            throw new AppException(ErrorCode.INVALID_REQUEST, "Bạn là ứng viên CSTĐCS của vòng này nên không bỏ phiếu.");

        // Kiểm tra chống bầu 2 lần (Idempotency check theo ADR-010)
        if (participationRepository.existsBySessionIdAndVoterId(sessionId, voterId)) {
            throw new AppException(ErrorCode.UNCATEGORIZED_EXCEPTION, "Bạn đã thực hiện bỏ phiếu cho phiên này rồi! Hệ thống không cho phép bỏ phiếu lần hai.");
        }
        // Họp đơn vị: số phiếu không vượt số người dự họp (mẫu số của tỷ lệ biểu quyết)
        if (session.getAttendeeCount() != null
                && participationRepository.countBySessionId(sessionId) >= session.getAttendeeCount()) {
            throw new AppException(ErrorCode.INVALID_REQUEST, "Số người đã bỏ phiếu bằng số người dự họp ("
                    + session.getAttendeeCount() + "). Chủ trì cập nhật số người dự họp nếu có thêm người tham dự.");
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
        rejectSchoolUnit(session);
        if (session.getDepartmentId() != null) access.requireDepartment(session.getDepartmentId());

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
        for (VoteCandidate cand : candidates) {
            Map<VoteChoice, Long> choiceCounts = tallyMap.getOrDefault(cand.getId(), Collections.emptyMap());
            cand.setAgreeVotes(choiceCounts.getOrDefault(VoteChoice.AGREE, 0L).intValue());
            cand.setDisagreeVotes(choiceCounts.getOrDefault(VoteChoice.DISAGREE, 0L).intValue());
            cand.setAbstainVotes(choiceCounts.getOrDefault(VoteChoice.ABSTAIN, 0L).intValue());
        }
        // Họp đơn vị: số người đã bỏ phiếu lấy lại từ bảng điểm danh (không tin bộ đếm)
        Set<String> present = new HashSet<>();
        if (session.getKind() != null) {
            var voters = participationRepository.findBySessionId(session.getId());
            session.setTotalParticipatedVoters(voters.size());
            voters.forEach(p -> present.add(p.getVoterId().toUpperCase()));
        }
        scoreCandidates(session, candidates, c -> c.getNomineeId() != null && present.contains(c.getNomineeId().toUpperCase()));
    }

    /** Tính tỷ lệ, đạt / không đạt và áp kết quả họp đơn vị — dùng chung cho bỏ phiếu điện tử và nhập kết quả phiếu giấy. */
    private void scoreCandidates(VoteSession session, List<VoteCandidate> candidates, java.util.function.Predicate<VoteCandidate> present) {
        // Họp đơn vị: tỷ lệ trên số người dự họp (S2-D2, Mẫu 05: "40/40 thành viên"); chưa nhập thì số người đã bỏ phiếu
        int totalVotersBasis = session.getKind() != null
                ? Math.max(1, session.getAttendeeCount() != null ? session.getAttendeeCount() : session.getTotalParticipatedVoters())
                : session.getTotalEligibleVoters() != null && session.getTotalEligibleVoters() > 0
                ? session.getTotalEligibleVoters()
                : (session.getTotalParticipatedVoters() > 0 ? session.getTotalParticipatedVoters() : 1);

        // Họp đơn vị: > 50% ở cả hai vòng (PHASE-12 H5)
        BigDecimal threshold = session.getKind() != null ? new BigDecimal("50.00")
                : session.getPassingRatio() != null ? session.getPassingRatio() : new BigDecimal("84.00");

        for (VoteCandidate cand : candidates) {
            int agree = cand.getAgreeVotes() == null ? 0 : cand.getAgreeVotes();
            // Ứng viên có mặt không tự bầu → mẫu số của họ trừ 1 (PHASE-12 H4, phương án b)
            int basis = session.getKind() != null && present.test(cand) ? Math.max(1, totalVotersBasis - 1) : totalVotersBasis;
            BigDecimal ratio = BigDecimal.valueOf(agree * 100.0 / basis).setScale(2, RoundingMode.HALF_UP);
            cand.setVoteRatio(ratio);

            // Điều 13 NĐ 98/2023/NĐ-CP: Đạt khi tỷ lệ tán thành >= 84% tổng số thành viên Hội đồng
            // vòng 1 (biểu quyết xếp loại): >= 50% là đạt (2026-11-29); các vòng bầu CSTĐCS của đơn vị vẫn > 50%
            cand.setIsPassed(session.getKind() == VoteSessionKind.UNIT_RATING || session.getKind() == null
                    ? ratio.compareTo(threshold) >= 0 : ratio.compareTo(threshold) > 0);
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
                            .anyMatch(r -> "QUAN_TRI_VIEN_KHOA".equals(r.getName())));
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
                .attendeeCount(session.getAttendeeCount())
                .mode(session.getMode())
                .joinCode(unitRound(session) && session.getStatus() == VoteSessionStatus.OPENED && safeCanOperate(session) ? session.getJoinCode() : null)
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
                .overCeiling(showTallies ? Boolean.TRUE.equals(c.getOverCeiling()) : null)
                .overCeilingReason(showTallies ? c.getOverCeilingReason() : null)
                .build();
    }

    // ── Unit meeting: round 1 (agree with self rating) and round 2 (elect CSTĐCS) ─────────────

    private static final Set<AnnualEvaluationRating> GOOD = EnumSet.of(
            AnnualEvaluationRating.HOAN_THANH_TOT_NHIEM_VU, AnnualEvaluationRating.HOAN_THANH_XUAT_SAC_NHIEM_VU);
    private static final Set<String> SCHOOL_VOTERS = Set.of("ADMIN", "ADMIN_TCHC",
            "CHU_TICH_HD_TRUONG", "TV_HOI_DONG_TRUONG");

    /** Closes and tallies an open unit vote whose time is up; true when it did. */
    private boolean closeIfExpired(VoteSession session) {
        if (session.getStatus() != VoteSessionStatus.OPENED || session.getExpiresAt() == null || session.getExpiresAt().after(new Date())) return false;
        lock(session);
        if (session.getStatus() != VoteSessionStatus.OPENED) return true; // yêu cầu khác vừa đóng phiên
        // bình xét online: tỷ lệ tính trên số người đã bỏ phiếu; không ai bỏ phiếu thì không ai đạt
        int cast = (int) participationRepository.countBySessionId(session.getId());
        if (session.getKind() != null) session.setAttendeeCount(cast);
        session.setStatus(VoteSessionStatus.CLOSED);
        session.setClosedAt(session.getExpiresAt());
        tallyVotesForSession(session);
        sessionRepository.save(session);
        if (unitRound(session)) notifyMeetingResults(session.getPeriodId(), session.getDepartmentId());
        return true;
    }

    /** SELECT … FOR UPDATE trên phiên và nạp lại trạng thái mới nhất. */
    private VoteSession lock(VoteSession session) {
        if (em != null && em.contains(session)) em.refresh(session, jakarta.persistence.LockModeType.PESSIMISTIC_WRITE);
        return session;
    }

    private boolean ldttAfterMeeting(PersonalEvaluation e) {
        return outcome != null ? outcome.ldtt(e).eligible() : registered(e, "TITLE_LDTT_CN") && GOOD.contains(e.getUnitRating());
    }

    private boolean cstdcsAfterMeeting(PersonalEvaluation e) {
        return outcome != null ? outcome.cstdcs(e).eligible()
                : registered(e, "TITLE_CSTDCS") && registered(e, "TITLE_LDTT_CN") && GOOD.contains(e.getUnitRating());
    }

    private Optional<VoteSession> latest(String periodId, String departmentId, VoteSessionKind kind) {
        var s = sessionRepository.findFirstByPeriodIdAndDepartmentIdAndKindOrderByCreatedAtDesc(periodId, departmentId, kind);
        s.ifPresent(this::closeIfExpired);
        return s;
    }

    private List<PersonalEvaluation> declared(String periodId, List<User> staff) {
        List<PersonalEvaluation> list = evaluationRepository.findByPeriodIdAndUserIdIn(periodId, staff.stream().map(User::getId).toList()).stream()
                .filter(e -> e.getStatus() != null && e.getStatus().isApprovedForEmulation())
                .toList();
        if (outcome != null) outcome.warm(list); // xét cả khoa một lượt thay vì ~12 truy vấn / người
        return list;
    }

    private static boolean registered(PersonalEvaluation e, String title) {
        return e.getRegisteredTitlesJson() != null && e.getRegisteredTitlesJson().contains(title);
    }

    /**
     * Mở vòng bình xét online của đơn vị theo lịch (hệ thống gọi — không kiểm quyền người dùng): cả đơn vị bỏ phiếu trên hệ thống
     * tới expiresAt; số người dự = số người đã bỏ phiếu (tính khi đóng vòng).
     */
    public VoteSession openUnitRound(String periodId, String departmentId, VoteSessionKind kind, Date expiresAt, String actorId) {
        if (kind == null) throw new AppException(ErrorCode.INVALID_REQUEST, "Thiếu vòng bỏ phiếu.");
        requireMeetingOpen(periodId, departmentId);
        EvaluationPeriod period = periodRepository.findById(periodId)
                .orElseThrow(() -> new AppException(ErrorCode.INVALID_REQUEST, "Không tìm thấy đợt đánh giá."));
        // Danh sách bình xét phải được chốt (qua hạn duyệt hồ sơ) trước khi họp bỏ phiếu
        if (!fit.iuh.evaluation.policy.DossierWindowPolicy.isListFrozen(period, new Date())) {
            throw new AppException(ErrorCode.INVALID_REQUEST, "Chưa chốt danh sách bình xét: hồ sơ còn được duyệt / nộp lại đến "
                    + fit.iuh.evaluation.policy.DossierWindowPolicy.format(fit.iuh.evaluation.policy.DossierWindowPolicy.reviewDeadline(period))
                    + ". Chỉ mở bỏ phiếu sau mốc này (hoặc quản trị kết thúc sớm giai đoạn 2).");
        }
        var department = departmentRepository.findById(departmentId)
                .orElseThrow(() -> new AppException(ErrorCode.INVALID_REQUEST, "Không tìm thấy đơn vị."));
        var running = latest(periodId, departmentId, kind);
        if (running.isPresent()) {
            if (running.get().getStatus() == VoteSessionStatus.OPENED) return running.get();
            if (kind != VoteSessionKind.UNIT_CSTDCS_TIE) throw new AppException(ErrorCode.INVALID_REQUEST, "Vòng bỏ phiếu này đã kết thúc.");
            if (tieRoundDone(periodId, departmentId))
                throw new AppException(ErrorCode.INVALID_REQUEST, "Đã bầu lại 1 lần mà vẫn bằng tỷ lệ — Trưởng khoa chọn người lấy suất (ghi lý do).");
        }

        List<User> staff = userRepository.findByDepartment_Id(departmentId).stream().filter(User::isEvaluatedStaff).toList();
        var byId = staff.stream().collect(Collectors.toMap(User::getId, u -> u));
        List<PersonalEvaluation> evaluations = declared(periodId, staff);
        if (kind == VoteSessionKind.UNIT_CSTDCS_TIE) {
            // Bầu lại: chỉ những người đang bằng tỷ lệ ở suất cuối của vòng 2 (PHASE-12 H6)
            VoteSession r2 = latest(periodId, departmentId, VoteSessionKind.UNIT_CSTDCS)
                    .filter(s -> s.getStatus() == VoteSessionStatus.CLOSED || s.getStatus() == VoteSessionStatus.PUBLISHED)
                    .orElseThrow(() -> new AppException(ErrorCode.INVALID_REQUEST, "Chưa kết thúc vòng bầu CSTĐCS."));
            Set<String> tied = candidateRepository.findBySessionIdOrderByOrderIndexAsc(r2.getId()).stream()
                    .filter(c -> c.getIsPassed() == null).map(VoteCandidate::getEvaluationId).collect(Collectors.toSet());
            if (tied.isEmpty()) throw new AppException(ErrorCode.INVALID_REQUEST, "Không có người bằng phiếu cần bầu lại.");
            evaluations = evaluations.stream().filter(e -> tied.contains(e.getId())).toList();
        } else if (kind == VoteSessionKind.UNIT_CSTDCS) {
            var round1 = latest(periodId, departmentId, VoteSessionKind.UNIT_RATING)
                    .filter(s -> s.getStatus() != VoteSessionStatus.OPENED && s.getStatus() != VoteSessionStatus.CREATED)
                    .orElseThrow(() -> new AppException(ErrorCode.INVALID_REQUEST, "Phải đóng vòng bỏ phiếu xếp loại trước."));
            Set<String> inRound1 = candidateRepository.findBySessionIdOrderByOrderIndexAsc(round1.getId()).stream()
                    .map(VoteCandidate::getEvaluationId).filter(Objects::nonNull).collect(Collectors.toSet());
            long pending = evaluations.stream().filter(e -> inRound1.contains(e.getId()) && e.getUnitRating() == null).count();
            if (pending > 0) throw new AppException(ErrorCode.INVALID_REQUEST, "Còn " + pending + " người chưa được xếp loại lại.");
            // Chỉ người còn đạt CSTĐCS sau họp (mức đơn vị chốt + điểm tháng thật — PHASE-10 WP2)
            evaluations = evaluations.stream().filter(this::cstdcsAfterMeeting).toList();
        }
        if (evaluations.isEmpty()) throw new AppException(ErrorCode.INVALID_REQUEST,
                kind == VoteSessionKind.UNIT_CSTDCS ? "Không có ai còn đủ điều kiện CSTĐCS sau họp để bầu." : "Chưa có hồ sơ nào để bỏ phiếu.");
        Date now = new Date();
        boolean ratingRound = kind == VoteSessionKind.UNIT_RATING;
        VoteSession session = sessionRepository.save(VoteSession.builder()
                .periodId(periodId).departmentId(departmentId).kind(kind).academicYear(period.getAcademicYear())
                .title((ratingRound ? "Biểu quyết xếp loại " : kind == VoteSessionKind.UNIT_CSTDCS_TIE ? "Bầu lại CSTĐCS (bằng phiếu) " : "Bầu Chiến sĩ thi đua cơ sở ")
                        + department.getDepartmentName())
                .status(VoteSessionStatus.OPENED).openedAt(now)
                .expiresAt(expiresAt)
                .passingRatio(new BigDecimal("50.00"))
                .totalEligibleVoters(Math.max(1, members(departmentId).size())).totalParticipatedVoters(0)
                .mode("ELECTRONIC")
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
        if (!ratingRound) {
            Set<String> nominees = nomineesOf(session);
            session.setTotalEligibleVoters((int) Math.max(1, members(departmentId).stream().filter(u -> !isNominee(u, nominees)).count()));
            sessionRepository.save(session);
        }
        return session;
    }

    private static boolean cstdcsRound(VoteSession s) {
        return s.getKind() == VoteSessionKind.UNIT_CSTDCS || s.getKind() == VoteSessionKind.UNIT_CSTDCS_TIE;
    }

    /** Mã cán bộ (viết hoa) của các ứng viên trong vòng. */
    private Set<String> nomineesOf(VoteSession s) {
        List<VoteCandidate> list = s.getCandidates() != null && !s.getCandidates().isEmpty() ? s.getCandidates()
                : candidateRepository.findBySessionIdOrderByOrderIndexAsc(s.getId());
        return list.stream().map(VoteCandidate::getNomineeId).filter(Objects::nonNull).map(x -> x.toUpperCase()).collect(Collectors.toSet());
    }

    private static boolean isNominee(User u, Set<String> nominees) {
        return u != null && u.getPersonalId() != null && nominees.contains(u.getPersonalId().toUpperCase());
    }

    /** Applies the meeting outcome after a unit round is tallied. */
    void settleUnitRound(VoteSession session, List<VoteCandidate> candidates) {
        if (session.getKind() == VoteSessionKind.UNIT_RATING) {
            Map<String, VoteCandidate> byEval = new HashMap<>();
            for (var c : candidates) if (c.getEvaluationId() != null) byEval.putIfAbsent(c.getEvaluationId(), c);
            var evals = evaluationRepository.findAllById(byEval.keySet());
            for (var e : evals) {
                // passed: the meeting keeps the self rating; failed: wait for the unit to re-rate
                e.setUnitRating(Boolean.TRUE.equals(byEval.get(e.getId()).getIsPassed()) ? e.getSelfRating() : null);
                e.setUnitRatingNote(null);
            }
            evaluationRepository.saveAll(evals);
            return;
        }
        // UNIT_CSTDCS: chỉ người > 50%, xếp theo tỷ lệ; tối đa 15% số LĐTT sau họp (CV 882 tr.5).
        // Bằng tỷ lệ ở suất cuối: không tự chọn — bầu lại giữa những người đó (isPassed = null, PHASE-12 H6).
        boolean school = session.getKind().school();
        VoteSessionKind mainKind = school ? VoteSessionKind.SCHOOL_CSTDCS : VoteSessionKind.UNIT_CSTDCS;
        VoteSessionKind tieKind = school ? VoteSessionKind.SCHOOL_CSTDCS_TIE : VoteSessionKind.UNIT_CSTDCS_TIE;
        int ldtt = school ? 0 : ldttCount(session);
        int ceiling = school ? schoolReview().pool(session.getPeriodId()).slots() : EligibilityEngine.calculateUnitCstdcsCeiling(ldtt, null);
        int quota = school ? ceiling : effectiveQuota(ceiling, ldtt);
        VoteSession round2 = session;
        List<VoteCandidate> r2Candidates = candidates;
        int slots = quota;
        if (session.getKind() == tieKind) {
            round2 = latest(session.getPeriodId(), session.getDepartmentId(), mainKind).orElseThrow();
            r2Candidates = candidateRepository.findBySessionIdOrderByOrderIndexAsc(round2.getId());
            slots = quota - (int) r2Candidates.stream().filter(c -> Boolean.TRUE.equals(c.getIsPassed())).count();
        }
        // Vòng bầu lại chỉ xếp hạng những người đã đạt > 50% ở vòng 2: không loại ai vì dưới 50% ở vòng này;
        // vẫn bằng ở suất cuối (kể cả không ai bỏ phiếu → cùng 0%) thì giữ "bằng tỷ lệ" để Trưởng khoa chọn
        List<VoteCandidate> passed = candidates.stream().filter(c -> session.getKind() == tieKind || Boolean.TRUE.equals(c.getIsPassed()))
                .sorted(Comparator.comparing(VoteCandidate::getVoteRatio).reversed()).toList();
        candidates.forEach(c -> c.setIsPassed(false));
        String tie = "";
        if (passed.size() <= slots) {
            passed.forEach(c -> c.setIsPassed(true));
        } else if (slots > 0) {
            BigDecimal cut = passed.get(slots - 1).getVoteRatio();
            if (passed.get(slots).getVoteRatio().compareTo(cut) == 0) {
                List<String> tied = new ArrayList<>();
                for (VoteCandidate c : passed) {
                    int cmp = c.getVoteRatio().compareTo(cut);
                    if (cmp > 0) c.setIsPassed(true);
                    else if (cmp == 0) { c.setIsPassed(null); tied.add(c.getNomineeName()); }
                }
                long taken = passed.stream().filter(c -> c.getVoteRatio().compareTo(cut) > 0).count();
                tie = " — Bằng tỷ lệ ở suất cuối (" + cut + "%): " + String.join(", ", tied) + ". Bầu lại để chọn " + (slots - taken) + " người.";
            } else {
                for (int i = 0; i < slots; i++) passed.get(i).setIsPassed(true);
            }
        }
        if (session.getKind() == tieKind) {
            // Áp kết quả bầu lại vào vòng 2 (vòng 2 là kết quả chính thức)
            Map<String, Boolean> result = new HashMap<>();
            candidates.forEach(c -> result.put(c.getEvaluationId(), c.getIsPassed()));
            for (VoteCandidate c : r2Candidates) if (result.containsKey(c.getEvaluationId())) c.setIsPassed(result.get(c.getEvaluationId()));
            candidateRepository.saveAll(r2Candidates);
            round2.setNote(java.util.Objects.toString(round2.getNote(), "").replaceAll(" — Bằng tỷ lệ ở suất cuối.*$", "")
                    + (tie.isEmpty() ? " — Đã bầu lại giữa những người bằng tỷ lệ." : tie));
            sessionRepository.save(round2);
            session.setNote("Bầu lại cho " + slots + " suất" + tie);
            return;
        }
        if (school) {
            session.setNote("Suất CSTĐCS thêm của Hội đồng trường: " + quota + tie);
            return;
        }
        session.setNote("Chỉ tiêu CSTĐCS: " + ceiling + " (15% của " + ldtt + " cá nhân đạt LĐTT)"
                + (ceiling < quota ? " — đơn vị dưới 7 LĐTT: được bầu 1 người, cần giải trình khi nộp hồ sơ (S2-D1)" : "") + tie);
    }

    private static int rank(AnnualEvaluationRating r) {
        return switch (r) {
            case HOAN_THANH_XUAT_SAC_NHIEM_VU -> 4;
            case HOAN_THANH_TOT_NHIEM_VU -> 3;
            case HOAN_THANH_NHIEM_VU -> 2;
            default -> 1;
        };
    }

    private static int votes(VoteCandidate c) {
        return c.getAgreeVotes() == null ? 0 : c.getAgreeVotes();
    }

    private int ldttCount(VoteSession session) {
        List<User> staff = userRepository.findByDepartment_Id(session.getDepartmentId()).stream().filter(User::isEvaluatedStaff).toList();
        return (int) declared(session.getPeriodId(), staff).stream().filter(this::ldttAfterMeeting).count();
    }

    /** Số người được bầu: chỉ tiêu 15%; đơn vị có LĐTT nhưng chỉ tiêu 0 (dưới 7 LĐTT) vẫn bầu 1 người kèm giải trình (S2-D1). */
    private static int effectiveQuota(int ceiling, int ldtt) {
        return ceiling == 0 && ldtt > 0 ? 1 : ceiling;
    }

    private int cstdcsQuota(VoteSession session) {
        int ldtt = ldttCount(session);
        return effectiveQuota(EligibilityEngine.calculateUnitCstdcsCeiling(ldtt, null), ldtt);
    }

    /** Nhập kết quả phiếu giấy — chỉ còn cho Hội đồng trường (đơn vị bình xét online). */
    private static final String PAPER_MODE = "PAPER";

    private static boolean unitRound(VoteSession s) {
        return s.getKind() != null && !s.getKind().school();
    }

    private static boolean schoolRound(VoteSession s) {
        return s.getKind() != null && s.getKind().school();
    }

    /** Phiên duyệt khoa của Hội đồng trường chỉ đi qua SchoolCouncilService (phiếu theo thành viên đã chốt). */
    private static void rejectSchoolUnit(VoteSession s) {
        if (s.getKind() == VoteSessionKind.SCHOOL_UNIT)
            throw new AppException(ErrorCode.INVALID_REQUEST, "Phiên duyệt khoa của Hội đồng trường — thao tác ở trang Hội đồng trường.");
    }

    /** Thành viên đơn vị được dự họp / bỏ phiếu: mọi tài khoản đang hoạt động của đơn vị (PHASE-12 H1). */
    private List<User> members(String departmentId) {
        return userRepository.findByDepartment_Id(departmentId).stream().filter(u -> !u.isDisabled()).toList();
    }

    /**
     * TẠM TẮT (2026-11-24, theo yêu cầu chủ dự án): chưa bắt 2/3 thành viên dự họp / bỏ phiếu (PHASE-12 H2).
     * Bật lại: đổi thành true — áp cho số người dự họp khi mở vòng, số phiếu khi đóng vòng và khi hết giờ.
     */
    static final boolean REQUIRE_TWO_THIRDS = false;

    /** Số người dự họp / số phiếu tối thiểu: 2/3 thành viên đơn vị khi bật, ngược lại chỉ cần 1. */
    static int quorum(int members) {
        return REQUIRE_TWO_THIRDS ? (int) Math.ceil(members * 2 / 3.0) : 1;
    }

    /** Khoá mọi thao tác họp: đợt không mở, quá hạn nộp đơn vị, hoặc hồ sơ đơn vị đã nộp (PHASE-12 H9). */
    @Override
    @Transactional(readOnly = true)
    public boolean meetingFinished(String periodId, String departmentId) {
        var r1 = latest(periodId, departmentId, VoteSessionKind.UNIT_RATING)
                .filter(s -> s.getStatus() == VoteSessionStatus.CLOSED || s.getStatus() == VoteSessionStatus.PUBLISHED);
        if (r1.isEmpty()) {
            // không có hồ sơ nào trong danh sách bình xét (đã chốt): không có gì để bỏ phiếu — coi như họp xong
            var period = periodRepository.findById(periodId).orElse(null);
            List<User> staff = userRepository.findByDepartment_Id(departmentId).stream().filter(User::isEvaluatedStaff).toList();
            if (period == null || !fit.iuh.evaluation.policy.DossierWindowPolicy.isListFrozen(period, new Date())
                    || !declared(periodId, staff).isEmpty()) return false;
            UnitVoteSchedule plan = dossierRepository == null ? null
                    : dossierRepository.findByPeriodIdAndDepartmentId(periodId, departmentId).map(VotingServiceImpl::scheduleOf).orElse(null);
            return plan != null && plan.round1Start() != null && !new Date().before(plan.round1Start());
        }
        // còn người không đạt vòng 1 chưa được xếp loại lại
        List<String> failedIds = candidateRepository.findBySessionIdOrderByOrderIndexAsc(r1.get().getId()).stream()
                .filter(c -> !Boolean.TRUE.equals(c.getIsPassed()) && c.getEvaluationId() != null)
                .map(VoteCandidate::getEvaluationId).toList();
        if (!failedIds.isEmpty() && evaluationRepository.findAllById(failedIds).stream().anyMatch(e -> e.getUnitRating() == null)) return false;
        if (latest(periodId, departmentId, VoteSessionKind.UNIT_CSTDCS_TIE).filter(s -> s.getStatus() == VoteSessionStatus.OPENED).isPresent()) return false;
        var r2 = latest(periodId, departmentId, VoteSessionKind.UNIT_CSTDCS);
        if (r2.isPresent()) {
            if (r2.get().getStatus() != VoteSessionStatus.CLOSED && r2.get().getStatus() != VoteSessionStatus.PUBLISHED) return false;
            return candidateRepository.findBySessionIdOrderByOrderIndexAsc(r2.get().getId()).stream().noneMatch(c -> c.getIsPassed() == null);
        }
        // chưa có vòng 2: xong khi không ai còn đủ điều kiện CSTĐCS (không mở vòng 2 — H11)
        List<User> staff = userRepository.findByDepartment_Id(departmentId).stream().filter(User::isEvaluatedStaff).toList();
        return declared(periodId, staff).stream().noneMatch(this::cstdcsAfterMeeting);
    }

    private void requireMeetingOpen(String periodId, String departmentId) {
        var period = periodRepository.findById(periodId).orElseThrow(() -> new AppException(ErrorCode.INVALID_REQUEST, "Không tìm thấy đợt đánh giá."));
        if (period.getStatus() != fit.iuh.evaluation.entity.enums.PeriodStatus.OPEN)
            throw new AppException(ErrorCode.INVALID_REQUEST, "Đợt đánh giá không còn mở — không thao tác họp được.");
        String notStarted = fit.iuh.evaluation.policy.DossierWindowPolicy.meetingNotStartedReason(period, new Date());
        if (notStarted != null) throw new AppException(ErrorCode.INVALID_REQUEST, notStarted);
        if (period.getUnitDeadline() != null && new Date().after(period.getUnitDeadline()))
            throw new AppException(ErrorCode.INVALID_REQUEST, "Đã quá hạn nộp hồ sơ đơn vị — không thao tác họp được.");
        if (dossierRepository != null) {
            var d = dossierRepository.findByPeriodIdAndDepartmentId(periodId, departmentId).orElse(null);
            if (d != null && d.getStatus() != null && d.getStatus() != fit.iuh.evaluation.entity.enums.EmulationDossierStatus.DRAFT
                    && d.getStatus() != fit.iuh.evaluation.entity.enums.EmulationDossierStatus.RETURNED)
                throw new AppException(ErrorCode.INVALID_REQUEST, "Hồ sơ đơn vị đã nộp — kết quả họp đã chốt (mở lại khi hồ sơ bị trả về).");
        }
        // Họp xong (đã đóng vòng 2) thì kết quả chốt hẳn — kể cả khi hồ sơ bị trả về: không xếp loại lại, không huỷ / mở vòng
        if (meetingFinished(periodId, departmentId))
            throw new AppException(ErrorCode.INVALID_REQUEST, "Cuộc họp đã kết thúc (đã xong vòng bầu CSTĐCS) — kết quả họp đã chốt.");
    }

    @Override
    @Transactional
    public List<CstdcsPreviewItem> cstdcsPreview(String periodId, String departmentId) {
        access.requireDepartment(departmentId);
        List<User> staff = userRepository.findByDepartment_Id(departmentId).stream().filter(User::isEvaluatedStaff).toList();
        var names = staff.stream().collect(Collectors.toMap(User::getId, User::getFullName, (a, b) -> a));
        return declared(periodId, staff).stream()
                .filter(e -> registered(e, "TITLE_CSTDCS"))
                .map(e -> {
                    var v = outcome != null ? outcome.cstdcs(e) : null;
                    boolean ok = v != null ? v.eligible() : cstdcsAfterMeeting(e);
                    return new CstdcsPreviewItem(e.getId(), names.get(e.getUserId()),
                            e.getUnitRating() == null ? null : e.getUnitRating().name(), ok, v == null ? List.of() : v.reasons());
                })
                .toList();
    }

    @Override
    @Transactional
    public PersonalEvaluation rerate(String evaluationId, AnnualEvaluationRating rating, String note, String actorId) {
        if (rating == null) throw new AppException(ErrorCode.INVALID_REQUEST, "Chọn mức xếp loại.");
        String reason = note == null ? "" : note.trim();
        if (reason.isEmpty())
            throw new AppException(ErrorCode.INVALID_REQUEST, "Ghi lý do xếp loại (đơn vị không đồng ý mức tự xếp loại ở vòng 1).");
        PersonalEvaluation e = evaluationRepository.findById(evaluationId)
                .orElseThrow(() -> new AppException(ErrorCode.INVALID_REQUEST, "Không tìm thấy hồ sơ."));
        User owner = userRepository.findById(e.getUserId())
                .orElseThrow(() -> new AppException(ErrorCode.INVALID_REQUEST, "Không tìm thấy viên chức."));
        String deptId = owner.getDepartment() == null ? null : owner.getDepartment().getId();
        String periodId = e.getPeriod().getId();
        access.requireMeetingOperator(periodId, deptId);
        requireMeetingOpen(periodId, deptId);
        if (e.getSelfRating() != null && rank(rating) > rank(e.getSelfRating()))
            throw new AppException(ErrorCode.INVALID_REQUEST, "Xếp loại lại chỉ được giữ nguyên hoặc hạ so với mức tự đánh giá.");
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
        PersonalEvaluation saved = evaluationRepository.save(e);
        eventPublisherNotifyRerated(saved, rating, reason);
        notifyMeetingResults(periodId, deptId);
        // xếp loại lại xong người cuối cùng → mở vòng 2 ngay (theo lịch của Trưởng khoa)
        dossierRepository.findByPeriodIdAndDepartmentIdWithLock(periodId, deptId).ifPresent(this::advance);
        return saved;
    }

    @Override
    @Transactional
    public VoteSessionResponseDto currentUnitSession(String periodId, String departmentId, VoteSessionKind kind, String actorId) {
        // Thành viên đơn vị xem được phiên của đơn vị mình (để bỏ phiếu); toàn trường xem mọi đơn vị
        if (!access.isSchool() && !access.isCouncilMember()
                && (departmentId == null || !departmentId.equals(fit.iuh.evaluation.policy.EvaluationAccessPolicy.departmentOf(access.currentUser())))) {
            throw new AppException(ErrorCode.UNAUTHORIZED, "Chỉ xem được phiên bỏ phiếu của đơn vị mình.");
        }
        return latest(periodId, departmentId, kind).map(s -> toResponseDto(s, actorId)).orElse(null);
    }

    @Override
    @Transactional
    public List<VoteSessionResponseDto> openForMe(String actorId) {
        User me = userRepository.findByPersonalId(actorId).orElse(null);
        if (me == null) return List.of();
        String deptId = me.getDepartment() == null ? null : me.getDepartment().getId();
        if (deptId != null) advanceDepartment(deptId);
        boolean schoolVoter = me.getRoles() != null && me.getRoles().stream().anyMatch(r -> SCHOOL_VOTERS.contains(r.getName()));
        return sessionRepository.findByStatus(VoteSessionStatus.OPENED).stream()
                .filter(s -> s.getKind() != VoteSessionKind.SCHOOL_UNIT)
                .filter(s -> !closeIfExpired(s))
                .filter(s -> s.getDepartmentId() == null ? (schoolRound(s) ? councilMember(me) : schoolVoter)
                        : unitRound(s) && !me.isDisabled() && s.getDepartmentId().equals(deptId)
                        && !(cstdcsRound(s) && isNominee(me, nomineesOf(s))))
                .map(s -> toResponseDto(s, actorId)).toList();
    }


    // ── Bằng tỷ lệ sau 1 lần bầu lại: chủ trì chọn; báo kết quả họp cho viên chức ──────────────

    /** Đã bầu lại 1 lần (vòng bầu lại đã đóng): không bầu lại nữa, chủ trì chọn đủ suất còn lại. */
    private boolean tieRoundDone(String periodId, String departmentId) {
        return latest(periodId, departmentId, VoteSessionKind.UNIT_CSTDCS_TIE)
                .filter(s -> s.getStatus() == VoteSessionStatus.CLOSED || s.getStatus() == VoteSessionStatus.PUBLISHED).isPresent();
    }

    @Override
    @Transactional
    public VoteSessionResponseDto pickTiedCstdcs(String periodId, String departmentId, java.util.Collection<String> evaluationIds,
                                                String reason, String actorId) {
        access.requireMeetingOperator(periodId, departmentId);
        requireMeetingOpen(periodId, departmentId);
        if (reason == null || reason.isBlank()) throw new AppException(ErrorCode.INVALID_REQUEST, "Nhập lý do chọn.");
        UnitVoteSchedule plan = dossierRepository.findByPeriodIdAndDepartmentId(periodId, departmentId).map(VotingServiceImpl::scheduleOf).orElse(null);
        boolean noRound3 = plan == null || !plan.round3Enabled();
        if (!tieRoundDone(periodId, departmentId) && !noRound3)
            throw new AppException(ErrorCode.INVALID_REQUEST, "Đang chờ vòng 3 (bầu lại giữa những người bằng phiếu) — chỉ chọn khi vòng 3 vẫn bằng phiếu.");
        VoteSession r2 = latest(periodId, departmentId, VoteSessionKind.UNIT_CSTDCS)
                .orElseThrow(() -> new AppException(ErrorCode.INVALID_REQUEST, "Chưa có vòng bầu CSTĐCS."));
        // chỉ khoá dòng (SELECT … FOR UPDATE), không refresh: refresh lan (cascade) xuống danh sách ứng viên đã nạp ở bước
        // kiểm tra họp (meetingFinished) → NullPointerException trong Hibernate khi Trưởng khoa chọn người bằng tỷ lệ
        if (em != null && em.contains(r2)) em.lock(r2, jakarta.persistence.LockModeType.PESSIMISTIC_WRITE);
        List<VoteCandidate> list = candidateRepository.findBySessionIdOrderByOrderIndexAsc(r2.getId());
        List<VoteCandidate> tied = list.stream().filter(c -> c.getIsPassed() == null).toList();
        if (tied.isEmpty()) throw new AppException(ErrorCode.INVALID_REQUEST, "Không còn ai bằng tỷ lệ.");
        int slots = cstdcsQuota(r2) - (int) list.stream().filter(c -> Boolean.TRUE.equals(c.getIsPassed())).count();
        Set<String> chosen = evaluationIds == null ? Set.of() : new HashSet<>(evaluationIds);
        if (chosen.size() != slots || tied.stream().filter(c -> chosen.contains(c.getEvaluationId())).count() != slots)
            throw new AppException(ErrorCode.INVALID_REQUEST, "Chọn đúng " + slots + " người trong số những người đang bằng tỷ lệ.");
        tied.forEach(c -> c.setIsPassed(chosen.contains(c.getEvaluationId())));
        candidateRepository.saveAll(list);
        String names = tied.stream().filter(c -> Boolean.TRUE.equals(c.getIsPassed())).map(VoteCandidate::getNomineeName)
                .collect(Collectors.joining(", "));
        r2.setNote(Objects.toString(r2.getNote(), "").replaceAll(" — Bằng tỷ lệ ở suất cuối.*$", "")
                + (tieRoundDone(periodId, departmentId) ? " — Bầu lại vẫn bằng tỷ lệ" : " — Bằng tỷ lệ ở suất cuối") + ": Trưởng khoa chọn " + names + ". Lý do: " + reason.trim());
        VoteSession saved = sessionRepository.save(r2);
        notifyMeetingResults(periodId, departmentId);
        return toResponseDto(saved, actorId);
    }

    @Override
    @Transactional
    public VoteSessionResponseDto overCeilingCstdcs(String periodId, String departmentId, String evaluationId, boolean add, String reason, String actorId) {
        access.requireMeetingOperator(periodId, departmentId);
        // không dùng requireMeetingOpen: vượt trần chỉ có sau khi họp xong (vòng 2 đóng); khóa ở mốc nộp hồ sơ đơn vị
        var period = periodRepository.findById(periodId).orElseThrow(() -> new AppException(ErrorCode.INVALID_REQUEST, "Không tìm thấy đợt đánh giá."));
        if (period.getStatus() != fit.iuh.evaluation.entity.enums.PeriodStatus.OPEN)
            throw new AppException(ErrorCode.INVALID_REQUEST, "Đợt đánh giá không còn mở.");
        if (period.getUnitDeadline() != null && new Date().after(period.getUnitDeadline()))
            throw new AppException(ErrorCode.INVALID_REQUEST, "Đã quá hạn nộp hồ sơ đơn vị.");
        var dossier = dossierRepository.findByPeriodIdAndDepartmentId(periodId, departmentId).orElse(null);
        if (dossier != null && !editableDossier(dossier)) throw new AppException(ErrorCode.INVALID_REQUEST, "Hồ sơ đơn vị đã nộp — không sửa đề nghị CSTĐCS.");
        VoteSession r2 = latest(periodId, departmentId, VoteSessionKind.UNIT_CSTDCS)
                .orElseThrow(() -> new AppException(ErrorCode.INVALID_REQUEST, "Chưa có vòng bầu CSTĐCS."));
        if (r2.getStatus() != VoteSessionStatus.CLOSED && r2.getStatus() != VoteSessionStatus.PUBLISHED)
            throw new AppException(ErrorCode.INVALID_REQUEST, "Vòng bầu CSTĐCS chưa kết thúc.");
        if (em != null && em.contains(r2)) em.lock(r2, jakarta.persistence.LockModeType.PESSIMISTIC_WRITE);
        List<VoteCandidate> list = candidateRepository.findBySessionIdOrderByOrderIndexAsc(r2.getId());
        if (list.stream().anyMatch(c -> c.getIsPassed() == null))
            throw new AppException(ErrorCode.INVALID_REQUEST, "Còn người bằng tỷ lệ ở suất cuối — chọn người lấy suất trước.");
        VoteCandidate c = list.stream().filter(x -> Objects.equals(x.getEvaluationId(), evaluationId)).findFirst()
                .orElseThrow(() -> new AppException(ErrorCode.INVALID_REQUEST, "Người này không có trong vòng bầu CSTĐCS."));
        if (add) {
            if (reason == null || reason.isBlank()) throw new AppException(ErrorCode.INVALID_REQUEST, "Nhập lý do đề nghị vượt trần.");
            if (Boolean.TRUE.equals(c.getIsPassed())) throw new AppException(ErrorCode.INVALID_REQUEST, c.getNomineeName() + " đã được bầu CSTĐCS.");
            // chỉ người được tập thể tín nhiệm (trên 50% phiếu, như điều kiện được bầu) mới đề nghị vượt trần
            if (c.getVoteRatio() == null || c.getVoteRatio().compareTo(new BigDecimal("50.00")) <= 0)
                throw new AppException(ErrorCode.INVALID_REQUEST, c.getNomineeName() + " không được trên 50% phiếu đồng ý — không đề nghị vượt trần được.");
            c.setIsPassed(true);
            c.setOverCeiling(true);
            c.setOverCeilingReason(reason.trim().length() > 2000 ? reason.trim().substring(0, 2000) : reason.trim());
        } else {
            if (!Boolean.TRUE.equals(c.getOverCeiling())) throw new AppException(ErrorCode.INVALID_REQUEST, c.getNomineeName() + " không được đề nghị vượt trần.");
            c.setIsPassed(false);
            c.setOverCeiling(false);
            c.setOverCeilingReason(null);
        }
        candidateRepository.save(c);
        return toResponseDto(r2, actorId);
    }

    private static String ratingLabel(AnnualEvaluationRating r) {
        if (r == null) return "chưa xếp loại";
        return switch (r) {
            case HOAN_THANH_XUAT_SAC_NHIEM_VU -> "Hoàn thành xuất sắc nhiệm vụ";
            case HOAN_THANH_TOT_NHIEM_VU -> "Hoàn thành tốt nhiệm vụ";
            case HOAN_THANH_NHIEM_VU -> "Hoàn thành nhiệm vụ";
            case KHONG_HOAN_THANH_NHIEM_VU -> "Không hoàn thành nhiệm vụ";
        };
    }

    /** Họp xong: báo từng viên chức kết quả bình xét của đơn vị (một lần — dedup theo hồ sơ), xem chi tiết ở trang Tổng quan. */
    private void notifyMeetingResults(String periodId, String departmentId) {
        if (eventPublisher == null || departmentId == null || !meetingFinished(periodId, departmentId)) return;
        List<User> staff = userRepository.findByDepartment_Id(departmentId).stream().filter(User::isEvaluatedStaff).toList();
        Set<String> cstdcs = latest(periodId, departmentId, VoteSessionKind.UNIT_CSTDCS)
                .map(r2 -> candidateRepository.findBySessionIdOrderByOrderIndexAsc(r2.getId()).stream()
                        .filter(c -> Boolean.TRUE.equals(c.getIsPassed())).map(VoteCandidate::getEvaluationId).collect(Collectors.toSet()))
                .orElse(Set.of());
        for (PersonalEvaluation e : declared(periodId, staff)) {
            StringBuilder text = new StringBuilder("Đơn vị đã bình xét: xếp loại " + ratingLabel(e.getUnitRating()));
            if (registered(e, "TITLE_LDTT_CN")) text.append("; Lao động tiên tiến: ").append(ldttAfterMeeting(e) ? "đạt" : "không đạt");
            if (registered(e, "TITLE_CSTDCS")) text.append("; Chiến sĩ thi đua cơ sở: ").append(cstdcs.contains(e.getId()) ? "được bầu" : "không được bầu");
            text.append(". Kết quả trình cấp Trường xem xét; xem chi tiết ở trang Tổng quan.");
            eventPublisher.publishEvent(fit.iuh.evaluation.event.NotifyEvent.toUsers(List.of(e.getUserId()), "MEETING_RESULT",
                    "Kết quả bình xét của đơn vị", text.toString(), "/evaluation/dashboard", "MEETING_RESULT:" + e.getId()));
        }
    }


    // ── Phòng bỏ phiếu theo mã của vòng; hoàn thành họp (chữ ký Trưởng đơn vị cho Mẫu 6) ──────────

    @Override
    @Transactional
    public String completeMeeting(String periodId, String departmentId, String signature, String actorId) {
        access.requireMeetingOperator(periodId, departmentId);
        if (!meetingFinished(periodId, departmentId)) throw new AppException(ErrorCode.INVALID_REQUEST, "Cuộc họp chưa kết thúc.");
        var dept = departmentRepository.findById(departmentId).orElseThrow(() -> new AppException(ErrorCode.INVALID_REQUEST, "Không tìm thấy đơn vị."));
        User leader = (dept.getHeadUserId() == null ? Optional.<User>empty() : userRepository.findById(dept.getHeadUserId()))
                .or(() -> userRepository.findByDepartment_IdAndRoles_Name(departmentId, "QUAN_TRI_VIEN_KHOA"))
                .orElseThrow(() -> new AppException(ErrorCode.INVALID_REQUEST, "Đơn vị chưa có trưởng đơn vị để ký Báo cáo thành tích (Mẫu 6)."));
        Set<String> elected = latest(periodId, departmentId, VoteSessionKind.UNIT_CSTDCS)
                .map(r2 -> candidateRepository.findBySessionIdOrderByOrderIndexAsc(r2.getId()).stream()
                        .filter(c -> Boolean.TRUE.equals(c.getIsPassed())).map(VoteCandidate::getEvaluationId).collect(Collectors.toSet()))
                .orElse(Set.of());
        if (elected.isEmpty()) return "Không có ai được bầu CSTĐCS — không cần chữ ký Trưởng đơn vị trên Mẫu 6.";
        // ký tại chỗ (2026-11-28); không gửi chữ ký thì dùng chữ ký Profile như trước
        boolean signedHere = signature != null && !signature.isBlank();
        if (signedHere) fit.iuh.shared.util.SignatureImages.requireValid(signature);
        String sig = signedHere ? signature : leader.getSignatureUrl();
        if (sig == null || sig.isBlank())
            throw new AppException(ErrorCode.INVALID_REQUEST, "Cần chữ ký Trưởng đơn vị để ký Mẫu 6 của người được bầu CSTĐCS — ký tại chỗ hoặc thêm chữ ký vào Profile.");
        List<PersonalEvaluation> evals = evaluationRepository.findAllById(elected);
        for (PersonalEvaluation e : evals) {
            // bản sao riêng: đổi chữ ký Profile sau này không đổi hồ sơ đã ký
            e.setLeaderSignatureUrl(sig);
            e.setLeaderSignerName(leader.getFullName());
        }
        evaluationRepository.saveAll(evals);
        return "Đã ký Mẫu 6 (chữ ký Trưởng đơn vị " + leader.getFullName() + ") cho " + evals.size() + " người được bầu CSTĐCS.";
    }

    private boolean safeCanOperate(VoteSession s) {
        try { return access.canOperateMeeting(s.getPeriodId(), s.getDepartmentId()); } catch (Exception e) { return false; }
    }

    // ── Bình xét online (2026-11-25): Trưởng khoa đặt lịch 3 vòng, hệ thống tự mở / đóng ─────────────

    private static final com.fasterxml.jackson.databind.ObjectMapper SCHEDULE_JSON = new com.fasterxml.jackson.databind.ObjectMapper();
    /** Cho phép giờ bắt đầu vòng 1 lệch về trước "bây giờ" một chút (người dùng chọn giờ hiện tại rồi bấm lưu). */
    private static final long START_SLACK_MS = 10L * 60 * 1000;

    static UnitVoteSchedule scheduleOf(fit.iuh.evaluation.entity.EmulationDossier d) {
        if (d == null || d.getVoteScheduleJson() == null || d.getVoteScheduleJson().isBlank()) return null;
        try {
            return SCHEDULE_JSON.readValue(d.getVoteScheduleJson(), UnitVoteSchedule.class);
        } catch (Exception e) {
            log.warn("Lịch bỏ phiếu hỏng ở hồ sơ {}: {}", d.getId(), e.getMessage());
            return null;
        }
    }

    private static void writeSchedule(fit.iuh.evaluation.entity.EmulationDossier d, UnitVoteSchedule s) {
        try {
            d.setVoteScheduleJson(SCHEDULE_JSON.writeValueAsString(s));
        } catch (Exception e) {
            throw new AppException(ErrorCode.INVALID_REQUEST, "Không lưu được lịch bỏ phiếu.");
        }
    }

    /** Vòng gần nhất còn hiệu lực (không tính vòng đã huỷ trước đây). */
    private Optional<VoteSession> live(String periodId, String departmentId, VoteSessionKind kind) {
        return latest(periodId, departmentId, kind).filter(s -> s.getStatus() != VoteSessionStatus.CANCELLED);
    }

    private static boolean closed(VoteSession s) {
        return s.getStatus() == VoteSessionStatus.CLOSED || s.getStatus() == VoteSessionStatus.PUBLISHED;
    }

    private static boolean editableDossier(fit.iuh.evaluation.entity.EmulationDossier d) {
        return d == null || d.getStatus() == null || d.getStatus() == fit.iuh.evaluation.entity.enums.EmulationDossierStatus.DRAFT
                || d.getStatus() == fit.iuh.evaluation.entity.enums.EmulationDossierStatus.RETURNED;
    }

    /** Số người không đạt vòng 1 còn chờ Trưởng khoa xếp loại lại (0 nếu vòng 1 chưa đóng hoặc đã mở vòng 2). */
    private int pendingRerates(String periodId, String departmentId) {
        var r1 = live(periodId, departmentId, VoteSessionKind.UNIT_RATING).filter(VotingServiceImpl::closed);
        if (r1.isEmpty() || live(periodId, departmentId, VoteSessionKind.UNIT_CSTDCS).isPresent()) return 0;
        List<String> failed = candidateRepository.findBySessionIdOrderByOrderIndexAsc(r1.get().getId()).stream()
                .filter(c -> !Boolean.TRUE.equals(c.getIsPassed()) && c.getEvaluationId() != null).map(VoteCandidate::getEvaluationId).toList();
        return failed.isEmpty() ? 0 : (int) evaluationRepository.findAllById(failed).stream().filter(e -> e.getUnitRating() == null).count();
    }

    @Override
    @Transactional
    public UnitVoteScheduleView unitSchedule(String periodId, String departmentId) {
        access.requireDepartment(departmentId);
        EvaluationPeriod period = periodRepository.findById(periodId)
                .orElseThrow(() -> new AppException(ErrorCode.INVALID_REQUEST, "Không tìm thấy đợt đánh giá."));
        var d = dossierRepository.findByPeriodIdAndDepartmentIdWithLock(periodId, departmentId).orElse(null);
        if (d != null) advance(d);
        return view(period, d);
    }

    private UnitVoteScheduleView view(EvaluationPeriod period, fit.iuh.evaluation.entity.EmulationDossier d) {
        boolean operator;
        try { operator = access.canOperateMeeting(period.getId(), d == null ? null : d.getDepartmentId()); } catch (Exception e) { operator = false; }
        if (d == null) {
            try { operator = access.has(fit.iuh.evaluation.policy.EvaluationAccessPolicy.UNIT_APPROVERS); } catch (Exception e) { operator = false; }
        }
        boolean editable = operator && period.getStatus() == fit.iuh.evaluation.entity.enums.PeriodStatus.OPEN && editableDossier(d)
                && (period.getUnitDeadline() == null || new Date().before(period.getUnitDeadline()))
                && (d == null || !meetingFinished(period.getId(), d.getDepartmentId()));
        return new UnitVoteScheduleView(scheduleOf(d), fit.iuh.evaluation.policy.DossierWindowPolicy.reviewDeadline(period), period.getUnitDeadline(),
                d == null ? 0 : pendingRerates(period.getId(), d.getDepartmentId()), editable);
    }

    @Override
    @Transactional
    public UnitVoteScheduleView saveUnitSchedule(String periodId, String departmentId, UnitVoteSchedule in, String actorId) {
        access.requireMeetingOperator(periodId, departmentId);
        if (in == null) throw new AppException(ErrorCode.INVALID_REQUEST, "Nhập lịch bỏ phiếu.");
        EvaluationPeriod period = periodRepository.findById(periodId)
                .orElseThrow(() -> new AppException(ErrorCode.INVALID_REQUEST, "Không tìm thấy đợt đánh giá."));
        Date now = new Date();
        if (period.getStatus() != fit.iuh.evaluation.entity.enums.PeriodStatus.OPEN)
            throw new AppException(ErrorCode.INVALID_REQUEST, "Đợt đánh giá không còn mở.");
        if (period.getUnitDeadline() != null && now.after(period.getUnitDeadline()))
            throw new AppException(ErrorCode.INVALID_REQUEST, "Đã quá hạn nộp hồ sơ đơn vị — không đặt lịch được.");
        var d = dossierRepository.findByPeriodIdAndDepartmentIdWithLock(periodId, departmentId)
                .orElseGet(() -> dossierRepository.save(fit.iuh.evaluation.entity.EmulationDossier.builder().period(period).departmentId(departmentId)
                        .status(fit.iuh.evaluation.entity.enums.EmulationDossierStatus.DRAFT).createdBy(actorId).build()));
        if (!editableDossier(d)) throw new AppException(ErrorCode.INVALID_REQUEST, "Hồ sơ đơn vị đã nộp — không đổi lịch được.");
        if (meetingFinished(periodId, departmentId)) throw new AppException(ErrorCode.INVALID_REQUEST, "Bình xét đã xong — không đổi lịch được.");

        // vòng đã mở giữ nguyên giờ đã đặt
        UnitVoteSchedule old = scheduleOf(d);
        boolean r1 = live(periodId, departmentId, VoteSessionKind.UNIT_RATING).isPresent();
        boolean r2 = live(periodId, departmentId, VoteSessionKind.UNIT_CSTDCS).isPresent();
        boolean r3 = live(periodId, departmentId, VoteSessionKind.UNIT_CSTDCS_TIE).isPresent();
        if (r3 && !in.round3Enabled()) throw new AppException(ErrorCode.INVALID_REQUEST, "Vòng 3 đã mở — không bỏ được.");
        UnitVoteSchedule s = new UnitVoteSchedule(
                r1 && old != null ? old.round1Start() : in.round1Start(), r1 && old != null ? old.round1End() : in.round1End(),
                r2 && old != null ? old.round2Start() : in.round2Start(), r2 && old != null ? old.round2End() : in.round2End(),
                in.round3Enabled(),
                in.round3Enabled() ? (r3 && old != null ? old.round3Start() : in.round3Start()) : null,
                in.round3Enabled() ? (r3 && old != null ? old.round3End() : in.round3End()) : null);
        validateSchedule(period, s, now, r1, r2, r3);
        writeSchedule(d, s);
        d.setUpdatedBy(actorId);
        dossierRepository.save(d);
        advance(d);
        return view(period, d);
    }

    /** Mỗi vòng kết thúc sau khi bắt đầu (cùng ngày khác giờ được), nối tiếp nhau, từ khi chốt danh sách (hạn duyệt hồ sơ) tới hạn đơn vị. */
    static void validateSchedule(EvaluationPeriod period, UnitVoteSchedule s, Date now, boolean r1Open, boolean r2Open, boolean r3Open) {
        List<String> missing = new ArrayList<>();
        if (s.round1Start() == null || s.round1End() == null) missing.add("vòng 1");
        if (s.round2Start() == null || s.round2End() == null) missing.add("vòng 2");
        if (s.round3Enabled() && (s.round3Start() == null || s.round3End() == null)) missing.add("vòng 3");
        if (!missing.isEmpty()) throw new AppException(ErrorCode.INVALID_REQUEST, "Nhập giờ bắt đầu và kết thúc của " + String.join(", ", missing) + ".");
        Date windowStart = fit.iuh.evaluation.policy.DossierWindowPolicy.reviewDeadline(period);
        Date windowEnd = period.getUnitDeadline();
        String[] names = {"Vòng 1", "Vòng 2", "Vòng 3"};
        Date[][] rounds = {{s.round1Start(), s.round1End()}, {s.round2Start(), s.round2End()}, {s.round3Start(), s.round3End()}};
        boolean[] open = {r1Open, r2Open, r3Open};
        int count = s.round3Enabled() ? 3 : 2;
        for (int i = 0; i < count; i++) {
            Date a = rounds[i][0], b = rounds[i][1];
            if (!b.after(a)) throw new AppException(ErrorCode.INVALID_REQUEST, names[i] + ": giờ kết thúc phải sau giờ bắt đầu.");
            if (open[i]) continue;
            if (windowStart != null && a.before(windowStart))
                throw new AppException(ErrorCode.INVALID_REQUEST, names[i] + " chỉ bắt đầu từ khi chốt danh sách bình xét ("
                        + fit.iuh.evaluation.policy.DossierWindowPolicy.format(windowStart) + ").");
            if (i == 0 && a.getTime() < now.getTime() - START_SLACK_MS)
                throw new AppException(ErrorCode.INVALID_REQUEST, "Vòng 1 không được bắt đầu trước thời điểm hiện tại.");
            if (i > 0 && a.before(rounds[i - 1][1]))
                throw new AppException(ErrorCode.INVALID_REQUEST, names[i] + " phải bắt đầu sau khi " + names[i - 1].toLowerCase() + " kết thúc.");
        }
        Date last = rounds[count - 1][1];
        if (windowEnd != null && last.after(windowEnd))
            throw new AppException(ErrorCode.INVALID_REQUEST, "Các vòng phải kết thúc trước hạn nộp hồ sơ đơn vị ("
                    + fit.iuh.evaluation.policy.DossierWindowPolicy.format(windowEnd) + ").");
    }

    @Override
    @Transactional
    public void advanceUnitSchedules() {
        long now = System.currentTimeMillis();
        for (Object[] row : dossierRepository.findVoteSchedules(fit.iuh.evaluation.entity.enums.PeriodStatus.OPEN)) {
            String periodId = (String) row[0], departmentId = (String) row[1];
            UnitVoteSchedule s;
            try {
                s = SCHEDULE_JSON.readValue((String) row[2], UnitVoteSchedule.class);
            } catch (Exception e) {
                continue;
            }
            if (!inVotingWindow(s, now)) continue; // ngoài khung bỏ phiếu: không có vòng nào cần mở / đóng
            try {
                dossierRepository.findByPeriodIdAndDepartmentIdWithLock(periodId, departmentId).ifPresent(this::advance);
            } catch (Exception e) {
                log.warn("Không chạy được lịch bỏ phiếu của đơn vị {} (đợt {}): {}", departmentId, periodId, e.getMessage());
            }
        }
    }

    /** Chạy lịch của một khoa nếu đang trong khung bỏ phiếu (đọc lịch bằng truy vấn nhẹ; ngoài khung không làm gì). */
    private void advanceDepartment(String departmentId) {
        long now = System.currentTimeMillis();
        for (Object[] row : dossierRepository.findVoteSchedulesOfDepartment(departmentId, fit.iuh.evaluation.entity.enums.PeriodStatus.OPEN)) {
            try {
                if (!inVotingWindow(SCHEDULE_JSON.readValue((String) row[1], UnitVoteSchedule.class), now)) continue;
                dossierRepository.findByPeriodIdAndDepartmentIdWithLock((String) row[0], departmentId).ifPresent(this::advance);
            } catch (Exception e) {
                log.warn("Không chạy được lịch bỏ phiếu của đơn vị {}: {}", departmentId, e.getMessage());
            }
        }
    }

    /** Từ giờ bắt đầu vòng 1 tới 5 phút sau giờ kết thúc muộn nhất (đủ để đóng vòng cuối, kể cả khi vòng 2 / 3 bị lùi giờ). */
    static boolean inVotingWindow(UnitVoteSchedule s, long now) {
        if (s == null || s.round1Start() == null || now < s.round1Start().getTime()) return false;
        long end = 0;
        for (Date d : new Date[]{s.round1End(), s.round2End(), s.round3Enabled() ? s.round3End() : null}) if (d != null) end = Math.max(end, d.getTime());
        return now <= end + 5 * 60_000L;
    }

    /**
     * Chạy lịch của một đơn vị: đóng vòng hết giờ (latest tự đóng), mở vòng tới giờ.
     * Vòng 2: chờ Trưởng khoa xếp loại lại hết người không đạt vòng 1; có người phải xếp loại lại thì xếp xong là mở ngay;
     * mở trễ so với lịch thì lùi giờ kết thúc vòng 2 (và cả vòng 3) đúng bằng thời gian trễ, không quá hạn đơn vị.
     * Không còn ứng viên CSTĐCS → không mở vòng 2 (meetingFinished = xong). Vòng 3 chỉ mở khi bật và vòng 2 bằng tỷ lệ ở suất cuối.
     */
    void advance(fit.iuh.evaluation.entity.EmulationDossier d) {
        UnitVoteSchedule s = scheduleOf(d);
        EvaluationPeriod p = d.getPeriod();
        if (s == null || p == null || p.getStatus() != fit.iuh.evaluation.entity.enums.PeriodStatus.OPEN || !editableDossier(d)) return;
        String pid = p.getId(), dep = d.getDepartmentId();
        Date now = new Date();
        var r1 = live(pid, dep, VoteSessionKind.UNIT_RATING); // latest() đóng luôn vòng hết giờ
        var r2 = live(pid, dep, VoteSessionKind.UNIT_CSTDCS);
        var r3 = live(pid, dep, VoteSessionKind.UNIT_CSTDCS_TIE);
        if (!fit.iuh.evaluation.policy.DossierWindowPolicy.isListFrozen(p, now)
                || (p.getUnitDeadline() != null && now.after(p.getUnitDeadline())) || meetingFinished(pid, dep)) return;

        if (r1.isEmpty()) {
            if (!now.before(s.round1Start()) && now.before(s.round1End())) openScheduled(pid, dep, VoteSessionKind.UNIT_RATING, s.round1End());
            return;
        }
        if (!closed(r1.get())) return;

        if (r2.isEmpty()) {
            List<String> failed = candidateRepository.findBySessionIdOrderByOrderIndexAsc(r1.get().getId()).stream()
                    .filter(c -> !Boolean.TRUE.equals(c.getIsPassed()) && c.getEvaluationId() != null).map(VoteCandidate::getEvaluationId).toList();
            int pending = pendingRerates(pid, dep);
            if (pending > 0) {
                notifyHeads(dep, "RERATE_NEEDED", "Cần xếp loại lại trước vòng 2",
                        pending + " người không được quá 50% đồng ý ở vòng 1. Xếp loại lại (ghi lý do) để mở vòng 2 bầu CSTĐCS.",
                        "RERATE_NEEDED:" + r1.get().getId());
                return;
            }
            if (now.before(s.round2Start()) && failed.isEmpty()) return; // không ai phải xếp loại lại: mở đúng lịch
            Date end = s.round2End();
            if (now.after(s.round2Start())) {
                long delay = now.getTime() - s.round2Start().getTime();
                Date cap = p.getUnitDeadline();
                java.util.function.Function<Date, Date> shift = x -> {
                    if (x == null) return null;
                    Date y = new Date(x.getTime() + delay);
                    return cap != null && y.after(cap) ? cap : y;
                };
                UnitVoteSchedule moved = new UnitVoteSchedule(s.round1Start(), s.round1End(), now, shift.apply(s.round2End()),
                        s.round3Enabled(), shift.apply(s.round3Start()), shift.apply(s.round3End()));
                writeSchedule(d, moved);
                dossierRepository.save(d);
                end = moved.round2End();
            }
            if (end.after(now)) openScheduled(pid, dep, VoteSessionKind.UNIT_CSTDCS, end);
            return;
        }
        if (!closed(r2.get()) || r3.isPresent() || !s.round3Enabled()) return;
        boolean tied = candidateRepository.findBySessionIdOrderByOrderIndexAsc(r2.get().getId()).stream().anyMatch(c -> c.getIsPassed() == null);
        if (tied && !now.before(s.round3Start()) && now.before(s.round3End()))
            openScheduled(pid, dep, VoteSessionKind.UNIT_CSTDCS_TIE, s.round3End());
    }

    /** Mở vòng theo lịch và báo cả đơn vị vào bỏ phiếu online; không mở được (không có ứng viên…) thì bỏ qua. */
    private void openScheduled(String periodId, String departmentId, VoteSessionKind kind, Date end) {
        try {
            VoteSession s = openUnitRound(periodId, departmentId, kind, end, "SYSTEM");
            if (eventPublisher == null) return;
            String label = kind == VoteSessionKind.UNIT_RATING ? "Vòng 1 — biểu quyết xếp loại"
                    : kind == VoteSessionKind.UNIT_CSTDCS ? "Vòng 2 — bầu Chiến sĩ thi đua cơ sở" : "Vòng 3 — bầu lại CSTĐCS (bằng phiếu)";
            // ứng viên CSTĐCS không bỏ phiếu ở vòng 2 / 3 → không mời
            Set<String> nominees = nomineesOf(s);
            eventPublisher.publishEvent(fit.iuh.evaluation.event.NotifyEvent.toUsers(members(departmentId).stream()
                    .filter(u -> kind == VoteSessionKind.UNIT_RATING || !isNominee(u, nominees)).map(User::getId).toList(),
                    "VOTE_OPENED", "Mời bỏ phiếu: " + label,
                    "Bình xét thi đua của đơn vị đang mở " + label.toLowerCase() + ". Bỏ phiếu trước "
                            + fit.iuh.evaluation.policy.DossierWindowPolicy.format(end) + ".",
                    "/evaluation/unit-voting", "VOTE_OPEN:" + s.getId()));
        } catch (AppException e) {
            log.info("Không mở {} của đơn vị {}: {}", kind, departmentId, e.getMessage());
        }
    }

    private void notifyHeads(String departmentId, String type, String title, String text, String dedupKey) {
        if (eventPublisher == null) return;
        List<String> heads = userRepository.findAllByDepartment_IdAndRoles_Name(departmentId, "QUAN_TRI_VIEN_KHOA").stream()
                .filter(u -> !u.isDisabled()).map(User::getId).toList();
        if (!heads.isEmpty()) eventPublisher.publishEvent(fit.iuh.evaluation.event.NotifyEvent.toUsers(heads, type, title, text,
                "/unit/quality-evaluation?tab=meeting_individual", dedupKey));
    }

    /** Báo người được xếp loại lại: mức mới và lý do. */
    private void eventPublisherNotifyRerated(PersonalEvaluation e, AnnualEvaluationRating rating, String reason) {
        if (eventPublisher == null) return;
        eventPublisher.publishEvent(fit.iuh.evaluation.event.NotifyEvent.toUsers(List.of(e.getUserId()), "UNIT_RERATED",
                "Đơn vị xếp loại lại hồ sơ của bạn",
                "Đơn vị không đồng ý mức tự xếp loại; Trưởng khoa xếp loại: " + ratingLabel(rating) + ". Lý do: " + reason,
                "/evaluation/dashboard", "UNIT_RERATED:" + e.getId() + ":" + rating));
    }

    // ── PHASE-15 ②: Hội đồng TĐKT trường bầu nhóm B ──────────────────────────────────────────

    @org.springframework.beans.factory.annotation.Autowired
    @org.springframework.context.annotation.Lazy
    private fit.iuh.evaluation.service.SchoolReviewService schoolReviewService;

    private fit.iuh.evaluation.service.SchoolReviewService schoolReview() {
        return schoolReviewService;
    }

    private static final Set<String> COUNCIL_ROLES = Set.of("TV_HOI_DONG_TRUONG", "CHU_TICH_HD_TRUONG", "HOI_DONG_THI_DUA_TRUONG");

    private static boolean councilMember(User u) {
        return u != null && !u.isDisabled() && u.getRoles() != null && u.getRoles().stream().anyMatch(r -> COUNCIL_ROLES.contains(r.getName()));
    }

    private List<User> councilMembers() {
        Map<String, User> out = new LinkedHashMap<>();
        COUNCIL_ROLES.forEach(r -> userRepository.findByRoles_Name(r).stream().filter(u -> !u.isDisabled()).forEach(u -> out.put(u.getId(), u)));
        return new ArrayList<>(out.values());
    }

    private void requireSchoolAccess() {
        if (!access.isSchool() && !access.isCouncilMember())
            throw new AppException(ErrorCode.UNAUTHORIZED, "Chỉ Nhà trường (TC-HC, Hội đồng) điều hành họp Hội đồng trường.");
    }

    /** Họp Hội đồng trường chỉ khi mọi hồ sơ đã thẩm định xong và chưa ban hành quyết định; đã xong thì khoá. */
    private void requireSchoolVoteOpen(String periodId) {
        var period = periodRepository.findById(periodId).orElseThrow(() -> new AppException(ErrorCode.INVALID_REQUEST, "Không tìm thấy đợt đánh giá."));
        if (period.getStatus() == fit.iuh.evaluation.entity.enums.PeriodStatus.ARCHIVED)
            throw new AppException(ErrorCode.INVALID_REQUEST, "Đợt đã ban hành quyết định — không họp được.");
        var pool = schoolReview().pool(periodId);
        if (!pool.ready()) throw new AppException(ErrorCode.INVALID_REQUEST, "Còn hồ sơ chưa thẩm định: " + String.join(", ", pool.pending()) + ".");
    }

    @Override
    @Transactional
    public VoteSessionResponseDto startSchoolSession(String periodId, VoteSessionKind kind, int durationMinutes, int attendeeCount, String actorId) {
        return createSchoolSession(periodId, kind, durationMinutes, attendeeCount, "ELECTRONIC", actorId);
    }

    private VoteSessionResponseDto createSchoolSession(String periodId, VoteSessionKind kind, int durationMinutes, int attendeeCount, String mode, String actorId) {
        requireSchoolAccess();
        if (kind == null || !kind.school() || kind == VoteSessionKind.SCHOOL_UNIT) throw new AppException(ErrorCode.INVALID_REQUEST, "Vòng bỏ phiếu không hợp lệ.");
        requireSchoolVoteOpen(periodId);
        if (durationMinutes < 1 || durationMinutes > 240) throw new AppException(ErrorCode.INVALID_REQUEST, "Thời lượng bỏ phiếu từ 1 đến 240 phút.");
        int members = councilMembers().size();
        if (attendeeCount < 1 || attendeeCount > Math.max(1, members))
            throw new AppException(ErrorCode.INVALID_REQUEST, "Số thành viên Hội đồng dự họp phải từ 1 đến " + members + ".");
        EvaluationPeriod period = periodRepository.findById(periodId).orElseThrow();
        var running = latest(periodId, null, kind);
        if (running.isPresent()) {
            if (running.get().getStatus() == VoteSessionStatus.OPENED) return toResponseDto(running.get(), actorId);
            if (kind == VoteSessionKind.SCHOOL_CSTDCS) throw new AppException(ErrorCode.INVALID_REQUEST, "Vòng bỏ phiếu Hội đồng trường đã kết thúc.");
        }
        var pool = schoolReview().pool(periodId);
        if (pool.slots() <= 0) throw new AppException(ErrorCode.INVALID_REQUEST, "Không còn suất CSTĐCS thêm (trần 20% đã đủ bởi các khoa).");
        List<fit.iuh.evaluation.service.SchoolReviewService.PoolCandidate> list = pool.candidates();
        if (kind == VoteSessionKind.SCHOOL_CSTDCS_TIE) {
            VoteSession main = latest(periodId, null, VoteSessionKind.SCHOOL_CSTDCS)
                    .filter(x -> x.getStatus() == VoteSessionStatus.CLOSED || x.getStatus() == VoteSessionStatus.PUBLISHED)
                    .orElseThrow(() -> new AppException(ErrorCode.INVALID_REQUEST, "Chưa kết thúc vòng bỏ phiếu Hội đồng trường."));
            Set<String> tied = candidateRepository.findBySessionIdOrderByOrderIndexAsc(main.getId()).stream()
                    .filter(c -> c.getIsPassed() == null).map(VoteCandidate::getEvaluationId).collect(Collectors.toSet());
            if (tied.isEmpty()) throw new AppException(ErrorCode.INVALID_REQUEST, "Không có người bằng phiếu cần bầu lại.");
            list = list.stream().filter(c -> tied.contains(c.evaluationId())).toList();
        }
        if (list.isEmpty()) throw new AppException(ErrorCode.INVALID_REQUEST, "Không có ứng viên nhóm B (đạt > 50% ở khoa nhưng trượt suất).");

        Date now = new Date();
        VoteSession session = sessionRepository.save(VoteSession.builder()
                .periodId(periodId).departmentId(null).kind(kind).academicYear(period.getAcademicYear())
                .title(kind == VoteSessionKind.SCHOOL_CSTDCS_TIE ? "Hội đồng trường — bầu lại CSTĐCS (bằng phiếu)" : "Hội đồng trường — bầu CSTĐCS suất thêm")
                .status(VoteSessionStatus.OPENED).openedAt(now)
                .expiresAt(new Date(now.getTime() + durationMinutes * 60_000L))
                .passingRatio(new BigDecimal("50.00"))
                .totalEligibleVoters(Math.max(1, members)).totalParticipatedVoters(0)
                .attendeeCount(attendeeCount).mode(mode)
                .createdBy(actorId).createdAt(now).build());
        List<VoteCandidate> candidates = new ArrayList<>();
        int order = 1;
        for (var c : list) {
            candidates.add(VoteCandidate.builder().session(session).evaluationId(c.evaluationId())
                    .nomineeId(c.personalId()).nomineeName(c.fullName())
                    .departmentId(c.departmentId()).departmentName(c.departmentName())
                    .awardTitle("CHIEN_SI_THI_DUA_CO_SO").orderIndex(order++).build());
        }
        candidateRepository.saveAll(candidates);
        session.setCandidates(candidates);
        if (eventPublisher != null && !PAPER_MODE.equals(mode)) {
            eventPublisher.publishEvent(fit.iuh.evaluation.event.NotifyEvent.toUsers(councilMembers().stream().map(User::getId).toList(),
                    "VOTE_OPENED", "Mở bỏ phiếu: " + session.getTitle(),
                    "Vòng bỏ phiếu đang mở đến " + new java.text.SimpleDateFormat("HH:mm dd/MM").format(session.getExpiresAt()) + ". Vào phòng bỏ phiếu để biểu quyết.",
                    "/evaluation/unit-voting", "VOTE_OPENED:" + session.getId()));
        }
        return toResponseDto(session, actorId);
    }

    @Override
    @Transactional
    public VoteSessionResponseDto recordPaperSchoolResult(String periodId, VoteSessionKind kind, int attendeeCount,
                                                         Map<String, Integer> agreeByEvaluationId, String actorId) {
        VoteSessionResponseDto created = createSchoolSession(periodId, kind, 1, attendeeCount, PAPER_MODE, actorId);
        VoteSession session = lock(sessionRepository.findById(created.getId()).orElseThrow());
        if (!PAPER_MODE.equals(session.getMode()) || participationRepository.countBySessionId(session.getId()) > 0)
            throw new AppException(ErrorCode.INVALID_REQUEST, "Vòng này đang bỏ phiếu điện tử — không nhập kết quả phiếu giấy được.");
        List<VoteCandidate> candidates = candidateRepository.findBySessionIdOrderByOrderIndexAsc(session.getId());
        Map<String, Integer> agree = agreeByEvaluationId == null ? Map.of() : agreeByEvaluationId;
        for (VoteCandidate c : candidates) {
            Integer n = agree.get(c.getEvaluationId());
            if (n == null || n < 0 || n > attendeeCount)
                throw new AppException(ErrorCode.INVALID_REQUEST, "Nhập số phiếu đồng ý (0 đến " + attendeeCount + ") cho " + c.getNomineeName() + ".");
            c.setAgreeVotes(n);
            c.setDisagreeVotes(attendeeCount - n);
            c.setAbstainVotes(0);
        }
        Date now = new Date();
        session.setStatus(VoteSessionStatus.CLOSED);
        session.setClosedAt(now);
        session.setExpiresAt(now);
        session.setTotalParticipatedVoters(attendeeCount);
        scoreCandidates(session, candidates, c -> false);
        session.setNote((session.getNote() == null ? "" : session.getNote() + " — ") + "Kết quả nhập từ phiếu giấy bởi " + actorId);
        return toResponseDto(sessionRepository.save(session), actorId);
    }

    @Override
    @Transactional
    public VoteSessionResponseDto currentSchoolSession(String periodId, VoteSessionKind kind, String actorId) {
        requireSchoolAccess();
        if (kind == null || !kind.school()) throw new AppException(ErrorCode.INVALID_REQUEST, "Vòng bỏ phiếu không hợp lệ.");
        return latest(periodId, null, kind).map(x -> toResponseDto(x, actorId)).orElse(null);
    }

    @Override
    @Transactional
    public boolean schoolVoteFinished(String periodId) {
        var pool = schoolReview().pool(periodId);
        if (!pool.ready()) return false;
        if (pool.slots() <= 0 || pool.candidates().isEmpty()) return true;
        if (latest(periodId, null, VoteSessionKind.SCHOOL_CSTDCS_TIE).filter(x -> x.getStatus() == VoteSessionStatus.OPENED).isPresent()) return false;
        var main = latest(periodId, null, VoteSessionKind.SCHOOL_CSTDCS)
                .filter(x -> x.getStatus() == VoteSessionStatus.CLOSED || x.getStatus() == VoteSessionStatus.PUBLISHED);
        return main.isPresent() && candidateRepository.findBySessionIdOrderByOrderIndexAsc(main.get().getId()).stream().noneMatch(c -> c.getIsPassed() == null);
    }
}
