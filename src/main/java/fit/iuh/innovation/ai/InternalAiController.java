package fit.iuh.innovation.ai;

import fit.iuh.innovation.entity.enums.InnovationStatus;
import fit.iuh.innovation.repository.innovation.InnovationRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;
import java.util.Map;

/**
 * API nội bộ cho KLTN-AI kéo dữ liệu đồng bộ. Không dùng JWT (SecurityConfig cho qua /internal/ai/**):
 * bắt buộc header X-Internal-Key = ai.inbound-key (khoá riêng, khác khoá BE gọi AI). Khoá trống → từ chối mọi request.
 */
@RestController
@RequestMapping("/internal/ai")
public class InternalAiController {
    private final byte[] key;
    private final DuplicateCheckRepository ids;
    private final InnovationRepository innovations;
    private final DuplicateCheckService service;

    public InternalAiController(@Value("${ai.inbound-key:}") String key, DuplicateCheckRepository ids,
                                InnovationRepository innovations, DuplicateCheckService service) {
        this.key = key.getBytes(StandardCharsets.UTF_8);
        this.ids = ids;
        this.innovations = innovations;
        this.service = service;
    }

    public record Page(List<Map<String, Object>> items, long total, int page) {}

    @GetMapping("/innovations")
    @Transactional(readOnly = true)
    public Page innovations(@RequestHeader(value = "X-Internal-Key", defaultValue = "") String given,
                            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "100") int size) {
        if (key.length < 32 || !MessageDigest.isEqual(key, given.getBytes(StandardCharsets.UTF_8)))
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        var slice = ids.innovationIds(InnovationStatus.DRAFT, PageRequest.of(Math.max(0, page), Math.min(200, Math.max(1, size))));
        var items = innovations.findAllById(slice.getContent()).stream().map(service::payload).toList();
        return new Page(items, slice.getTotalElements(), page);
    }
}
