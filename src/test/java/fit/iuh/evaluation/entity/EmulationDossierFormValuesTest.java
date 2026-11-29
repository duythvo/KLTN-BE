package fit.iuh.evaluation.entity;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Date;

import static org.assertj.core.api.Assertions.assertThat;

/** Các trường in văn bản của hồ sơ đơn vị lưu trong form_values_json: đọc / ghi như cột cũ. */
class EmulationDossierFormValuesTest {

    static final ZoneId VN = ZoneId.of("Asia/Ho_Chi_Minh");

    @Test
    void emptyDossierKeepsOldDefaults() {
        var d = EmulationDossier.builder().build();
        assertThat(d.getProposalNumber()).isNull();
        assertThat(d.getProposalDate()).isNull();
        assertThat(d.getAttendeeCount()).isZero();
        assertThat(d.getAbsentCount()).isZero();
        assertThat(d.getScannedProposalUrl()).isNull();
        assertThat(d.getFormValuesJson()).isNull();
    }

    @Test
    void valuesRoundTripThroughJson() {
        var d = new EmulationDossier();
        // ngày từ JSON request ("2026-11-28" → nửa đêm UTC) giữ đúng ngày theo giờ VN
        d.setProposalDate(Date.from(LocalDate.of(2026, 11, 28).atStartOfDay(ZoneOffset.UTC).toInstant()));
        d.setMeetingDate(Date.from(LocalDate.of(2026, 11, 20).atStartOfDay(VN).toInstant()));
        d.setProposalNumber("15/TTr-FIT");
        d.setMeetingMinutesNumber("15/BB-FIT");
        d.setAttendeeCount(12);
        d.setAbsentCount(3);
        d.setScannedProposalUrl("units/x/prop.docx");
        d.setScannedSummaryListUrl("units/x/sum.xlsx");
        d.setExceptionAttachmentUrl("units/x/gt.pdf");

        var copy = new EmulationDossier();
        copy.setFormValuesJson(d.getFormValuesJson()); // như đọc lại từ DB
        assertThat(copy.getProposalNumber()).isEqualTo("15/TTr-FIT");
        assertThat(copy.getMeetingMinutesNumber()).isEqualTo("15/BB-FIT");
        assertThat(copy.getProposalDate().toInstant().atZone(VN).toLocalDate()).isEqualTo(LocalDate.of(2026, 11, 28));
        assertThat(copy.getMeetingDate().toInstant().atZone(VN).toLocalDate()).isEqualTo(LocalDate.of(2026, 11, 20));
        assertThat(copy.getAttendeeCount()).isEqualTo(12);
        assertThat(copy.getAbsentCount()).isEqualTo(3);
        assertThat(copy.getScannedProposalUrl()).isEqualTo("units/x/prop.docx");
        assertThat(copy.getScannedSummaryListUrl()).isEqualTo("units/x/sum.xlsx");
        assertThat(copy.getExceptionAttachmentUrl()).isEqualTo("units/x/gt.pdf");
    }

    @Test
    void clearingAValueRemovesIt() {
        var d = new EmulationDossier();
        d.setScannedProposalUrl("k");
        d.setScannedProposalUrl(null);
        assertThat(d.getScannedProposalUrl()).isNull();
        assertThat(d.getFormValuesJson()).isNull();
    }

    /** Dữ liệu do migration V2_67 ghi (jsonb::text, có khoảng trắng, số nguyên). */
    @Test
    void readsMigratedJson() {
        var d = new EmulationDossier();
        d.setFormValuesJson("{\"absentCount\": 3, \"meetingDate\": \"2026-11-20\", \"proposalDate\": \"2026-11-28\", \"attendeeCount\": 12, "
                + "\"proposalNumber\": \"15/TTr-FIT\", \"scannedProposalUrl\": \"u/prop.docx\"}");
        assertThat(d.getAttendeeCount()).isEqualTo(12);
        assertThat(d.getProposalDate().toInstant().atZone(VN).toLocalDate()).isEqualTo(LocalDate.of(2026, 11, 28));
        assertThat(d.getScannedProposalUrl()).isEqualTo("u/prop.docx");
    }
}
