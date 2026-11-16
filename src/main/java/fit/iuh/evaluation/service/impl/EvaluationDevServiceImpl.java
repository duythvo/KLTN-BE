package fit.iuh.evaluation.service.impl;

import fit.iuh.evaluation.engine.enums.AnnualEvaluationRating;
import fit.iuh.evaluation.entity.*;
import fit.iuh.evaluation.entity.enums.EvaluationFormType;
import fit.iuh.evaluation.entity.enums.NominationType;
import fit.iuh.evaluation.entity.enums.PeriodStatus;
import fit.iuh.evaluation.entity.enums.PersonalEvaluationStatus;
import fit.iuh.evaluation.entity.enums.UnitEvaluationStatus;
import fit.iuh.evaluation.repository.*;
import fit.iuh.evaluation.service.EvaluationDevService;
import fit.iuh.shared.entity.Department;
import fit.iuh.shared.entity.Role;
import fit.iuh.shared.entity.User;
import fit.iuh.shared.exception.AppException;
import fit.iuh.shared.exception.ErrorCode;
import fit.iuh.shared.repository.department.DepartmentRepository;
import fit.iuh.shared.repository.user.RoleRepository;
import fit.iuh.shared.repository.user.UserRepository;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.*;

@Service
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
@Slf4j
public class EvaluationDevServiceImpl implements EvaluationDevService {

    EvaluationPeriodRepository periodRepository;
    DepartmentRepository departmentRepository;
    UserRepository userRepository;
    RoleRepository roleRepository;
    PartyCellRepository partyCellRepository;
    PersonalEvaluationRepository personalEvaluationRepository;
    PartyCellReviewRepository partyCellReviewRepository;
    UnitEvaluationRepository unitEvaluationRepository;
    EmulationDossierRepository emulationDossierRepository;
    EmulationNominationRepository emulationNominationRepository;
    PasswordEncoder passwordEncoder;

    private static final String DEFAULT_SVG_SIGNATURE =
            "data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mNkYAAAAAYAAjCB0C8AAAAASUVORK5CYII=";

    private static final String DEFAULT_CRITERIA_SCORES =
            "{\"politicalIdeology\":\"Chấp hành nghiêm đường lối của Đảng, chính sách pháp luật của Nhà nước và quy chế của Nhà trường.\"," +
            "\"ethicsLifestyle\":\"Giữ gìn phẩm chất đạo đức nhà giáo, lối sống giản dị, gương mẫu trước sinh viên và đồng nghiệp.\"," +
            "\"workStyle\":\"Tác phong làm việc khoa học, đúng giờ, tôn trọng sinh viên và đồng nghiệp.\"," +
            "\"disciplineSense\":\"Chấp hành tốt kỷ luật lao động và nội quy của Trường ĐH Công nghiệp TP.HCM.\"," +
            "\"taskPerformance\":\"Hoàn thành tốt định mức giờ chuẩn giảng dạy và nhiệm vụ NCKH được giao.\"," +
            "\"serviceAttitude\":\"Tận tâm, chu đáo, đúng chuẩn mực văn hóa ứng xử sư phạm IUH.\"}";

