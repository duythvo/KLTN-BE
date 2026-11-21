package fit.iuh.innovation.service.innovation.impl;

import fit.iuh.innovation.entity.enums.InnovationStatus;
import fit.iuh.innovation.repository.innovation.InnovationRepository;
import fit.iuh.innovation.service.innovation.InnovationQueryService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
@RequiredArgsConstructor
public class InnovationQueryServiceImpl implements InnovationQueryService {

    private static final List<InnovationStatus> APPROVED = List.of(InnovationStatus.TRUONG_APPROVED, InnovationStatus.FINAL_APPROVED);

    private final InnovationRepository innovationRepository;

    /** Chỉ tính sáng kiến thuộc đợt sáng kiến của đúng năm học đang xét (CV 882: CSTĐCS xét trong năm học). */
    @Override
    public boolean hasApprovedInnovation(String userId, String academicYear) {
        if (userId == null || academicYear == null || academicYear.isBlank()) {
            return false;
        }
        return innovationRepository.existsByAuthorAndAcademicYear(userId, academicYear.trim(), APPROVED);
    }

    @Override
    public List<ApprovedInnovation> findApprovedInnovations(String userId, String academicYear) {
        if (userId == null || academicYear == null || academicYear.isBlank()) {
            return List.of();
        }
        return innovationRepository.findApprovedByAuthorOrCoauthor(userId, academicYear.trim(), APPROVED).stream()
                .map(i -> new ApprovedInnovation(i.getId(), i.getInnovationName(), academicYear.trim(), i.getStatus().name(),
                        i.getUser() != null && (userId.equals(i.getUser().getId()) || userId.equalsIgnoreCase(i.getUser().getPersonalId()))))
                .toList();
    }

    @Override
    @org.springframework.transaction.annotation.Transactional(readOnly = true)
    public java.util.Map<String, List<ApprovedInnovation>> findApprovedInnovationsFor(java.util.Collection<String> userKeys, String academicYear) {
        java.util.Map<String, List<ApprovedInnovation>> result = new java.util.LinkedHashMap<>();
        String year = normalizeYear(academicYear);
        if (userKeys == null || userKeys.isEmpty() || year == null) return result;
        List<String> keys = userKeys.stream().filter(java.util.Objects::nonNull).distinct().toList();
        List<String> lower = keys.stream().map(k -> k.toLowerCase(java.util.Locale.ROOT)).toList();
        for (var i : innovationRepository.findByStatusAndAnyAuthor(keys, lower, APPROVED)) {
            if (!year.equals(roundYear(i.getInnovationRound()))) continue;
            for (String key : keys) {
                boolean main = matches(i.getUser(), key);
                boolean co = i.getCoInnovation() != null && i.getCoInnovation().stream().anyMatch(c -> matches(c.getUser(), key));
                if (main || co) result.computeIfAbsent(key, k -> new java.util.ArrayList<>())
                        .add(new ApprovedInnovation(i.getId(), i.getInnovationName(), year, i.getStatus().name(), main));
            }
        }
        result.values().forEach(l -> l.sort(java.util.Comparator.comparing(ApprovedInnovation::name, java.util.Comparator.nullsLast(String::compareTo))));
        return result;
    }

    private static boolean matches(fit.iuh.shared.entity.User u, String key) {
        return u != null && (key.equals(u.getId()) || key.equalsIgnoreCase(u.getPersonalId()));
    }

    /** "2026 - 2027", "2026–2027" → "2026-2027"; không đúng dạng năm học → null. */
    static String normalizeYear(String raw) {
        if (raw == null) return null;
        String s = raw.replaceAll("\\s", "").replace('\u2013', '-').replace('\u2014', '-');
        return s.matches("\\d{4}-\\d{4}") ? s : null;
    }

    /** Năm học của đợt sáng kiến: chuỗi đã ghi (chuẩn hoá), không có thì suy từ ngày bắt đầu đợt (năm học bắt đầu 01/08). */
    static String roundYear(fit.iuh.innovation.entity.InnovationRound r) {
        if (r == null) return null;
        String y = normalizeYear(r.getAcedamicYear());
        if (y != null || r.getStartDate() == null) return y;
        var d = r.getStartDate().toInstant().atZone(java.time.ZoneId.systemDefault()).toLocalDate();
        int start = d.getMonthValue() >= 8 ? d.getYear() : d.getYear() - 1;
        return start + "-" + (start + 1);
    }
}
