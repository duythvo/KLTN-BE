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
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import fit.iuh.innovation.entity.InnovationRound;
import fit.iuh.innovation.entity.enums.PhaseTypeEnum;
import fit.iuh.innovation.repository.innovation.InnovationRoundRepository;
import fit.iuh.innovation.service.innovation.InnovationSchedule;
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

    private final InnovationRoundRepository rounds;

    /** Sáng kiến chưa công nhận được giữ trong kho thêm chừng này ngày sau khi đợt công bố, rồi AI tự xoá ở lần đồng bộ kế tiếp. */
    static final int KEEP_DAYS_AFTER_PUBLISH = 30;

    public InternalAiController(@Value("${ai.inbound-key:}") String key, DuplicateCheckRepository ids,
                                InnovationRepository innovations, DuplicateCheckService service, InnovationRoundRepository rounds) {
        this.key = key.getBytes(StandardCharsets.UTF_8);
        this.ids = ids;
        this.innovations = innovations;
        this.service = service;
        this.rounds = rounds;
    }

    /** Ngày đợt công bố: bắt đầu giai đoạn Công bố; không có thì ngày sau hạn cuối đợt (như job runDaily). null: chưa xác định. */
    static LocalDate publishedOn(InnovationRound r) {
        LocalDate announce = r.getInnovationPhases() == null ? null : r.getInnovationPhases().stream()
                .filter(p -> p.getPhaseType() == PhaseTypeEnum.ANNOUNCEMENT && p.getStartDate() != null)
                .map(p -> InnovationSchedule.day(p.getStartDate())).min(LocalDate::compareTo).orElse(null);
        if (announce != null) return announce;
        return r.getEndDate() == null ? null : InnovationSchedule.day(r.getEndDate()).plusDays(1);
    }

    /** Đợt đã công bố quá hạn giữ → sáng kiến chưa công nhận của đợt không còn trong kho. */
    static boolean expired(InnovationRound r, LocalDate today) {
        LocalDate published = r == null ? null : publishedOn(r);
        return published != null && today.isAfter(published.plusDays(KEEP_DAYS_AFTER_PUBLISH));
    }

    /** Đợt đã công bố quá KEEP_DAYS_AFTER_PUBLISH ngày (luôn có phần tử giả để mệnh đề "not in" hợp lệ). */
    private List<String> expiredRounds() {
        LocalDate today = InnovationSchedule.today();
        List<String> out = new ArrayList<>(List.of("-"));
        for (InnovationRound r : rounds.findAll()) if (expired(r, today)) out.add(r.getId());
        return out;
    }

    public record Page(List<Map<String, Object>> items, long total, int page) {}

    @GetMapping("/innovations")
    @Transactional(readOnly = true)
    public Page innovations(@RequestHeader(value = "X-Internal-Key", defaultValue = "") String given,
                            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "100") int size) {
        if (key.length < 32 || !MessageDigest.isEqual(key, given.getBytes(StandardCharsets.UTF_8)))
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        var slice = ids.innovationIds(InnovationStatus.DRAFT, InnovationStatus.FINAL_APPROVED, expiredRounds(), PageRequest.of(Math.max(0, page), Math.min(200, Math.max(1, size))));
        var items = innovations.findAllById(slice.getContent()).stream().map(service::payload).toList();
        return new Page(items, slice.getTotalElements(), page);
    }
}
