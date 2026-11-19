package fit.iuh.evaluation.history;

import fit.iuh.shared.entity.User;
import fit.iuh.shared.exception.AppException;
import fit.iuh.shared.exception.ErrorCode;
import fit.iuh.shared.repository.user.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;

/** A staff member's own emulation history: only the signed-in user's rows are ever read or changed. */
@Service
@RequiredArgsConstructor
public class PersonalHistoryService {
    private static final Pattern YEAR = Pattern.compile("^(\\d{4})-(\\d{4})$");
    private final PersonalHistoryRepository records;
    private final UserRepository users;

    public record Item(String id, PersonalHistoryRecord.Kind kind, String academicYear, String content, String decisionNumber) {
        static Item of(PersonalHistoryRecord r) {
            return new Item(r.getId(), r.getKind(), r.getAcademicYear(), r.getContent(), r.getDecisionNumber());
        }
    }

    @Transactional(readOnly = true)
    public List<Item> mine() {
        return records.findByUserIdOrderByAcademicYearDescCreatedAtAsc(me().getId()).stream().map(Item::of).toList();
    }

    @Transactional
    public Item create(Item input) {
        Instant now = Instant.now();
        var saved = records.save(PersonalHistoryRecord.builder().userId(me().getId()).kind(input.kind())
                .academicYear(year(input.academicYear())).content(content(input.content()))
                .decisionNumber(decision(input.decisionNumber())).createdAt(now).updatedAt(now).build());
        return Item.of(saved);
    }

    @Transactional
    public Item update(String id, Item input) {
        PersonalHistoryRecord record = own(id);
        if (input.kind() != null) record.setKind(input.kind());
        record.setAcademicYear(year(input.academicYear()));
        record.setContent(content(input.content()));
        record.setDecisionNumber(decision(input.decisionNumber()));
        record.setUpdatedAt(Instant.now());
        return Item.of(records.save(record));
    }

    @Transactional
    public void delete(String id) {
        records.delete(own(id));
    }

    /** Excel import: adds every valid row that is not already there (same kind, year and content). */
    @Transactional
    public List<Item> importRows(List<Item> rows) {
        if (rows == null || rows.isEmpty()) throw new AppException(ErrorCode.INVALID_REQUEST, "Tệp không có dòng dữ liệu nào.");
        if (rows.size() > 500) throw new AppException(ErrorCode.INVALID_REQUEST, "Mỗi lần nhập tối đa 500 dòng.");
        String userId = me().getId();
        Set<String> existing = new HashSet<>();
        for (var r : records.findByUserIdOrderByAcademicYearDescCreatedAtAsc(userId)) existing.add(key(r.getKind(), r.getAcademicYear(), r.getContent()));
        Instant now = Instant.now();
        for (int i = 0; i < rows.size(); i++) {
            Item row = rows.get(i);
            String year, text;
            try {
                if (row.kind() == null) throw new AppException(ErrorCode.INVALID_REQUEST, "thiếu loại");
                year = year(row.academicYear());
                text = content(row.content());
            } catch (AppException e) {
                throw new AppException(ErrorCode.INVALID_REQUEST, "Dòng " + (i + 2) + ": " + e.getMessage());
            }
            if (!existing.add(key(row.kind(), year, text))) continue;
            records.save(PersonalHistoryRecord.builder().userId(userId).kind(row.kind()).academicYear(year).content(text)
                    .decisionNumber(decision(row.decisionNumber())).createdAt(now).updatedAt(now).build());
        }
        return mine();
    }

    private static String key(PersonalHistoryRecord.Kind kind, String year, String content) {
        return kind + "|" + year + "|" + content.toLowerCase();
    }

    private PersonalHistoryRecord own(String id) {
        PersonalHistoryRecord record = records.findById(id)
                .orElseThrow(() -> new AppException(ErrorCode.INVALID_REQUEST, "Không tìm thấy dòng lịch sử."));
        if (!Objects.equals(record.getUserId(), me().getId())) throw new AppException(ErrorCode.UNAUTHORIZED);
        return record;
    }

    private User me() {
        return users.findByPersonalId(SecurityContextHolder.getContext().getAuthentication().getName())
                .orElseThrow(() -> new AppException(ErrorCode.USER_NOT_EXISTED));
    }

    static String year(String value) {
        var m = value == null ? null : YEAR.matcher(value.trim());
        if (m == null || !m.matches() || Integer.parseInt(m.group(2)) != Integer.parseInt(m.group(1)) + 1)
            throw new AppException(ErrorCode.INVALID_REQUEST, "Năm học phải có dạng 2024-2025.");
        return value.trim();
    }

    private static String content(String value) {
        if (value == null || value.isBlank() || value.trim().length() > 500)
            throw new AppException(ErrorCode.INVALID_REQUEST, "Nội dung bắt buộc, tối đa 500 ký tự.");
        return value.trim();
    }

    private static String decision(String value) {
        if (value == null || value.isBlank()) return null;
        if (value.trim().length() > 200) throw new AppException(ErrorCode.INVALID_REQUEST, "Số quyết định tối đa 200 ký tự.");
        return value.trim();
    }
}
