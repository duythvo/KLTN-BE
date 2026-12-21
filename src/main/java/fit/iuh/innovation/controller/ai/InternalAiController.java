package fit.iuh.innovation.controller.ai;

import fit.iuh.innovation.entity.enums.InnovationStatus;
import fit.iuh.innovation.repository.ai.DuplicateCheckRepository;
import fit.iuh.innovation.repository.innovation.InnovationRepository;
import fit.iuh.innovation.service.ai.DuplicateCheckService;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

/**
 * API nội bộ cho KLTN-AI kéo dữ liệu đồng bộ. Không dùng JWT (SecurityConfig cho qua
 * /internal/ai/**): bắt buộc header X-Internal-Key = ai.inbound-key (khoá riêng, khác khoá BE gọi
 * AI). Khoá trống → từ chối mọi request.
 */
@RestController
@RequestMapping("/internal/ai")
public class InternalAiController {
    private final byte[] key;
    private final DuplicateCheckRepository ids;
    private final InnovationRepository innovations;
    private final DuplicateCheckService service;

    public InternalAiController(
            @Value("${ai.inbound-key:}") String key,
            DuplicateCheckRepository ids,
            InnovationRepository innovations,
            DuplicateCheckService service) {
        this.key = key.getBytes(StandardCharsets.UTF_8);
        this.ids = ids;
        this.innovations = innovations;
        this.service = service;
    }

    /**
     * endedRounds: đợt đã công bố — AI không tính bài chưa công nhận của các đợt này vào chốt chặn
     * xoá hàng loạt.
     */
    public record Page(
            List<Map<String, Object>> items, long total, int page, List<String> endedRounds) {}

    @GetMapping("/innovations")
    @Transactional(readOnly = true)
    public Page innovations(
            @RequestHeader(value = "X-Internal-Key", defaultValue = "") String given,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "100") int size) {
        if (key.length < 32 || !MessageDigest.isEqual(key, given.getBytes(StandardCharsets.UTF_8)))
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        List<String> ended = service.expiredRounds();
        List<String> notIn = new ArrayList<>(ended);
        notIn.add("-"); // "not in" cần danh sách không rỗng
        var slice =
                ids.innovationIds(
                        InnovationStatus.DRAFT,
                        InnovationStatus.FINAL_APPROVED,
                        notIn,
                        PageRequest.of(Math.max(0, page), Math.min(200, Math.max(1, size))));
        var items =
                innovations.findAllById(slice.getContent()).stream().map(service::payload).toList();
        return new Page(items, slice.getTotalElements(), page, ended);
    }
}