    private static final String CSTDCS_REPORT_SAMPLE =
            "{\"birthDate\":\"15/05/1985\",\"gender\":\"Nữ\",\"ethnicity\":\"Kinh\",\"homeTown\":\"Hà Nội\",\"residence\":\"Gò Vấp, TP.HCM\",\"educationLevel\":\"Đại học\",\"degree\":\"Tiến sĩ\",\"position\":\"Giảng viên\"," +
            "\"duties\":\"Thực hiện giảng dạy các học phần chuyên ngành CNTT, hướng dẫn khóa luận tốt nghiệp và nghiên cứu khoa học theo phân công của Bộ môn và Khoa.\"," +
            "\"results\":\"Hoàn thành 130% định mức giờ chuẩn giảng dạy; chủ trì nghiệm thu 01 đề tài NCKH cấp Trường đạt loại Xuất sắc; công bố 02 bài báo khoa học trên tạp chí quốc tế (Scopus/WoS); hướng dẫn sinh viên đạt giải thưởng NCKH cấp Trường.\"," +
            "\"initiativeName\":\"Giải pháp ứng dụng trí tuệ nhân tạo (AI) trong tự động hóa đánh giá và phân loại bài tập thực hành lập trình sinh viên\"," +
            "\"decisionNumber\":\"128/QĐ-ĐHCN ngày 15/03/2025 của Hiệu trưởng Trường Đại học Công nghiệp TP.HCM\"," +
            "\"initiativeSummary\":\"Sáng kiến kết hợp mô hình AI và kiểm thử tự động (Unit Test), giúp giảm 85% thời gian chấm bài thực hành, chấm chính xác, khách quan và đưa ra phản hồi học tập tức thì cho hơn 1.200 sinh viên Khoa CNTT.\"," +
            "\"ratingsHistory\":[{\"year\":\"2024 - 2025\",\"content\":\"Hoàn thành xuất sắc nhiệm vụ\",\"decision\":\"QĐ số 1045/QĐ-ĐHCN ngày 18/07/2025\"},{\"year\":\"2023 - 2024\",\"content\":\"Hoàn thành tốt nhiệm vụ\",\"decision\":\"QĐ số 892/QĐ-ĐHCN ngày 15/07/2024\"},{\"year\":\"2022 - 2023\",\"content\":\"Hoàn thành tốt nhiệm vụ\",\"decision\":\"QĐ số 768/QĐ-ĐHCN ngày 20/07/2023\"}]," +
            "\"titlesHistory\":[{\"year\":\"2024 - 2025\",\"content\":\"Chiến sĩ thi đua cơ sở\",\"decision\":\"QĐ số 1045/QĐ-ĐHCN ngày 18/07/2025\"},{\"year\":\"2023 - 2024\",\"content\":\"Lao động tiên tiến\",\"decision\":\"QĐ số 892/QĐ-ĐHCN ngày 15/07/2024\"},{\"year\":\"2022 - 2023\",\"content\":\"Lao động tiên tiến\",\"decision\":\"QĐ số 768/QĐ-ĐHCN ngày 20/07/2023\"}]," +
            "\"awardsHistory\":[{\"year\":\"2024 - 2025\",\"content\":\"Giấy khen của Hiệu trưởng\",\"decision\":\"QĐ số 1050/QĐ-ĐHCN ngày 30/08/2025\"},{\"year\":\"2023 - 2024\",\"content\":\"Giấy khen của Hiệu trưởng\",\"decision\":\"QĐ số 899/QĐ-ĐHCN ngày 28/08/2024\"}]}";

