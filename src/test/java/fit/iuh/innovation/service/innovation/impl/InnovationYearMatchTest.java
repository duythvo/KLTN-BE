package fit.iuh.innovation.service.innovation.impl;

import fit.iuh.innovation.entity.InnovationRound;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Date;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/** Năm học của đợt sáng kiến khớp với năm học đợt đánh giá dù gõ lệch định dạng hoặc để trống (xét CSTĐCS). */
class InnovationYearMatchTest {

    private static InnovationRound round(String year, LocalDate start) {
        InnovationRound r = new InnovationRound();
        r.setAcedamicYear(year);
        r.setStartDate(start == null ? null : Date.from(start.atStartOfDay(ZoneId.systemDefault()).toInstant()));
        return r;
    }

    @Test
    void normalizesSpacesAndDashes() {
        assertEquals("2026-2027", InnovationQueryServiceImpl.normalizeYear(" 2026 - 2027 "));
        assertEquals("2026-2027", InnovationQueryServiceImpl.normalizeYear("2026–2027"));
        assertNull(InnovationQueryServiceImpl.normalizeYear("năm 2026"));
    }

    @Test
    void blankYearIsDerivedFromRoundStart() {
        assertEquals("2026-2027", InnovationQueryServiceImpl.roundYear(round(null, LocalDate.of(2026, 9, 1))));
        assertEquals("2026-2027", InnovationQueryServiceImpl.roundYear(round("", LocalDate.of(2027, 3, 15))));
        assertEquals("2025-2026", InnovationQueryServiceImpl.roundYear(round(" ", LocalDate.of(2026, 7, 31))));
        assertEquals("2026-2027", InnovationQueryServiceImpl.roundYear(round("2026 - 2027", LocalDate.of(2020, 1, 1))));
        assertNull(InnovationQueryServiceImpl.roundYear(round(null, null)));
    }
}
