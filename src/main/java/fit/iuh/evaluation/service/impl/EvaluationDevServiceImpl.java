package fit.iuh.evaluation.service.impl;

import fit.iuh.evaluation.engine.enums.AnnualEvaluationRating;
import fit.iuh.evaluation.dto.PartyCellReviewRequestDto;
import fit.iuh.evaluation.dto.PersonalEvaluationRequestDto;
import fit.iuh.evaluation.dto.PersonalEvaluationResponseDto;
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
import fit.iuh.evaluation.entity.EvaluationActionLog;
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
    fit.iuh.evaluation.service.EvaluationEligibilityService eligibilityService;
    fit.iuh.evaluation.repository.EvaluationActionLogRepository actionLogRepository;
    /** Luồng thật của trang kê khai / nhận xét chi bộ (field injection để không đổi constructor). */
    @lombok.experimental.NonFinal
    @org.springframework.beans.factory.annotation.Autowired
    @org.springframework.context.annotation.Lazy
    fit.iuh.evaluation.service.PersonalEvaluationService personalEvaluationService;
    @lombok.experimental.NonFinal
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    @org.springframework.context.annotation.Lazy
    fit.iuh.evaluation.template.EesInputFieldService inputFieldService;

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
    public String seedDepartmentEvaluations(String departmentCode, String periodId) {
        // 2026-11-27: như người dùng tự làm — từng viên chức kê khai & nộp, rồi bí thư nhận xét Mẫu 03 (cùng service với giao diện)
        String code = departmentCode == null || departmentCode.isBlank() ? "CNTT" : departmentCode;
        String period = resolvePeriod(periodId).getId();
        return seedDeclarations(code, period) + "\n" + seedPartyReviews("CB_" + code, period);
    }

    private record StaffPlan(Department dept, List<StaffSeedConfig> manual, List<StaffSeedConfig> configs) {}

    /** Danh sách cán bộ CNTT dùng cho test (31 người thuộc diện đánh giá). */
    private StaffPlan staffPlan(String departmentCode) {
        Department dept = resolveDepartment(departmentCode);

        PartyCell partyCell = partyCellRepository.findByCode("CB_CNTT").orElseGet(() ->
                partyCellRepository.save(PartyCell.builder()
                        .code("CB_CNTT")
                        .name("Chi bộ Khoa Công nghệ Thông tin")
                        .description("Chi bộ Đảng bộ Khoa CNTT - Trường ĐH Công nghiệp TP.HCM")
                        .build())
        );

        // Bộ dữ liệu chuẩn bước 2 (docs/TEST-SCRIPT-PHASE-10-UI.md): khoa 31 người thuộc diện đánh giá.
        // gv_normal, gv_dangvien (quản lý + đảng viên) chỉ tạo tài khoản — người test tự kê khai.
        // 23 hồ sơ nộp sẵn: 5 ứng viên CSTĐCS (HTXS), 17 đăng ký LĐTT (gv_cntt_20 có tháng C), 1 Hoàn thành nhiệm vụ.
        String cell = partyCell.getId();
        String ldtt = "[\"TITLE_LDTT_CN\"]", both = "[\"TITLE_LDTT_CN\",\"TITLE_CSTDCS\"]";
        var htxs = AnnualEvaluationRating.HOAN_THANH_XUAT_SAC_NHIEM_VU;
        var htt = AnnualEvaluationRating.HOAN_THANH_TOT_NHIEM_VU;
        List<StaffSeedConfig> manual = List.of(
                new StaffSeedConfig("gv_normal", "ThS. Nguyễn Văn Thường (GV)", "gv_normal@iuh.edu.vn", false, false, null, null, null, false),
                new StaffSeedConfig("gv_dangvien", "TS. Trần Thị Đảng Viên (Trưởng BM, ĐV)", "gv_dangvien@iuh.edu.vn", true, true, cell, null, null, false));
        List<StaffSeedConfig> configs = new ArrayList<>(List.of(
                new StaffSeedConfig("truongkhoa_cntt", "PGS.TS. Phạm Văn Trưởng Khoa", "truongkhoa_cntt@iuh.edu.vn", true, true, cell, htxs, both, true),
                new StaffSeedConfig("gv_cntt_04", "TS. Phạm Đức Trọng (ĐV)", "gv_ductrong@iuh.edu.vn", false, true, cell, htxs, both, true),
                new StaffSeedConfig("bithu_chibo", "Đ/c Lê Văn Bí Thư (Chi bộ)", "bithu_chibo@iuh.edu.vn", false, true, cell, htt, ldtt, false),
                new StaffSeedConfig("thuky_cntt", "ThS. Hoàng Thị Thư Ký", "thuky_cntt@iuh.edu.vn", false, false, null, htt, ldtt, false),
                new StaffSeedConfig("gv_cntt_01", "ThS. Đỗ Tuấn Anh (GV)", "gv_tuananh@iuh.edu.vn", false, false, null, htt, ldtt, false),
                new StaffSeedConfig("gv_cntt_02", "TS. Vũ Thị Mỹ Hoa (ĐV)", "gv_myhoa@iuh.edu.vn", false, true, cell, htt, ldtt, false),
                new StaffSeedConfig("gv_cntt_03", "ThS. Lê Hoàng Long (GV)", "gv_hoanglong@iuh.edu.vn", false, false, null, htt, ldtt, false),
                new StaffSeedConfig("gv_cntt_05", "ThS. Đặng Thị Kim Ngân (GV)", "gv_kimngan@iuh.edu.vn", false, false, null,
                        AnnualEvaluationRating.HOAN_THANH_NHIEM_VU, "[]", false)));
        String[] names = {"ThS. Bùi Minh Khoa", "TS. Ngô Thị Lan", "ThS. Trịnh Quốc Bảo", "ThS. Lý Thanh Hà", "TS. Phan Văn Đức",
                "ThS. Mai Thị Thu", "ThS. Cao Văn Hùng", "TS. Đinh Thị Yến", "ThS. Tạ Quang Vinh", "ThS. Hồ Thị Ngọc",
                "ThS. Lâm Văn Phúc", "TS. Châu Thị Hằng", "ThS. Kiều Văn Tâm", "ThS. Võ Thị Hồng", "ThS. Dương Văn Lực"};
        for (int i = 0; i < names.length; i++) {
            int n = i + 6;
            String id = String.format("gv_cntt_%02d", n);
            boolean candidate = n <= 8; // gv_cntt_06..08: ứng viên CSTĐCS
            configs.add(new StaffSeedConfig(id, names[i], id + "@iuh.edu.vn", false, n % 4 == 0, n % 4 == 0 ? cell : null,
                    candidate ? htxs : htt, candidate ? both : ldtt, candidate));
        }

        return new StaffPlan(dept, manual, configs);
    }

    /** Tạo / cập nhật tài khoản cán bộ test (không tạo hồ sơ) — để nạp điểm tháng trước khi mở đợt (PHASE-11). */
    @Override
    @Transactional
    public String ensureDepartmentStaff(String departmentCode) {
        StaffPlan plan = staffPlan(departmentCode);
        // tài khoản hệ thống không thuộc khoa — không dự họp / bỏ phiếu, không tính vào 2/3 (PHASE-12 H1)
        for (String sys : List.of("admin", "superadmin", "00000001")) {
            userRepository.findByPersonalId(sys).ifPresent(u -> { u.setDepartment(null); userRepository.save(u); });
        }
        plan.manual().forEach(c -> ensureUser(c, plan.dept()));
        plan.configs().forEach(c -> ensureUser(c, plan.dept()));
        return (plan.manual().size() + plan.configs().size()) + " tài khoản";
    }

    /**
     * Bí thư nhận xét (Mẫu 03) mọi hồ sơ đang chờ của chi bộ — gọi đúng service của trang Nhận xét chi bộ, chạy dưới tài khoản bí thư
     * (kiểm tra quyền, hạn, ô bắt buộc của mẫu Mẫu 03 trong đợt, chữ ký như khi nhập tay).
     */
    @Override
    public String seedPartyReviews(String partyCellCode, String periodId) {
        EvaluationPeriod period = resolvePeriod(periodId);
        PartyCell partyCell = partyCellRepository.findByCode(partyCellCode != null ? partyCellCode : "CB_CNTT")
                .orElseThrow(() -> new AppException(ErrorCode.INVALID_REQUEST, "Không tìm thấy Chi bộ: " + partyCellCode));
        User reviewer = Optional.ofNullable(partyCell.getSecretaryId()).flatMap(userRepository::findById)
                .flatMap(r -> userRepository.findByPersonalId(r.getPersonalId()))   // kèm vai trò
                .orElseThrow(() -> new AppException(ErrorCode.INVALID_REQUEST, "Chi bộ " + partyCell.getCode() + " chưa có bí thư."));
        List<String> done = new ArrayList<>(), failed = new ArrayList<>();
        for (PersonalEvaluation eval : personalEvaluationRepository.findByPeriodId(period.getId())) {
            if (eval.getStatus() != PersonalEvaluationStatus.SUBMITTED || !fit.iuh.evaluation.policy.EvaluationAccessPolicy.needsPartyReview(eval)
                    || !partyCell.getId().equals(eval.getPartyCellId())) continue;
            String who = userRepository.findById(eval.getUserId()).map(User::getPersonalId).orElse(eval.getUserId());
            try {
                runAs(reviewer, () -> personalEvaluationService.submitPartyCellReview(PartyCellReviewRequestDto.builder()
                        .evaluationId(eval.getId())
                        .politicalIdeology("Tư tưởng chính trị vững vàng, kiên định chủ trương, đường lối đổi mới của Đảng.")
                        .ethicsLifestyle("Giữ gìn đạo đức trong sáng, lối sống giản dị, gương mẫu.")
                        .disciplineAwareness("Chấp hành nghiêm Điều lệ Đảng và quy định về những điều đảng viên không được làm.")
                        .workStyle("Tác phong làm việc khoa học, dân chủ, gần gũi đồng nghiệp và sinh viên.")
                        .dutyAssessment("Thực hiện đầy đủ, nghiêm túc chức trách, nhiệm vụ chuyên môn và công tác được giao.")
                        .leadershipAssessment("Có năng lực tập hợp, đoàn kết nội bộ tốt, phát huy dân chủ cơ sở.")
                        .weaknesses("Thời gian tham gia một số hoạt động phong trào chưa phân bố đều.")
                        .extraValues(fillInputs(inputFieldService == null ? List.of()
                                : inputFieldService.formFields("MAU_03", period.getId()).stream().filter(f -> f.bind() == null)
                                        .map(fit.iuh.evaluation.template.EesInputFieldService.FormField::field).toList()))
                        .signatureUrl(signatureOf(reviewer))
                        .build(), reviewer.getPersonalId()));
                done.add(who);
            } catch (Exception e) {
                failed.add(who + " (" + e.getMessage() + ")");
            }
        }
        return "Chi bộ " + partyCell.getCode() + ": " + reviewer.getPersonalId() + " đã nhận xét Mẫu 03 cho " + done.size() + " hồ sơ"
                + (done.isEmpty() ? "" : " — " + String.join(", ", done)) + (failed.isEmpty() ? "" : ". Lỗi: " + String.join("; ", failed));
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
        // Mô phỏng GĐ2 đã xong: trưởng đơn vị duyệt các hồ sơ đang chờ để vào danh sách bình xét
        List<String> staffIds = staff.stream().map(User::getId).toList();
        if (!staffIds.isEmpty()) {
            List<PersonalEvaluation> awaiting = personalEvaluationRepository.findByPeriodIdAndUserIdIn(period.getId(), staffIds).stream()
                    .filter(e -> e.getStatus() != null && e.getStatus().isAwaitingApproval()).toList();
            awaiting.forEach(e -> { e.setStatus(PersonalEvaluationStatus.UNIT_APPROVED); e.setApprovedAt(new Date()); e.setApprovedBy("dev-seed"); });
            personalEvaluationRepository.saveAll(awaiting);
        }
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
        // Bí thư chỉ có vai trò Bí thư (không kê khai, không vào phân hệ sáng kiến)
        if (!c.personalId.equals("bithu_chibo")) roleRepository.findById("GIANG_VIEN").ifPresent(roles::add);
        if (c.personalId.equals("truongkhoa_cntt") && !userRepository.unitAdminTakenByOther(dept.getId(), c.personalId)) { // mỗi khoa 1 QTV khoa
            roleRepository.findById("QUAN_TRI_VIEN_KHOA").ifPresent(roles::add);
        }
        if (c.personalId.equals("bithu_chibo")) roleRepository.findById("BI_THU_CHI_BO").ifPresent(roles::add);
        user.setRoles(roles);

        return userRepository.save(user);
    }

    private PersonalEvaluation createOrUpdateEvaluation(User user, EvaluationPeriod period, StaffSeedConfig c) {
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

        return personalEvaluationRepository.save(eval);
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

    /**
     * "Tạo dữ liệu khoa" (2026-11-27): kê khai & nộp hồ sơ cho từng viên chức còn lại của khoa Y NHƯ họ tự đăng nhập và nhập tay —
     * chạy dưới tài khoản của chính người đó, gọi đúng service của trang kê khai (mở hồ sơ → nộp): kiểm tra điều kiện danh hiệu
     * (CV 882), ô bắt buộc + "Thông tin bổ sung" của mẫu Mẫu 01 / Mẫu 6 trong đợt, chữ ký, hạn nộp; nộp xong tự vào danh sách bình xét
     * (Đảng viên quản lý chờ chi bộ nhận xét). Bỏ qua người đang bấm và người đã nộp. Mỗi người một kịch bản test (SCENARIOS);
     * danh hiệu chọn như người dùng thật: chỉ chọn danh hiệu đủ điều kiện (giao diện khoá danh hiệu không đạt).
     */
    @Override
    public String seedDeclarations(String departmentCodes, String periodId) {
        EvaluationPeriod period = resolvePeriod(periodId);
        String caller = currentPersonalId();
        StringBuilder out = new StringBuilder("Đợt " + period.getAcademicYear() + ":");
        for (String code : departmentCodes.split(",")) {
            Department dept = departmentRepository.findByDepartmentCode(code.trim())
                    .orElseThrow(() -> new AppException(ErrorCode.INVALID_REQUEST, "Không tìm thấy khoa: " + code));
            // nạp kèm vai trò (ngoài transaction — mỗi lần nộp là một transaction riêng như từng người tự bấm)
            List<User> staff = userRepository.findActiveWithRoles().stream()
                    .filter(u -> u.getDepartment() != null && dept.getId().equals(u.getDepartment().getId()) && u.isEvaluatedStaff())
                    .sorted(Comparator.comparing(User::getPersonalId)).toList();
            List<String> made = new ArrayList<>(), skipped = new ArrayList<>(), failed = new ArrayList<>();
            for (User u : staff) {
                PersonalEvaluation existing = personalEvaluationRepository.findByPeriodIdAndUserId(period.getId(), u.getId()).orElse(null);
                if (u.getPersonalId().equals(caller) || existing != null && existing.getStatus() != PersonalEvaluationStatus.DRAFT) {
                    skipped.add(u.getPersonalId());
                    continue;
                }
                try {
                    made.add(u.getPersonalId() + " (" + runAs(u, () -> declareAndSubmit(u, period)) + ")");
                } catch (Exception e) {
                    failed.add(u.getPersonalId() + " (" + e.getMessage() + ")");
                }
            }
            out.append("\n").append(code.trim()).append(": đã nộp ").append(made.size()).append(" hồ sơ — ").append(String.join("; ", made))
                    .append(skipped.isEmpty() ? "" : ". Bỏ qua (người đang bấm / đã nộp): " + String.join(", ", skipped))
                    .append(failed.isEmpty() ? "" : ". Không nộp được: " + String.join("; ", failed));
        }
        return out.toString();
    }

    /** Kịch bản test theo tài khoản (docs/TEST-ACCOUNTS.md): mức tự xếp loại + có muốn đăng ký CSTĐCS (đủ điều kiện mới đăng ký). */
    private record Scenario(AnnualEvaluationRating rating, boolean wantsCstdcs) {}

    private static final AnnualEvaluationRating HTXS = AnnualEvaluationRating.HOAN_THANH_XUAT_SAC_NHIEM_VU;
    private static final AnnualEvaluationRating HTT = AnnualEvaluationRating.HOAN_THANH_TOT_NHIEM_VU;
    private static final Map<String, Scenario> SCENARIOS = Map.of(
            "tk.cntt.test", new Scenario(HTXS, true),    // trưởng đơn vị, Đảng viên quản lý (chờ Mẫu 03); thử CSTĐCS
            "gv1.cntt.test", new Scenario(HTXS, true),   // có sáng kiến → CSTĐCS
            "gv2.cntt.test", new Scenario(HTXS, true),   // đồng tác giả sáng kiến → CSTĐCS (tranh suất với gv1); Đảng viên quản lý
            "gv3.cntt.test", new Scenario(HTXS, false),  // HTXS + LĐTT
            "gv4.cntt.test", new Scenario(HTT, false),   // 1 tháng C → không đủ LĐTT → không đăng ký
            "gv5.cntt.test", new Scenario(HTT, false),   // mới tuyển dụng → theo điều kiện thật
            "gv6.cntt.test", new Scenario(HTT, true));   // 1 tháng B → thử CSTĐCS không đạt, còn LĐTT

    private String declareAndSubmit(User u, EvaluationPeriod period) {
        Scenario sc = SCENARIOS.getOrDefault(u.getPersonalId(), new Scenario(HTT, false));
        // mở trang kê khai: tạo hồ sơ nháp như lần đầu vào (kèm lý lịch Mẫu 6 năm trước nếu có)
        PersonalEvaluationResponseDto draft = personalEvaluationService.getMyEvaluation(period.getId(), u.getPersonalId());
        AnnualEvaluationRating rating = sc.rating();
        boolean cstdcs = sc.wantsCstdcs() && eligible(u, period, rating, true);
        if (!cstdcs && rating == HTXS && !eligible(u, period, rating, false)) rating = HTT;  // không đạt gì ở HTXS → tự chọn lại HTT
        List<String> titles = cstdcs ? List.of("TITLE_LDTT_CN", "TITLE_CSTDCS")
                : eligible(u, period, rating, false) ? List.of("TITLE_LDTT_CN") : List.of();
        boolean manager = Boolean.TRUE.equals(u.getIsManager());
        String pid = period.getId();
        var req = PersonalEvaluationRequestDto.builder()
                .periodId(pid).formType(EvaluationFormType.MAU_01_VIEN_CHUC).selfRating(rating).registeredTitles(titles)
                .strengths("Nhiệt tình, có trách nhiệm trong công tác; hoàn thành đầy đủ khối lượng nhiệm vụ được giao trong năm học.")
                .weaknesses("Thời gian dành cho nghiên cứu khoa học chuyên sâu còn hạn chế.")
                .remedies("Chủ động lập kế hoạch công tác và nghiên cứu theo từng học kỳ.")
                .criteriaScoresJson(criteriaJson(EvaluationFormType.MAU_01_VIEN_CHUC, manager))
                .signatureUrl(signatureOf(u))
                .cstdcsReportJson(cstdcs ? mau06Report(u, manager, draft.getCstdcsReportJson(), pid) : draft.getCstdcsReportJson())
                .extraValues(fillInputs(inputFieldService == null ? List.of() : inputFieldService.inputFields("MAU_01", pid)))
                .isProxy(false)
                .build();
        var res = personalEvaluationService.submitEvaluation(req, u.getPersonalId());
        return ratingLabel(rating) + (cstdcs ? " + CSTĐCS (Mẫu 6)" : titles.isEmpty() ? ", không đăng ký danh hiệu" : " + LĐTT")
                + (PersonalEvaluationStatus.SUBMITTED.name().equals(String.valueOf(res.getStatus())) ? ", chờ chi bộ nhận xét" : ", vào danh sách bình xét");
    }

    private static String ratingLabel(AnnualEvaluationRating r) {
        return r == HTXS ? "HTXS" : r == HTT ? "HTT" : r.name();
    }

    /** Mẫu 6: lý lịch năm trước (nếu có) + nội dung mẫu; biến mới của mẫu Mẫu 6 trong đợt điền vào extraValues của báo cáo. */
    @SuppressWarnings("unchecked")
    private String mau06Report(User u, boolean manager, String previous, String periodId) {
        try {
            Map<String, Object> m = new LinkedHashMap<>(SEED_JSON.readValue(mau06Json(u, manager), Map.class));
            if (previous != null && !previous.isBlank()) m.putAll(SEED_JSON.readValue(previous, Map.class));
            if (inputFieldService != null)
                m.put("extraValues", fillInputs(inputFieldService.formFields("MAU_06_CSTDCS", periodId).stream().filter(f -> f.bind() == null)
                        .map(fit.iuh.evaluation.template.EesInputFieldService.FormField::field).toList()));
            return SEED_JSON.writeValueAsString(m);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    /** Giá trị hợp lệ cho mọi ô nhập của mẫu (như người dùng điền đủ): theo kiểu ô, lựa chọn đầu tiên, khoảng min–max. */
    private static Map<String, Object> fillInputs(List<fit.iuh.innovation.dto.request.form.MarkerFieldSchema> fields) {
        Map<String, Object> out = new LinkedHashMap<>();
        for (var f : fields) {
            Object v = sampleValue(f);
            if (v != null) out.put(f.name(), v);
        }
        return out;
    }

    private static Object sampleValue(fit.iuh.innovation.dto.request.form.MarkerFieldSchema f) {
        String type = f.type() == null ? "text" : f.type();
        List<String> options = f.options() == null || f.options().isEmpty() ? f.optionKeys() : f.options();
        return switch (type) {
            case "table", "repeat" -> List.of(fillInputs(f.columns() == null ? List.of() : f.columns()));
            case "checkbox" -> options == null || options.isEmpty() ? Boolean.TRUE : List.of(options.get(0));
            case "radio", "select" -> options == null || options.isEmpty() ? null : options.get(0);
            case "date" -> java.time.LocalDate.now().minusMonths(1).toString();
            case "number", "currency" -> String.valueOf(f.min() != null ? f.min().longValue() : 1);
            case "idNumber" -> "079085001234";
            case "email" -> "test@iuh.edu.vn";
            case "tel" -> "0901234567";
            case "signature", "image" -> DEFAULT_SVG_SIGNATURE;
            case "file" -> null; // cần tải file thật — để trống (nộp sẽ báo thiếu nếu mẫu bắt buộc)
            default -> (f.label() == null || f.label().isBlank() ? f.name() : f.label()) + " — nội dung kê khai mẫu";
        };
    }

    /** Chữ ký như người dùng chọn "Dùng chữ ký Profile"; chưa có chữ ký Profile thì "Ký mới". */
    private static String signatureOf(User u) {
        return u.getSignatureUrl() != null && !u.getSignatureUrl().isBlank() ? u.getSignatureUrl() : DEFAULT_SVG_SIGNATURE;
    }

    private static String currentPersonalId() {
        var auth = org.springframework.security.core.context.SecurityContextHolder.getContext().getAuthentication();
        return auth == null ? null : auth.getName();
    }

    /** Chạy thao tác như đang đăng nhập bằng tài khoản {@code u} (quyền theo vai trò của họ), xong trả lại người đang bấm. */
    private static <T> T runAs(User u, java.util.function.Supplier<T> action) {
        var ctx = org.springframework.security.core.context.SecurityContextHolder.getContext();
        var before = ctx.getAuthentication();
        List<org.springframework.security.core.authority.SimpleGrantedAuthority> roles = u.getRoles() == null ? List.of()
                : u.getRoles().stream().map(r -> new org.springframework.security.core.authority.SimpleGrantedAuthority("ROLE_" + r.getName())).toList();
        try {
            ctx.setAuthentication(new org.springframework.security.authentication.UsernamePasswordAuthenticationToken(u.getPersonalId(), null, roles));
            return action.get();
        } finally {
            ctx.setAuthentication(before);
        }
    }

    /** Đủ điều kiện danh hiệu (CSTĐCS hoặc LĐTT) theo điểm tháng / kỷ luật / sáng kiến hiện có; lỗi tra cứu = không. */
    private boolean eligible(User u, EvaluationPeriod period, AnnualEvaluationRating rating, boolean cstdcs) {
        try {
            var s = eligibilityService.evaluatePersonalEligibility(u.getId(), period.getId(), rating);
            var r = cstdcs ? s.getCstdcsResult() : s.getLdttResult();
            return r != null && r.eligible();
        } catch (Exception e) {
            log.warn("Không tra được điều kiện của {}: {}", u.getPersonalId(), e.getMessage());
            return false;
        }
    }

    private static final com.fasterxml.jackson.databind.ObjectMapper SEED_JSON = new com.fasterxml.jackson.databind.ObjectMapper();

    private static String criteriaJson(EvaluationFormType form, boolean manager) {
        Map<String, String> m = new LinkedHashMap<>();
        m.put("position", form == EvaluationFormType.MAU_02_NGUOI_LAO_DONG ? "Chuyên viên" : manager ? "Giảng viên chính; Trưởng bộ môn" : "Giảng viên");
        m.put("politicalIdeology", "Chấp hành nghiêm đường lối của Đảng, chính sách pháp luật của Nhà nước và quy chế của Nhà trường.");
        m.put("ethicsLifestyle", "Giữ gìn phẩm chất đạo đức nhà giáo, lối sống giản dị, gương mẫu.");
        m.put("workStyle", "Tác phong làm việc khoa học, đúng giờ, tôn trọng sinh viên và đồng nghiệp.");
        m.put("disciplineSense", "Chấp hành tốt kỷ luật lao động và nội quy của Trường.");
        m.put("taskPerformance", "Hoàn thành tốt định mức giờ chuẩn giảng dạy và nhiệm vụ được giao.");
        m.put("serviceAttitude", "Tận tâm, chu đáo, đúng chuẩn mực văn hóa ứng xử.");
        if (manager && form == EvaluationFormType.MAU_01_VIEN_CHUC) {
            m.put("unitOperationResult", "Đơn vị hoàn thành tốt kế hoạch năm học; không có vi phạm.");
            m.put("leadershipCapacity", "Điều hành đơn vị hiệu quả, phân công hợp lý, kiểm tra đôn đốc thường xuyên.");
            m.put("solidarityCapacity", "Đoàn kết nội bộ tốt, phát huy dân chủ, được tập thể tín nhiệm.");
        }
        try { return SEED_JSON.writeValueAsString(m); } catch (Exception e) { throw new IllegalStateException(e); }
    }

    /** Mẫu 6 theo bản gốc (lý lịch đủ trường bắt buộc); sáng kiến / lịch sử lấy từ hệ thống khi xem. */
    private static String mau06Json(User u, boolean manager) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("birthDate", "1985-05-15");
        m.put("gender", "Nam");
        m.put("ethnicity", "Kinh");
        m.put("religion", "Không");
        m.put("homeTown", "Thành phố Hồ Chí Minh");
        m.put("residence", "Phường Hạnh Thông, Thành phố Hồ Chí Minh");
        m.put("position", manager ? "Đảng viên; Trưởng bộ môn" : "Giảng viên");
        m.put("educationLevel", "Trung cấp lý luận chính trị; Thạc sĩ");
        m.put("degree", "Thạc sĩ");
        m.put("duties", "Giảng dạy các học phần chuyên ngành, hướng dẫn khóa luận tốt nghiệp và nghiên cứu khoa học theo phân công của Khoa.");
        m.put("results", "Hoàn thành 130% định mức giờ chuẩn giảng dạy; chủ trì 01 đề tài NCKH cấp Trường nghiệm thu loại Xuất sắc; "
                + "công bố 02 bài báo khoa học; hướng dẫn sinh viên đạt giải NCKH cấp Trường.");
        m.put("initiatives", List.of());
        m.put("ratingsHistory", List.of());
        m.put("titlesHistory", List.of());
        m.put("awardsHistory", List.of());
        try { return SEED_JSON.writeValueAsString(m); } catch (Exception e) { throw new IllegalStateException(e); }
    }
}