    @Override
    @Transactional
    public String seedDepartmentEvaluations(String departmentCode, String periodId) {
        EvaluationPeriod period = resolvePeriod(periodId);
        Department dept = resolveDepartment(departmentCode);

        PartyCell partyCell = partyCellRepository.findByCode("CB_CNTT").orElseGet(() ->
                partyCellRepository.save(PartyCell.builder()
                        .code("CB_CNTT")
                        .name("Chi bộ Khoa Công nghệ Thông tin")
                        .description("Chi bộ Đảng bộ Khoa CNTT - Trường ĐH Công nghiệp TP.HCM")
                        .build())
        );

        // 10 Viên chức trong Khoa với phân bổ thi đua thực tế:
        // - 3 Ứng viên Xuất sắc + CSTĐCS (có Mẫu 06 sáng kiến)
        // - 6 Viên chức Hoàn thành Tốt + LĐTT
        // - 1 Viên chức Hoàn thành Nhiệm vụ (không danh hiệu)
        List<StaffSeedConfig> configs = List.of(
                new StaffSeedConfig("gv_normal", "ThS. Nguyễn Văn Thường (GV)", "gv_normal@iuh.edu.vn",
                        false, false, null, AnnualEvaluationRating.HOAN_THANH_TOT_NHIEM_VU, "[\"TITLE_LDTT_CN\"]", false),
                new StaffSeedConfig("gv_dangvien", "TS. Trần Thị Đảng Viên (ĐV)", "gv_dangvien@iuh.edu.vn",
                        false, true, partyCell.getId(), AnnualEvaluationRating.HOAN_THANH_XUAT_SAC_NHIEM_VU, "[\"TITLE_LDTT_CN\",\"TITLE_CSTDCS\"]", true),
                new StaffSeedConfig("truongkhoa_cntt", "PGS.TS. Phạm Văn Trưởng Khoa", "truongkhoa_cntt@iuh.edu.vn",
                        true, true, partyCell.getId(), AnnualEvaluationRating.HOAN_THANH_XUAT_SAC_NHIEM_VU, "[\"TITLE_LDTT_CN\",\"TITLE_CSTDCS\"]", true),
                new StaffSeedConfig("bithu_chibo", "Đ/c Lê Văn Bí Thư (Chi bộ)", "bithu_chibo@iuh.edu.vn",
                        false, true, partyCell.getId(), AnnualEvaluationRating.HOAN_THANH_TOT_NHIEM_VU, "[\"TITLE_LDTT_CN\"]", false),
                new StaffSeedConfig("thuky_cntt", "ThS. Hoàng Thị Thư Ký", "thuky_cntt@iuh.edu.vn",
                        false, false, null, AnnualEvaluationRating.HOAN_THANH_TOT_NHIEM_VU, "[\"TITLE_LDTT_CN\"]", false),
                new StaffSeedConfig("gv_cntt_01", "ThS. Đỗ Tuấn Anh (GV)", "gv_tuananh@iuh.edu.vn",
                        false, false, null, AnnualEvaluationRating.HOAN_THANH_TOT_NHIEM_VU, "[\"TITLE_LDTT_CN\"]", false),
                new StaffSeedConfig("gv_cntt_02", "TS. Vũ Thị Mỹ Hoa (ĐV)", "gv_myhoa@iuh.edu.vn",
                        false, true, partyCell.getId(), AnnualEvaluationRating.HOAN_THANH_TOT_NHIEM_VU, "[\"TITLE_LDTT_CN\"]", false),
                new StaffSeedConfig("gv_cntt_03", "ThS. Lê Hoàng Long (GV)", "gv_hoanglong@iuh.edu.vn",
                        false, false, null, AnnualEvaluationRating.HOAN_THANH_TOT_NHIEM_VU, "[\"TITLE_LDTT_CN\"]", false),
                new StaffSeedConfig("gv_cntt_04", "TS. Phạm Đức Trọng (ĐV)", "gv_ductrong@iuh.edu.vn",
                        false, true, partyCell.getId(), AnnualEvaluationRating.HOAN_THANH_XUAT_SAC_NHIEM_VU, "[\"TITLE_LDTT_CN\",\"TITLE_CSTDCS\"]", true),
                new StaffSeedConfig("gv_cntt_05", "ThS. Đặng Thị Kim Ngân (GV)", "gv_kimngan@iuh.edu.vn",
                        false, false, null, AnnualEvaluationRating.HOAN_THANH_NHIEM_VU, "[]", false)
        );

        int count = 0;
        for (StaffSeedConfig c : configs) {
            User user = ensureUser(c, dept);
            createOrUpdateEvaluation(user, period, c);
            count++;
        }

        return "Đã khởi tạo và nộp hồ sơ kê khai thành công cho toàn bộ " + count + " viên chức thuộc Khoa " +
                dept.getDepartmentName() + " (gồm 9 LĐTT, 3 ứng viên CSTĐCS có Mẫu 06, 1 Hoàn thành nhiệm vụ) vào đợt " +
                period.getAcademicYear() + "!";
    }

