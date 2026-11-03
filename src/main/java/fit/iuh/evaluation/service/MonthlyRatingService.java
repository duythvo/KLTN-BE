package fit.iuh.evaluation.service;

import fit.iuh.evaluation.dto.MonthlyRatingImportResultDto;
import fit.iuh.evaluation.dto.MonthlyRatingRequestDto;
import fit.iuh.evaluation.dto.MonthlyRatingResponseDto;
import org.springframework.web.multipart.MultipartFile;

import java.io.InputStream;
import java.util.List;

public interface MonthlyRatingService {
    MonthlyRatingImportResultDto importRatingsFromExcel(MultipartFile file, String periodId, String createdBy);
    MonthlyRatingImportResultDto importRatingsStream(InputStream inputStream, String periodId, String createdBy);
    List<MonthlyRatingResponseDto> getRatingsByPeriodAndUser(String periodId, String userId);
    List<MonthlyRatingResponseDto> getRatingsByPeriod(String periodId);
    MonthlyRatingResponseDto saveRating(MonthlyRatingRequestDto request, String actorId);
}

