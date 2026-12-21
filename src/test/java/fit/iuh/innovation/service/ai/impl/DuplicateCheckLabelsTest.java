package fit.iuh.innovation.service.ai.impl;

import static org.junit.jupiter.api.Assertions.*;

import fit.iuh.innovation.entity.CoInnovation;
import fit.iuh.innovation.entity.DuplicateCheck;
import fit.iuh.innovation.entity.Innovation;
import fit.iuh.shared.entity.User;
import org.junit.jupiter.api.Test;

class DuplicateCheckLabelsTest {
    static User u(String id) {
        return User.builder().id(id).personalId(id).build();
    }

    @Test
    void textResultIsNotDone() {
        // DONE thì lượt đêm không tìm lại bằng AI nữa
        assertEquals(
                DuplicateCheck.Status.TEXT_ONLY,
                DuplicateCheckServiceImpl.statusOf(java.util.Map.of("method", "TEXT")));
        assertEquals(
                DuplicateCheck.Status.DONE,
                DuplicateCheckServiceImpl.statusOf(java.util.Map.of("method", "AI")));
        assertEquals(
                DuplicateCheck.Status.DONE, DuplicateCheckServiceImpl.statusOf(java.util.Map.of()));
    }

    @Test
    void shareAuthorByMainOrCoAuthor() {
        Innovation a = Innovation.builder().id("a").user(u("x")).build();
        Innovation b = Innovation.builder().id("b").user(u("x")).build();
        Innovation c = Innovation.builder().id("c").user(u("y")).build();
        assertTrue(DuplicateCheckServiceImpl.shareAuthor(a, b));
        assertFalse(DuplicateCheckServiceImpl.shareAuthor(a, c));
        c.getCoInnovation().add(CoInnovation.builder().user(u("x")).build());
        assertTrue(
                DuplicateCheckServiceImpl.shareAuthor(a, c)); // tác giả của a là đồng tác giả của c
        assertFalse(DuplicateCheckServiceImpl.shareAuthor(a, null));
    }

    @Test
    void listedOnlyRecognizedOrOpenRoundNotRejected() {
        java.time.LocalDate today = java.time.LocalDate.of(2026, 12, 15);
        // không có giai đoạn Công bố → ngày công bố = sau hạn cuối đợt 1 ngày
        var open =
                fit.iuh.innovation.entity.InnovationRound.builder()
                        .endDate(java.sql.Date.valueOf("2026-12-20"))
                        .build();
        var ended =
                fit.iuh.innovation.entity.InnovationRound.builder()
                        .endDate(java.sql.Date.valueOf("2026-12-14"))
                        .build();
        assertTrue(DuplicateCheckServiceImpl.listed(idea(open, "SUBMITTED"), today));
        assertFalse(DuplicateCheckServiceImpl.listed(idea(open, "KHOA_REJECTED"), today));
        assertFalse(DuplicateCheckServiceImpl.listed(idea(open, "TRUONG_REJECTED"), today));
        assertFalse(DuplicateCheckServiceImpl.listed(idea(open, "DRAFT"), today));
        assertFalse(
                DuplicateCheckServiceImpl.listed(
                        idea(ended, "TRUONG_APPROVED"),
                        today)); // công bố 15/12 = hôm nay → rời kho
        assertTrue(DuplicateCheckServiceImpl.listed(idea(ended, "FINAL_APPROVED"), today));
        assertFalse(DuplicateCheckServiceImpl.listed(null, today));
    }

    static Innovation idea(fit.iuh.innovation.entity.InnovationRound round, String status) {
        return Innovation.builder()
                .id(status)
                .innovationRound(round)
                .status(fit.iuh.innovation.entity.enums.InnovationStatus.valueOf(status))
                .build();
    }
}