    @Override
    @Transactional
    public String seedPartyReviews(String partyCellCode, String periodId) {
        EvaluationPeriod period = resolvePeriod(periodId);
        PartyCell partyCell = partyCellRepository.findByCode(partyCellCode != null ? partyCellCode : "CB_CNTT")
                .orElseThrow(() -> new AppException(ErrorCode.INVALID_REQUEST, "Không tìm thấy Chi bộ: " + partyCellCode));

        User reviewer = userRepository.findByPersonalId("bithu_chibo")
                .orElseGet(() -> userRepository.findAll().stream().findFirst().orElseThrow());

        List<PersonalEvaluation> evals = personalEvaluationRepository.findByPeriodId(period.getId());
        int reviewedCount = 0;

        for (PersonalEvaluation eval : evals) {
            if (Boolean.TRUE.equals(eval.getIsPartyMember())) {
                PartyCellReview review = partyCellReviewRepository.findByEvaluation_Id(eval.getId())
                        .orElseGet(() -> PartyCellReview.builder()
                                .evaluation(eval)
                                .partyCellId(partyCell.getId())
                                .reviewerId(reviewer.getId())
                                .build());

                review.setPartyCellId(partyCell.getId());
                review.setReviewerId(reviewer.getId());
                review.setPoliticalMoralAssessment("Tư tưởng chính trị vững vàng, kiên định chủ trương, đường lối đổi mới của Đảng; chấp hành nghiêm Điều lệ Đảng và quy định về những điều đảng viên không được làm; giữ gìn đạo đức trong sáng, lối sống giản dị, gương mẫu, giữ gìn đoàn kết nội bộ tốt.");
                review.setDutyAssessment("Thực hiện đầy đủ, nghiêm túc chức trách, nhiệm vụ chuyên môn và công tác được giao; hoàn thành vượt mức định mức giờ giảng và nhiệm vụ NCKH.");
                review.setLeadershipAssessment("Có năng lực tập hợp, đoàn kết nội bộ tốt, phát huy dân chủ cơ sở; tích cực đóng góp xây dựng Chi bộ và Khoa ngày càng vững mạnh.");
                review.setWeaknesses("Thời gian tham gia một số hoạt động phong trào ngoại khóa đôi khi chưa phân bố đều các tháng.");
                review.setSuggestedRating(eval.getSelfRating() != null ? eval.getSelfRating() : AnnualEvaluationRating.HOAN_THANH_TOT_NHIEM_VU);
                review.setSignatureUrl(DEFAULT_SVG_SIGNATURE);
                review.setReviewedAt(new Date());

                partyCellReviewRepository.save(review);
                reviewedCount++;
            }
        }

        return "Đã hoàn thành nhận xét Chi bộ Đảng (Mẫu 03) thành công cho " + reviewedCount + " đảng viên trong Chi bộ!";
    }

