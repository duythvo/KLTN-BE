package fit.iuh.controller;

import fit.iuh.dto.request.InnovationRoundCreationRequest;
import fit.iuh.dto.response.ApiResponse;
import fit.iuh.dto.response.InnovationRoundCreationResponse;
import fit.iuh.dto.response.InnovationRoundResponse;
import fit.iuh.service.InnovationRoundService;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/innovation-rounds")
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
@SecurityRequirement(name = "bearer-key")
public class InnovationRoundController {

    InnovationRoundService innovationRoundService;

    @GetMapping
    ApiResponse<List<InnovationRoundResponse>> getAll(){
        return ApiResponse.<List<InnovationRoundResponse>>builder()
                .result(innovationRoundService.getAll())
                .build();
    }

    @PostMapping
    ApiResponse<InnovationRoundCreationResponse> createInnovationRound(@RequestBody InnovationRoundCreationRequest request){
        return ApiResponse.<InnovationRoundCreationResponse>builder()
                .result(innovationRoundService.createInnovationRound(request))
                .build();
    }

    @GetMapping("/{id}")
    ApiResponse<InnovationRoundCreationResponse> getInnovationRoundById(@PathVariable String id){
        return ApiResponse.<InnovationRoundCreationResponse>builder()
                .result(innovationRoundService.getInnovationRoundDetail(id))
                .build();
    }
}
