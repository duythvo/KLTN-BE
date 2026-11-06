package fit.iuh.evaluation.controller;

import fit.iuh.evaluation.dto.PersonalCvDto;
import fit.iuh.evaluation.service.PersonalCvService;
import fit.iuh.shared.dto.response.ApiResponse;
import fit.iuh.shared.entity.User;
import fit.iuh.shared.repository.user.UserRepository;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/ees/v1/personal-cv")
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class PersonalCvController {

    PersonalCvService personalCvService;
    UserRepository userRepository;

    @GetMapping
    public ApiResponse<PersonalCvDto> getPersonalCv(
            @RequestParam(defaultValue = "2026-2027") String academicYear,
            Authentication authentication) {
        String actorUserId = authentication.getName();
        User user = userRepository.findById(actorUserId)
                .or(() -> userRepository.findByPersonalId(actorUserId))
                .orElse(null);
        String targetUserId = user != null ? user.getId() : actorUserId;

        PersonalCvDto result = personalCvService.getPersonalCv(targetUserId, academicYear);
        return ApiResponse.<PersonalCvDto>builder()
                .result(result)
                .message("Lấy phiếu bổ sung lý lịch thành công")
                .build();
    }

    @PostMapping
    public ApiResponse<PersonalCvDto> savePersonalCv(
            @RequestBody PersonalCvDto request,
            Authentication authentication) {
        String actorUserId = authentication.getName();
        PersonalCvDto result = personalCvService.savePersonalCv(request, actorUserId);
        return ApiResponse.<PersonalCvDto>builder()
                .result(result)
                .message("Lưu phiếu bổ sung lý lịch thành công")
                .build();
    }
}