    @Override
    @Transactional
    public String seedUnitVotingAndMeeting(String departmentCode, String periodId) {
        EvaluationPeriod period = resolvePeriod(periodId);
        Department dept = resolveDepartment(departmentCode);

        // 1. Cập nhật hoặc tạo mới UnitEvaluation (Mẫu 06, 07, 08)
        UnitEvaluation unitEval = unitEvaluationRepository.findByPeriodIdAndDepartmentId(period.getId(), dept.getId())
                .orElseGet(() -> UnitEvaluation.builder()
                        .period(period)
                        .departmentId(dept.getId())
                        .build());

        unitEval.setStatus(UnitEvaluationStatus.DRAFT);
        unitEval.setTotalStaffCount(10);
        unitEval.setAttendeeCount(10);
        unitEval.setVoteRatio(100.0);
        unitEval.setMeetingDate(new Date());
        unitEval.setProposedRating(AnnualEvaluationRating.HOAN_THANH_XUAT_SAC_NHIEM_VU);
        unitEval.setWorkReportSummary("Khoa Công nghệ Thông tin hoàn thành 100% kế hoạch đào tạo, nghiên cứu khoa học và kiểm định chất lượng CTĐT theo chuẩn AUN-QA và ABET năm học " + period.getAcademicYear() + ".");
        unitEval.setCriteriaScoresJson("{\"t1\":20,\"t2\":30,\"t3\":20,\"t4\":15,\"t5\":15,\"t2VcScore\":25,\"t2NvScore\":5,\"t2OtherTaskCount\":2}");
        unitEval.setTotalSelfScore(100.0);
        unitEvaluationRepository.save(unitEval);

        // 2. Cập nhật hoặc tạo mới EmulationDossier (Tờ trình, Biên bản, Bỏ phiếu kín)
        EmulationDossier dossier = emulationDossierRepository.findByPeriodIdAndDepartmentId(period.getId(), dept.getId())
                .orElseGet(() -> EmulationDossier.builder()
                        .period(period)
                        .departmentId(dept.getId())
                        .build());

        dossier.setAttendeeCount(10);
        dossier.setAbsentCount(0);
        dossier.setTotalEligibleLdtt(9);
        dossier.setCstdcsQuota(2); // 15% trần
        dossier.setCstdcsNominatedCount(2);
        dossier.setIsCeilingExceeded(false);
        dossier.setUnitTitleProposed("TITLE_LDXS_TT");
        dossier.setProposalNumber("28/TTr-CNTT");
        dossier.setProposalDate(new Date());
        dossier.setMeetingMinutesNumber("15/BB-CNTT");
        dossier.setMeetingDate(new Date());

        // File scan mô phỏng
        dossier.setScannedCollectiveReportUrl("https://storage.iuh.edu.vn/dossiers/2026-2027/Bao_cao_thanh_tich_tap_the_CNTT_signed.pdf");
        dossier.setScannedProposalUrl("https://storage.iuh.edu.vn/dossiers/2026-2027/To_trinh_thi_dua_CNTT_signed.pdf");
        dossier.setScannedMinutesUrl("https://storage.iuh.edu.vn/dossiers/2026-2027/Bien_ban_hop_khoa_CNTT_signed.pdf");
        dossier.setScannedQualityMinutesUrl("https://storage.iuh.edu.vn/dossiers/2026-2027/Bien_ban_bo_phieu_xep_loai_signed.pdf");
        dossier.setScannedSummaryListUrl("https://storage.iuh.edu.vn/dossiers/2026-2027/Danh_sach_trich_ngang_khen_thuong_CNTT.xlsx");

        EmulationDossier savedDossier = emulationDossierRepository.save(dossier);

        // 3. Xóa nominations cũ và điền kết quả bỏ phiếu kín
        emulationNominationRepository.deleteByDossierId(savedDossier.getId());

        List<User> staff = userRepository.findByDepartment_Id(dept.getId());
        List<EmulationNomination> newNominations = new ArrayList<>();

        for (User u : staff) {
            String pid = u.getPersonalId();
            if ("gv_dangvien".equals(pid)) {
                // Ứng viên 1 CSTĐCS: Đạt 9/10 phiếu (90%)
                newNominations.add(EmulationNomination.builder()
                        .dossier(savedDossier)
                        .userId(u.getId())
                        .nominationType(NominationType.INDIVIDUAL)
                        .awardTitle("TITLE_CSTDCS")
                        .voteCount(9)
                        .voteTotal(10)
                        .votePercentage(90.0)
                        .isRecommended(true)
                        .note("Đạt 90% phiếu bầu tín nhiệm CSTĐCS trong cuộc họp đơn vị (Trong trần 15%)")
                        .build());
            } else if ("truongkhoa_cntt".equals(pid)) {
                // Ứng viên 2 CSTĐCS: Đạt 10/10 phiếu (100%)
                newNominations.add(EmulationNomination.builder()
                        .dossier(savedDossier)
                        .userId(u.getId())
                        .nominationType(NominationType.INDIVIDUAL)
                        .awardTitle("TITLE_CSTDCS")
                        .voteCount(10)
                        .voteTotal(10)
                        .votePercentage(100.0)
                        .isRecommended(true)
                        .note("Đạt 100% phiếu bầu tín nhiệm CSTĐCS trong cuộc họp đơn vị (Trong trần 15%)")
                        .build());
            } else if ("gv_cntt_04".equals(pid)) {
                // Ứng viên 3 CSTĐCS: 5/10 phiếu (50% - không đạt tỷ lệ hoặc quá chỉ tiêu)
                newNominations.add(EmulationNomination.builder()
                        .dossier(savedDossier)
                        .userId(u.getId())
                        .nominationType(NominationType.INDIVIDUAL)
                        .awardTitle("TITLE_CSTDCS")
                        .voteCount(5)
                        .voteTotal(10)
                        .votePercentage(50.0)
                        .isRecommended(false)
                        .note("Đạt 50% số phiếu bầu (chưa vượt quá tỷ lệ quy định và giới hạn trần 15%)")
                        .build());
            } else if (!"gv_cntt_05".equals(pid)) {
                // 6 Viên chức LĐTT: Đạt 10/10 phiếu (100%)
                newNominations.add(EmulationNomination.builder()
                        .dossier(savedDossier)
                        .userId(u.getId())
                        .nominationType(NominationType.INDIVIDUAL)
                        .awardTitle("TITLE_LDTT_CN")
                        .voteCount(10)
                        .voteTotal(10)
                        .votePercentage(100.0)
                        .isRecommended(true)
                        .note("Đạt 100% phiếu biểu quyết danh hiệu Lao động tiên tiến")
                        .build());
            }
        }

        emulationNominationRepository.saveAll(newNominations);

        return "Đã tự động điền dữ liệu cuộc họp đơn vị & kết quả bỏ phiếu kín CSTĐCS thành công! (2 ứng viên CSTĐCS đạt chuẩn trong trần 15%: gv_dangvien 90%, truongkhoa_cntt 100%; 1 ứng viên không đạt; 6 LĐTT). Sẵn sàng cho Bước 3 & Giai đoạn Hội đồng Trường!";
    }

