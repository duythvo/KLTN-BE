package fit.iuh.evaluation.dto;

import lombok.*;
import lombok.experimental.FieldDefaults;

import java.util.ArrayList;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class MonthlyRatingImportResultDto {
    int totalRows;
    int successCount;
    int errorCount;
    @Builder.Default
    List<RowErrorDto> errors = new ArrayList<>();

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @FieldDefaults(level = AccessLevel.PRIVATE)
    public static class RowErrorDto {
        int rowNumber;
        String personalId;
        String reason;
    }
}

