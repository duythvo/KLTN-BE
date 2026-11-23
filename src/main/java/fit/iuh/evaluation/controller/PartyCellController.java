package fit.iuh.evaluation.controller;

import fit.iuh.evaluation.entity.PartyCell;
import fit.iuh.evaluation.repository.PartyCellRepository;
import fit.iuh.shared.dto.response.ApiResponse;
import fit.iuh.shared.exception.AppException;
import fit.iuh.shared.exception.ErrorCode;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** Party cells (Chi bộ). Members are assigned on the user account (isPartyMember + partyCellId). */
@RestController
@RequestMapping("/api/ees/v1/party-cells")
@RequiredArgsConstructor
@SecurityRequirement(name = "bearer-key")
public class PartyCellController {
    private final PartyCellRepository partyCells;
    private final fit.iuh.evaluation.service.PartySecretaryRoleSync secretaryRoles;

    public record PartyCellRequest(@NotBlank @Size(max = 50) String code, @NotBlank @Size(max = 255) String name,
                                   String description, String secretaryId) {}

    @GetMapping
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<List<PartyCell>> list() {
        return ApiResponse.<List<PartyCell>>builder().result(partyCells.findAll(Sort.by("code"))).build();
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'QUAN_TRI_VIEN_HE_THONG')")
    public ApiResponse<PartyCell> create(@RequestBody @Valid PartyCellRequest request) {
        return ApiResponse.<PartyCell>builder().result(save(new PartyCell(), request)).build();
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUAN_TRI_VIEN_HE_THONG')")
    public ApiResponse<PartyCell> update(@PathVariable String id, @RequestBody @Valid PartyCellRequest request) {
        PartyCell cell = partyCells.findById(id).orElseThrow(() -> new AppException(ErrorCode.INVALID_REQUEST, "Không tìm thấy Chi bộ."));
        return ApiResponse.<PartyCell>builder().result(save(cell, request)).build();
    }

    private PartyCell save(PartyCell cell, PartyCellRequest request) {
        String code = request.code().trim();
        partyCells.findByCode(code).filter(other -> !other.getId().equals(cell.getId())).ifPresent(other -> {
            throw new AppException(ErrorCode.INVALID_REQUEST, "Mã Chi bộ \"" + code + "\" đã tồn tại.");
        });
        cell.setCode(code);
        cell.setName(request.name().trim());
        cell.setDescription(request.description());
        String oldSecretary = cell.getSecretaryId();
        cell.setSecretaryId(request.secretaryId() == null || request.secretaryId().isBlank() ? null : request.secretaryId());
        PartyCell saved = partyCells.save(cell);
        // vai trò BI_THU_CHI_BO đi theo bí thư đã chọn (Bí thư không kê khai)
        secretaryRoles.afterSecretaryChange(oldSecretary, saved.getSecretaryId());
        return saved;
    }
}