    @Override
    @Transactional
    public String resetMyEvaluationDraft(String personalId, String periodId) {
        EvaluationPeriod period = resolvePeriod(periodId);
        User user = userRepository.findByPersonalId(personalId)
                .orElseThrow(() -> new AppException(ErrorCode.USER_NOT_FOUND, "Không tìm thấy cán bộ: " + personalId));

        PersonalEvaluation eval = personalEvaluationRepository.findByPeriodIdAndUserId(period.getId(), user.getId())
                .orElseThrow(() -> new AppException(ErrorCode.INVALID_REQUEST, "Cán bộ chưa có hồ sơ trong đợt này."));

        eval.setStatus(PersonalEvaluationStatus.DRAFT);
        eval.setReturnReason(null);
        eval.setSubmittedAt(null);
        personalEvaluationRepository.save(eval);

        return "Đã mở khóa hồ sơ của " + user.getFullName() + " (" + personalId + ") về trạng thái Bản nháp (DRAFT) để bạn có thể chỉnh sửa và nộp lại!";
    }

    @Override
    @Transactional(readOnly = true)
    public Map<String, Object> getDepartmentSeedSummary(String departmentCode, String periodId) {
        EvaluationPeriod period = resolvePeriod(periodId);
        Department dept = resolveDepartment(departmentCode);

        List<User> staff = userRepository.findByDepartment_Id(dept.getId());
        List<String> staffIds = staff.stream().map(User::getId).toList();
        List<PersonalEvaluation> evals = staffIds.isEmpty() ? List.of() :
                personalEvaluationRepository.findByPeriodIdAndUserIdIn(period.getId(), staffIds);

        Map<String, Object> map = new LinkedHashMap<>();
        map.put("periodAcademicYear", period.getAcademicYear());
        map.put("departmentName", dept.getDepartmentName());
        map.put("totalStaff", staff.size());
        map.put("submittedEvaluations", evals.stream().filter(e -> e.getStatus() == PersonalEvaluationStatus.SUBMITTED).count());
        map.put("cstdcsCandidates", evals.stream().filter(e -> e.getRegisteredTitlesJson() != null && e.getRegisteredTitlesJson().contains("TITLE_CSTDCS")).count());
        map.put("ldttCandidates", evals.stream().filter(e -> e.getRegisteredTitlesJson() != null && e.getRegisteredTitlesJson().contains("TITLE_LDTT_CN")).count());
        return map;
    }

    // Helper methods
    private EvaluationPeriod resolvePeriod(String periodId) {
        if (periodId != null && !periodId.isBlank()) {
            return periodRepository.findById(periodId).orElseThrow(() ->
                    new AppException(ErrorCode.PERIOD_NOT_FOUND, "Không tìm thấy đợt đánh giá: " + periodId));
        }
        return periodRepository.findFirstByStatusOrderByStartDateDesc(PeriodStatus.OPEN)
                .orElseGet(() -> periodRepository.findAll().stream().findFirst().orElseThrow(() ->
                        new AppException(ErrorCode.PERIOD_NOT_FOUND, "Chưa có đợt đánh giá nào")));
    }

    private Department resolveDepartment(String departmentCode) {
        if (departmentCode != null && !departmentCode.isBlank()) {
            Optional<Department> opt = departmentRepository.findByDepartmentCode(departmentCode);
            if (opt.isPresent()) return opt.get();
        }
        return departmentRepository.findAll().stream()
                .filter(d -> d.getDepartmentName() != null &&
                        (d.getDepartmentName().contains("Công nghệ Thông tin") || d.getDepartmentName().contains("CNTT")))
                .findFirst()
                .orElseGet(() -> departmentRepository.findAll().stream().findFirst().orElseThrow(() ->
                        new AppException(ErrorCode.INVALID_REQUEST, "Chưa có dữ liệu phòng khoa")));
    }

