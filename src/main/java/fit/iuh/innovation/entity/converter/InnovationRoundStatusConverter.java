package fit.iuh.innovation.entity.converter;

import fit.iuh.innovation.entity.enums.InnovationRoundStatus;
import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

/** Read legacy rows safely while deployments apply the status migration. */
@Converter
public class InnovationRoundStatusConverter
        implements AttributeConverter<InnovationRoundStatus, String> {
    @Override
    public String convertToDatabaseColumn(InnovationRoundStatus status) {
        return (status == null ? InnovationRoundStatus.DRAFT : status).name();
    }

    @Override
    public InnovationRoundStatus convertToEntityAttribute(String stored) {
        if (stored == null) return InnovationRoundStatus.DRAFT;
        return switch (stored) {
            case "OPEN" -> InnovationRoundStatus.ACTIVE;
            case "INACTIVE" -> InnovationRoundStatus.DRAFT;
            case "COMPLETED" -> InnovationRoundStatus.COMPLETE;
            case "CANCELLED" -> InnovationRoundStatus.DISABLED;
            default -> InnovationRoundStatus.valueOf(stored);
        };
    }
}
