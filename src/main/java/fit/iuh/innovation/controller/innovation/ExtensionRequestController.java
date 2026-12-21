package fit.iuh.innovation.controller.innovation;

import fit.iuh.innovation.entity.InnovationRound;
import fit.iuh.innovation.repository.innovation.InnovationRoundRepository;
import fit.iuh.notification.entity.Notification;
import fit.iuh.notification.service.NotificationService;
import fit.iuh.shared.constant.PredefinedRole;
import fit.iuh.shared.dto.response.ApiResponse;
import fit.iuh.shared.entity.Department;
import fit.iuh.shared.entity.User;
import fit.iuh.shared.exception.AppException;
import fit.iuh.shared.exception.ErrorCode;
import fit.iuh.shared.repository.department.DepartmentRepository;
import fit.iuh.shared.repository.user.UserRepository;
import fit.iuh.shared.security.CurrentRoles;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;

/**
 * Khoa đề nghị Phòng QLKH gia hạn giai đoạn của đợt (mục 12): chỉ gửi thông báo tới QLKH kèm link
 * sửa đợt. QLKH sửa đợt thì {@link
 * fit.iuh.innovation.service.innovation.support.PhaseChangeNotifier} tự báo lại cho khoa.
 */
@RestController
@RequestMapping(
        "/api/innovation-rounds/{roundId}/department-schedules/{departmentId}/extension-request")
@RequiredArgsConstructor
@SecurityRequirement(name = "bearer-key")
public class ExtensionRequestController {
    private static final DateTimeFormatter DMY = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final InnovationRoundRepository rounds;
    private final DepartmentRepository departments;
    private final UserRepository users;
    private final NotificationService notifications;

    public record Request(LocalDate until, String reason) {}

    public record Result(int notified) {}

    @PostMapping
    @PreAuthorize("hasAnyRole('ADMIN','QUAN_TRI_VIEN_KHOA')")
    @Operation(summary = "Đề nghị QLKH gia hạn giai đoạn của đợt")
    public ApiResponse<Result> request(
            @PathVariable String roundId,
            @PathVariable String departmentId,
            @RequestBody Request request) {
        InnovationRound round =
                rounds.findById(roundId)
                        .orElseThrow(() -> new AppException(ErrorCode.INNOVATION_ROUND_NOT_FOUND));
        Department dept =
                departments
                        .findById(departmentId)
                        .orElseThrow(
                                () ->
                                        new AppException(
                                                ErrorCode.INVALID_REQUEST, "Không tìm thấy khoa."));
        User me =
                users.findByPersonalId(
                                SecurityContextHolder.getContext().getAuthentication().getName())
                        .orElseThrow(() -> new AppException(ErrorCode.USER_NOT_EXISTED));
        if (!CurrentRoles.isAdmin()
                && (me.getDepartment() == null
                        || !Objects.equals(me.getDepartment().getId(), departmentId)))
            throw new AppException(ErrorCode.UNAUTHORIZED);
        if (request == null || request.until() == null)
            throw new AppException(ErrorCode.INVALID_REQUEST, "Chọn ngày muốn gia hạn đến.");
        String reason = request.reason() == null ? "" : request.reason().trim();
        if (reason.isEmpty())
            throw new AppException(ErrorCode.INVALID_REQUEST, "Nhập lý do đề nghị gia hạn.");
        if (reason.length() > 1000) reason = reason.substring(0, 1000);

        String content =
                dept.getDepartmentName()
                        + " đề nghị gia hạn đến "
                        + request.until().format(DMY)
                        + " ("
                        + Objects.toString(me.getFullName(), me.getPersonalId())
                        + ").\nLý do: "
                        + reason;
        String stamp = String.valueOf(System.currentTimeMillis() / 60_000);
        List<NotificationService.Message> messages =
                users.findByRoles_Name(PredefinedRole.QUAN_TRI_VIEN_QLKH_HTQT).stream()
                        .filter(u -> !u.isDisabled())
                        .map(
                                u ->
                                        new NotificationService.Message(
                                                u.getId(),
                                                "Đề nghị gia hạn đợt “" + round.getName() + "”",
                                                content,
                                                Notification.Type.EXTENSION_REQUESTED,
                                                "/innovation-rounds?editRoundId=" + round.getId(),
                                                "extension:"
                                                        + roundId
                                                        + ":"
                                                        + departmentId
                                                        + ":"
                                                        + stamp
                                                        + ":"
                                                        + u.getId()))
                        .toList();
        int sent = notifications.send(messages);
        return ApiResponse.<Result>builder().result(new Result(sent)).build();
    }
}