    private User ensureUser(StaffSeedConfig c, Department dept) {
        User user = userRepository.findByPersonalId(c.personalId).orElseGet(() -> User.builder()
                .personalId(c.personalId)
                .build());

        user.setFullName(c.fullName);
        user.setEmail(c.email);
        user.setPassword(passwordEncoder.encode("Password123!"));
        user.setDepartment(dept);
        user.setIsManager(c.isManager);
        user.setIsPartyMember(c.isPartyMember);
        user.setPartyCellId(c.partyCellId);
        user.setHireDate(LocalDate.of(2020, 9, 1));
        user.setDisabled(false);

        // Assign standard role
        Set<Role> roles = new HashSet<>();
        roleRepository.findById("GIANG_VIEN").ifPresent(roles::add);
        roleRepository.findById("USER").ifPresent(roles::add);
        if (c.isManager) roleRepository.findById("TRUONG_KHOA").ifPresent(roles::add);
        if (c.personalId.equals("bithu_chibo")) roleRepository.findById("BI_THU_CHI_BO").ifPresent(roles::add);
        if (c.personalId.equals("thuky_cntt")) roleRepository.findById("THU_KY").ifPresent(roles::add);
        user.setRoles(roles);

        return userRepository.save(user);
    }

    private void createOrUpdateEvaluation(User user, EvaluationPeriod period, StaffSeedConfig c) {
        PersonalEvaluation eval = personalEvaluationRepository.findByPeriodIdAndUserId(period.getId(), user.getId())
                .orElseGet(() -> PersonalEvaluation.builder()
                        .period(period)
                        .userId(user.getId())
                        .build());

        eval.setFormType(EvaluationFormType.MAU_01_VIEN_CHUC);
        eval.setStatus(PersonalEvaluationStatus.SUBMITTED);
        eval.setSelfRating(c.selfRating);
        eval.setRegisteredTitlesJson(c.registeredTitlesJson);
        eval.setIsManager(c.isManager);
        eval.setIsPartyMember(c.isPartyMember);
        eval.setPartyCellId(c.partyCellId);
        eval.setCriteriaScoresJson(DEFAULT_CRITERIA_SCORES);
        eval.setSignatureUrl(DEFAULT_SVG_SIGNATURE);
        eval.setSignedAt(new Date());
        eval.setSubmittedAt(new Date());
        eval.setReturnReason(null);

        if (c.isCstdcs) {
            eval.setStrengths("Lập trường tư tưởng vững vàng, phẩm chất đạo đức gương mẫu; năng lực chuyên môn và NCKH xuất sắc; hoàn thành 130% định mức giảng dạy.");
            eval.setWeaknesses("Thời gian dành cho các hoạt động ngoại khóa đôi lúc chưa dàn đều các tháng cao điểm nghiên cứu.");
            eval.setRemedies("Lập kế hoạch công tác khoa học và chi tiết theo từng học kỳ.");
            eval.setCstdcsReportJson(CSTDCS_REPORT_SAMPLE);
        } else if (c.selfRating == AnnualEvaluationRating.HOAN_THANH_TOT_NHIEM_VU) {
            eval.setStrengths("Nhiệt tình, có trách nhiệm cao trong công tác giảng dạy; hoàn thành 100% định mức giờ giảng và 01 đề tài cấp cơ sở nghiệm thu đúng hạn.");
            eval.setWeaknesses("Thời gian dành cho NCKH chuyên sâu còn hạn chế.");
            eval.setRemedies("Chủ động tham gia nhóm nghiên cứu mạnh của Khoa, bố trí thời gian khoa học.");
            eval.setCstdcsReportJson(null);
        } else {
            eval.setStrengths("Thực hiện đầy đủ nhiệm vụ chuyên môn được phân công.");
            eval.setWeaknesses("Chưa hoàn thành đủ chỉ tiêu nghiên cứu khoa học trong năm học.");
            eval.setRemedies("Tập trung hoàn thành đề tài NCKH trong năm học tới.");
            eval.setCstdcsReportJson(null);
        }

        personalEvaluationRepository.save(eval);
    }

    private record StaffSeedConfig(
            String personalId,
            String fullName,
            String email,
            boolean isManager,
            boolean isPartyMember,
            String partyCellId,
            AnnualEvaluationRating selfRating,
            String registeredTitlesJson,
            boolean isCstdcs
    ) {}
}
