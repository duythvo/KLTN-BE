package fit.iuh.evaluation.history;

import fit.iuh.evaluation.history.AchievementRecord.Kind;
import fit.iuh.evaluation.history.AchievementRecord.Source;
import fit.iuh.evaluation.history.AchievementRecord.Status;
import fit.iuh.evaluation.history.AchievementRecord.SubjectType;
import fit.iuh.shared.entity.User;
import fit.iuh.shared.exception.AppException;
import fit.iuh.shared.exception.ErrorCode;
import fit.iuh.shared.repository.user.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.Instant;
import java.time.LocalDate;
import java.util.*;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Lịch sử thi đua hợp nhất của cá nhân và đơn vị (PHASE-09, Giai đoạn 1b).
 * <ul>
 *   <li>Cán bộ tự nhập lịch sử của mình — lưu ngay (PENDING) và dùng điền sẵn Mẫu 06.</li>
 *   <li>Phòng TC-HC (giữ quyết định gốc) xác thực mọi lịch sử cá nhân — kể cả của trưởng đơn vị (quyết định 2026-11-21);
 *       lãnh đạo đơn vị chỉ xem lịch sử cán bộ trong đơn vị.</li>
 *   <li>Đơn vị nhập lịch sử tập thể; Phòng TC-HC xác thực.</li>
 * </ul>
 * Dòng VERIFIED vẫn sửa được nhưng sẽ quay về PENDING; dòng nguồn SYSTEM không ai sửa/xóa được.
 */
public interface AchievementHistoryService {
    /** Một dòng lịch sử trả về / nhận vào qua API. Các trường source, status, review* chỉ đọc. */
    public record Item(String id, Kind kind, String academicYear, AchievementCode code, String content,
                       String decisionNumber, LocalDate decisionDate, String issuingAuthority,
                       SubjectType subjectType, String userId, String ownerName, String departmentId,
                       Source source, Status status, String reviewNote, String reviewedBy, Instant reviewedAt) {

        /** Tương thích client cũ (chỉ gửi kind, năm, nội dung, số quyết định). */
        public Item(String id, Kind kind, String academicYear, String content, String decisionNumber) {
            this(id, kind, academicYear, null, content, decisionNumber, null, null,
                    null, null, null, null, null, null, null, null, null);
        }

        static Item of(AchievementRecord r, String ownerName) {
            return new Item(r.getId(), r.getKind(), r.getAcademicYear(), r.getCode(), r.getContent(),
                    r.getDecisionNumber(), r.getDecisionDate(), r.getIssuingAuthority(),
                    r.getSubjectType(), r.getUserId(), ownerName, r.getDepartmentId(),
                    r.getSource(), r.getStatus(), r.getReviewNote(), r.getReviewedBy(), r.getReviewedAt());
        }

        static Item of(AchievementRecord r) {
            return of(r, null);
        }
    }

    List<Item> mine();
    Item create(Item input);
    Item update(String id, Item input);
    void delete(String id);
    List<Item> importRows(List<Item> rows);
    List<Item> personalForReview(String departmentId, Status status);
    Item verify(String id);
    Item reject(String id, String note);
    List<Item> unitHistory(String departmentId);
    Item createUnit(String departmentId, Item input);
    Item updateUnit(String departmentId, String id, Item input);
    void deleteUnit(String departmentId, String id);
}
