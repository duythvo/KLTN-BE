package fit.iuh.evaluation.controller;

import fit.iuh.evaluation.dto.PersonalEligibilitySummaryDto;
import fit.iuh.evaluation.service.EvaluationEligibilityService;
import fit.iuh.shared.dto.response.ApiResponse;
import fit.iuh.shared.entity.User;
import fit.iuh.shared.exception.AppException;
import fit.iuh.shared.exception.ErrorCode;
import fit.iuh.shared.repository.user.UserRepository;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/ees/v1/evaluation/eligibility")
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
@SecurityRequirement(name = "bearer-key")
@Tag(name = "EES - Evaluation Eligibility", description = "Kiểm tra điều kiện danh hiệu thi đua (LĐTT, CSTĐCS)")
public class EvaluationEligibilityController {

    EvaluationEligibilityService eligibilityService;
    UserRepository userRepository;
    fit.iuh.evaluation.policy.EvaluationAccessPolicy access;

    @GetMapping("/me")
    @Operation(summary = "Viên chức tự kiểm tra sơ bộ điều kiện danh hiệu thi đua của bản thân trong đợt")
    public ApiResponse<PersonalEligibilitySummaryDto> getMyEligibility(@RequestParam String periodId) {
        String personalId = SecurityContextHolder.getContext().getAuthentication().getName();
        User currentUser = userRepository.findByPersonalId(personalId)
                .or(() -> userRepository.findById(personalId))
                .orElseThrow(() -> new AppException(ErrorCode.USER_NOT_FOUND));

        PersonalEligibilitySummaryDto result = eligibilityService.evaluatePersonalEligibility(currentUser.getId(), periodId);
        return ApiResponse.<PersonalEligibilitySummaryDto>builder()
                .result(result)
                .build();
    }

    @GetMapping("/user/{userId}")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUAN_TRI_VIEN_HE_THONG', 'TRUONG_DON_VI', 'ADMIN_TCHC')")
    @Operation(summary = "Quản lý/Admin kiểm tra sơ bộ điều kiện danh hiệu thi đua cho viên chức")
    public ApiResponse<PersonalEligibilitySummaryDto> getUserEligibility(
            @PathVariable String userId,
            @RequestParam String periodId) {
        // Lãnh đạo đơn vị chỉ tra cứu cán bộ đơn vị mình; toàn trường tra cứu mọi người
        User target = userRepository.findById(userId).or(() -> userRepository.findByPersonalId(userId))
                .orElseThrow(() -> new AppException(ErrorCode.USER_NOT_FOUND));
        access.requireDepartment(fit.iuh.evaluation.policy.EvaluationAccessPolicy.departmentOf(target));
        PersonalEligibilitySummaryDto result = eligibilityService.evaluatePersonalEligibility(target.getId(), periodId);
        return ApiResponse.<PersonalEligibilitySummaryDto>builder()
                .result(result)
                .build();
    }
}

