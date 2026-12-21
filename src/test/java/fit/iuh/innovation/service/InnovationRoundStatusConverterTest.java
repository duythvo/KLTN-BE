package fit.iuh.innovation.service;

import static org.junit.jupiter.api.Assertions.*;

import fit.iuh.innovation.entity.converter.InnovationRoundStatusConverter;
import fit.iuh.innovation.entity.enums.InnovationRoundStatus;
import java.util.Map;
import org.junit.jupiter.api.Test;

class InnovationRoundStatusConverterTest {
    private final InnovationRoundStatusConverter converter = new InnovationRoundStatusConverter();

    @Test
    void legacyRowsReadAsCanonicalStatusesAndOnlyCanonicalValuesAreWritten() {
        var legacy =
                Map.of(
                        "OPEN",
                        InnovationRoundStatus.ACTIVE,
                        "INACTIVE",
                        InnovationRoundStatus.DRAFT,
                        "COMPLETED",
                        InnovationRoundStatus.COMPLETE,
                        "CANCELLED",
                        InnovationRoundStatus.DISABLED);
        legacy.forEach(
                (stored, expected) -> {
                    assertEquals(expected, converter.convertToEntityAttribute(stored));
                    assertEquals(
                            expected.name(),
                            converter.convertToDatabaseColumn(
                                    converter.convertToEntityAttribute(stored)));
                });
        for (var status : InnovationRoundStatus.values()) {
            assertEquals(
                    status,
                    converter.convertToEntityAttribute(converter.convertToDatabaseColumn(status)));
        }
        assertEquals(InnovationRoundStatus.DRAFT, converter.convertToEntityAttribute(null));
        assertEquals("DRAFT", converter.convertToDatabaseColumn(null));
        assertThrows(
                IllegalArgumentException.class,
                () -> converter.convertToEntityAttribute("UNKNOWN"));
        assertEquals(4, InnovationRoundStatus.values().length);
    }
}
