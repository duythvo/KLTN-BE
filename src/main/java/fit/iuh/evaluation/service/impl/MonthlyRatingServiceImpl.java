package fit.iuh.evaluation.service.impl;

import fit.iuh.evaluation.audit.AuditLog;
import fit.iuh.evaluation.audit.AuditLogRepository;
import fit.iuh.shared.util.JsonUtils;
import fit.iuh.evaluation.dto.MonthlyRatingImportResultDto;
import fit.iuh.evaluation.dto.MonthlyRatingRequestDto;
import fit.iuh.evaluation.dto.MonthlyRatingResponseDto;
import fit.iuh.evaluation.engine.enums.MonthlyRatingGrade;
import fit.iuh.evaluation.entity.EvaluationPeriod;
import fit.iuh.evaluation.entity.MonthlyRating;
import fit.iuh.evaluation.repository.EvaluationPeriodRepository;
import fit.iuh.evaluation.repository.MonthlyRatingRepository;
import fit.iuh.evaluation.service.MonthlyRatingService;
import fit.iuh.shared.entity.User;
import fit.iuh.shared.exception.AppException;
import fit.iuh.shared.exception.ErrorCode;
import fit.iuh.shared.repository.user.UserRepository;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import lombok.extern.slf4j.Slf4j;
import org.apache.poi.ss.usermodel.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.InputStream;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
@Slf4j
public class MonthlyRatingServiceImpl implements MonthlyRatingService {

    EvaluationPeriodRepository periodRepository;
    MonthlyRatingRepository monthlyRatingRepository;
    UserRepository userRepository;
    AuditLogRepository auditLogRepository;

    @Override
    @Transactional
    public MonthlyRatingImportResultDto importRatingsFromExcel(MultipartFile file, String periodId, String createdBy) {
        if (file == null || file.isEmpty()) {
            throw new AppException(ErrorCode.INVALID_REQUEST, "File import không được để trống");
        }
        try (InputStream inputStream = file.getInputStream()) {
            return importRatingsStream(inputStream, periodId, createdBy);
        } catch (AppException ae) {
            throw ae;
        } catch (Exception e) {
            log.error("Lỗi khi đọc file Excel import: {}", e.getMessage(), e);
            throw new AppException(ErrorCode.INTERNAL_SERVER_ERROR, "Không thể đọc dữ liệu từ file Excel: " + e.getMessage());
        }
    }

    @Override
    @Transactional
    public MonthlyRatingImportResultDto importRatingsStream(InputStream inputStream, String periodId, String createdBy) {
        EvaluationPeriod period = periodRepository.findById(periodId)
                .orElseThrow(() -> new AppException(ErrorCode.PERIOD_NOT_FOUND));

        int startYear = 2024;
        int endYear = 2025;
        if (period.getAcademicYear() != null && period.getAcademicYear().contains("-")) {
            String[] parts = period.getAcademicYear().split("-");
            try {
                startYear = Integer.parseInt(parts[0].trim());
                endYear = Integer.parseInt(parts[1].trim());
            } catch (Exception ignored) {
            }
        }

        MonthlyRatingImportResultDto result = MonthlyRatingImportResultDto.builder()
                .errors(new ArrayList<>())
                .build();

        try (Workbook workbook = WorkbookFactory.create(inputStream)) {
            Sheet sheet = workbook.getSheetAt(0);
            int lastRowNum = sheet.getLastRowNum();

            // 1. Quét tìm dòng tiêu đề (header row)
            int headerRowIndex = -1;
            int colPersonalId = -1;
            int colMonth = -1;
            int colRating = -1;
            int colNote = -1;
            Map<Integer, Integer> monthColMap = new HashMap<>(); // colIndex -> month (1..12)

            for (int r = 0; r <= Math.min(15, lastRowNum); r++) {
                Row row = sheet.getRow(r);
                if (row == null) continue;
                for (int c = 0; c < row.getLastCellNum(); c++) {
                    String cellVal = getCellStringValue(row.getCell(c)).toLowerCase().trim();
                    if (cellVal.contains("mã nhân sự") || cellVal.contains("mã cán bộ") || cellVal.contains("mã số") || cellVal.equals("personal_id")) {
                        headerRowIndex = r;
                        colPersonalId = c;
                    }
                    if (cellVal.equals("tháng") || cellVal.equals("month")) {
                        colMonth = c;
                    }
                    if (cellVal.contains("xếp loại") || cellVal.contains("loại") || cellVal.equals("rating") || cellVal.equals("grade")) {
                        colRating = c;
                    }
                    if (cellVal.contains("ghi chú") || cellVal.equals("note")) {
                        colNote = c;
                    }
                    // Kiểm tra xem có cột tháng theo ma trận không (ví dụ: "tháng 1", "t1", "tháng 8")
                    Integer detectedMonth = parseMonthHeader(cellVal);
                    if (detectedMonth != null) {
                        monthColMap.put(c, detectedMonth);
                    }
                }
                if (colPersonalId != -1) {
                    break;
                }
            }

            if (headerRowIndex == -1 || colPersonalId == -1) {
                throw new AppException(ErrorCode.INVALID_REQUEST, "File Excel không hợp lệ: Không tìm thấy cột 'Mã nhân sự' hoặc 'Mã cán bộ'");
            }

            boolean isMatrixMode = !monthColMap.isEmpty();

            // TỐI ƯU HIỆU NĂNG & TRÁNH TIMEOUT:
            // 1. Preload toàn bộ Users theo personalId
            Map<String, User> userCache = new HashMap<>();
            userRepository.findAll().forEach(u -> {
                if (u.getPersonalId() != null && !u.getPersonalId().isBlank()) {
                    userCache.put(u.getPersonalId().trim().toUpperCase(), u);
                }
            });

            // 2. Preload toàn bộ điểm tháng hiện có của đợt này
            List<MonthlyRating> existingRatings = monthlyRatingRepository.findByPeriodId(period.getId());
            Map<String, MonthlyRating> ratingLookup = new HashMap<>();
            for (MonthlyRating r : existingRatings) {
                ratingLookup.put(r.getUserId() + "_" + r.getMonth() + "_" + r.getYear(), r);
            }

            // Map chứa danh sách các bản ghi cần lưu (saveAll vào cuối đợt)
            Map<String, MonthlyRating> toSaveRatings = new HashMap<>();

            int totalRows = 0;
            int successCount = 0;

            for (int r = headerRowIndex + 1; r <= lastRowNum; r++) {
                Row row = sheet.getRow(r);
                if (row == null) continue;

                String rawPersonalId = getCellStringValue(row.getCell(colPersonalId)).trim();
                if (rawPersonalId.isEmpty() || rawPersonalId.toLowerCase().contains("tổng cộng") || rawPersonalId.startsWith("…")) {
                    continue;
                }

                totalRows++;
                final int currentRowNum = r + 1;

                User user = userCache.get(rawPersonalId.toUpperCase());
                if (user == null) {
                    result.getErrors().add(MonthlyRatingImportResultDto.RowErrorDto.builder()
                            .rowNumber(currentRowNum)
                            .personalId(rawPersonalId)
                            .reason("Mã cán bộ/nhân sự [" + rawPersonalId + "] không tồn tại trong hệ thống IUH")
                            .build());
                    continue;
                }

                if (isMatrixMode) {
                    // Chế độ nhiều cột tháng trên cùng 1 dòng
                    boolean hasAtLeastOne = false;
                    for (Map.Entry<Integer, Integer> entry : monthColMap.entrySet()) {
                        int c = entry.getKey();
                        int m = entry.getValue();
                        String gradeStr = getCellStringValue(row.getCell(c)).trim();
                        if (gradeStr.isEmpty() || gradeStr.equals("-")) continue;

                        MonthlyRatingGrade grade = parseRatingGrade(gradeStr);
                        if (grade == null) {
                            result.getErrors().add(MonthlyRatingImportResultDto.RowErrorDto.builder()
                                    .rowNumber(currentRowNum)
                                    .personalId(rawPersonalId)
                                    .reason("Giá trị xếp loại tháng " + m + " không hợp lệ: " + gradeStr)
                                    .build());
                            continue;
                        }

                        int year = (m >= 8) ? startYear : endYear;
                        String key = user.getId() + "_" + m + "_" + year;
                        MonthlyRating rating = ratingLookup.get(key);
                        if (rating != null) {
                            rating.setRating(grade);
                            toSaveRatings.put(key, rating);
                        } else {
                            MonthlyRating newRating = toSaveRatings.computeIfAbsent(key, k -> MonthlyRating.builder()
                                    .userId(user.getId())
                                    .period(period)
                                    .month(m)
                                    .year(year)
                                    .rating(grade)
                                    .createdBy(createdBy)
                                    .build());
                            newRating.setRating(grade);
                        }
                        hasAtLeastOne = true;
                    }
                    if (hasAtLeastOne) {
                        successCount++;
                    }
                } else {
                    // Chế độ 1 dòng = 1 tháng
                    if (colMonth == -1 || colRating == -1) {
                        result.getErrors().add(MonthlyRatingImportResultDto.RowErrorDto.builder()
                                .rowNumber(currentRowNum)
                                .personalId(rawPersonalId)
                                .reason("Thiếu cột 'Tháng' hoặc 'Xếp loại' trong biểu mẫu")
                                .build());
                        continue;
                    }

                    String monthStr = getCellStringValue(row.getCell(colMonth)).trim();
                    String gradeStr = getCellStringValue(row.getCell(colRating)).trim();
                    String note = (colNote != -1) ? getCellStringValue(row.getCell(colNote)).trim() : null;

                    int month;
                    try {
                        month = (int) Double.parseDouble(monthStr);
                    } catch (NumberFormatException e) {
                        result.getErrors().add(MonthlyRatingImportResultDto.RowErrorDto.builder()
                                .rowNumber(currentRowNum)
                                .personalId(rawPersonalId)
                                .reason("Tháng không hợp lệ: " + monthStr)
                                .build());
                        continue;
                    }

                    if (month < 1 || month > 12) {
                        result.getErrors().add(MonthlyRatingImportResultDto.RowErrorDto.builder()
                                .rowNumber(currentRowNum)
                                .personalId(rawPersonalId)
                                .reason("Tháng phải từ 1 đến 12")
                                .build());
                        continue;
                    }

                    MonthlyRatingGrade grade = parseRatingGrade(gradeStr);
                    if (grade == null) {
                        result.getErrors().add(MonthlyRatingImportResultDto.RowErrorDto.builder()
                                .rowNumber(currentRowNum)
                                .personalId(rawPersonalId)
                                .reason("Xếp loại không hợp lệ: " + gradeStr)
                                .build());
                        continue;
                    }

                    int year = (month >= 8) ? startYear : endYear;
                    String key = user.getId() + "_" + month + "_" + year;
                    MonthlyRating rating = ratingLookup.get(key);
                    if (rating != null) {
                        rating.setRating(grade);
                        if (note != null && !note.isBlank()) {
                            rating.setNote(note);
                        }
                        toSaveRatings.put(key, rating);
                    } else {
                        MonthlyRating newRating = toSaveRatings.computeIfAbsent(key, k -> MonthlyRating.builder()
                                .userId(user.getId())
                                .period(period)
                                .month(month)
                                .year(year)
                                .rating(grade)
                                .note(note)
                                .createdBy(createdBy)
                                .build());
                        newRating.setRating(grade);
                        if (note != null && !note.isBlank()) {
                            newRating.setNote(note);
                        }
                    }
                    successCount++;
                }
            }

            // Lưu toàn bộ dữ liệu chỉ bằng 1 câu lệnh batch saveAll
            if (!toSaveRatings.isEmpty()) {
                monthlyRatingRepository.saveAll(toSaveRatings.values());
            }

            result.setTotalRows(totalRows);
            result.setSuccessCount(successCount);
            result.setErrorCount(result.getErrors().size());

            // Ghi nhật ký kiểm toán (AuditLog)
            try {
                auditLogRepository.save(AuditLog.builder()
                        .actorId(createdBy != null ? createdBy : "SYSTEM")
                        .actorRole("ADMIN_TCHC")
                        .actionType("IMPORT_MONTHLY_RATINGS")
                        .targetEntityType("EvaluationPeriod")
                        .targetEntityId(periodId)
                        .status("SUCCESS")
                        .detailsJson(JsonUtils.mapToJson(
                                "totalRows", totalRows,
                                "successCount", successCount,
                                "errorCount", result.getErrorCount()
                        ))
                        .build());
            } catch (Exception logEx) {
                log.warn("Không thể ghi audit log: {}", logEx.getMessage());
            }

            return result;
        } catch (AppException ae) {
            throw ae;
        } catch (Exception e) {
            log.error("Lỗi khi parse file Excel: {}", e.getMessage(), e);
            throw new AppException(ErrorCode.INTERNAL_SERVER_ERROR, "Không thể phân tích dữ liệu Excel: " + e.getMessage());
        }
    }

    private void upsertRating(String userId, EvaluationPeriod period, int month, int year,
                              MonthlyRatingGrade grade, String note, String createdBy) {
        Optional<MonthlyRating> existing = monthlyRatingRepository
                .findByUserIdAndPeriodIdAndMonthAndYear(userId, period.getId(), month, year);

        if (existing.isPresent()) {
            MonthlyRating rating = existing.get();
            rating.setRating(grade);
            if (note != null && !note.isBlank()) {
                rating.setNote(note);
            }
            monthlyRatingRepository.save(rating);
        } else {
            MonthlyRating rating = MonthlyRating.builder()
                    .userId(userId)
                    .period(period)
                    .month(month)
                    .year(year)
                    .rating(grade)
                    .note(note)
                    .createdBy(createdBy)
                    .build();
            monthlyRatingRepository.save(rating);
        }
    }

    private MonthlyRatingGrade parseRatingGrade(String raw) {
        if (raw == null) return null;
        String normalized = raw.trim().toUpperCase();
        return switch (normalized) {
            case "A", "LOẠI A", "XUẤT SẮC" -> MonthlyRatingGrade.A;
            case "B", "LOẠI B", "TỐT" -> MonthlyRatingGrade.B;
            case "C", "LOẠI C", "HOÀN THÀNH" -> MonthlyRatingGrade.C;
            case "D", "LOẠI D", "KHÔNG HOÀN THÀNH" -> MonthlyRatingGrade.D;
            case "THAI SẢN", "THAI_SAN", "NGHI_THAI_SAN" -> MonthlyRatingGrade.NGHI_THAI_SAN;
            case "ỐM", "OM", "NGHI_OM" -> MonthlyRatingGrade.NGHI_OM;
            case "KHÔNG XẾP LOẠI", "KHONG_XEP_LOAI", "KXL" -> MonthlyRatingGrade.KHONG_XEP_LOAI;
            default -> null;
        };
    }

    private Integer parseMonthHeader(String text) {
        if (text == null) return null;
        String val = text.toLowerCase().trim();
        Pattern pattern = Pattern.compile("(?:tháng|t|m)\\s*([0-9]{1,2})");
        Matcher matcher = pattern.matcher(val);
        if (matcher.find()) {
            try {
                int m = Integer.parseInt(matcher.group(1));
                if (m >= 1 && m <= 12) return m;
            } catch (NumberFormatException ignored) {
            }
        }
        return null;
    }

    private String getCellStringValue(Cell cell) {
        if (cell == null) return "";
        return switch (cell.getCellType()) {
            case STRING -> cell.getStringCellValue();
            case NUMERIC -> {
                if (DateUtil.isCellDateFormatted(cell)) {
                    yield cell.getDateCellValue().toString();
                }
                double d = cell.getNumericCellValue();
                if (d == (long) d) {
                    yield String.valueOf((long) d);
                } else {
                    yield String.valueOf(d);
                }
            }
            case BOOLEAN -> String.valueOf(cell.getBooleanCellValue());
            case FORMULA -> {
                try {
                    yield cell.getStringCellValue();
                } catch (Exception e) {
                    try {
                        yield String.valueOf((long) cell.getNumericCellValue());
                    } catch (Exception ex) {
                        yield "";
                    }
                }
            }
            default -> "";
        };
    }

    @Override
    @Transactional(readOnly = true)
    public List<MonthlyRatingResponseDto> getRatingsByPeriodAndUser(String periodId, String userId) {
        User user = userRepository.findById(userId)
                .or(() -> userRepository.findByPersonalId(userId))
                .orElseThrow(() -> new AppException(ErrorCode.USER_NOT_FOUND, "Mã nhân sự [" + userId + "] không tồn tại trong hệ thống IUH"));

        List<MonthlyRating> ratings = monthlyRatingRepository.findByUserIdAndPeriodIdOrderByMonthAsc(userId, periodId);
        return ratings.stream().map(r -> MonthlyRatingResponseDto.builder()
                .id(r.getId())
                .userId(r.getUserId())
                .personalId(user.getPersonalId())
                .fullName(user.getFullName())
                .periodId(periodId)
                .month(r.getMonth())
                .year(r.getYear())
                .rating(r.getRating())
                .note(r.getNote())
                .build()
        ).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<MonthlyRatingResponseDto> getRatingsByPeriod(String periodId) {
        List<MonthlyRating> ratings = monthlyRatingRepository.findByPeriodId(periodId);
        Map<String, User> userMap = new HashMap<>();

        return ratings.stream().map(r -> {
            User u = userMap.computeIfAbsent(r.getUserId(), id -> userRepository.findById(id).orElse(null));
            return MonthlyRatingResponseDto.builder()
                    .id(r.getId())
                    .userId(r.getUserId())
                    .personalId(u != null ? u.getPersonalId() : "")
                    .fullName(u != null ? u.getFullName() : "")
                    .periodId(periodId)
                    .month(r.getMonth())
                    .year(r.getYear())
                    .rating(r.getRating())
                    .note(r.getNote())
                    .build();
        }).toList();
    }

    @Override
    @Transactional
    public MonthlyRatingResponseDto saveRating(MonthlyRatingRequestDto request, String actorId) {
        EvaluationPeriod period = periodRepository.findById(request.getPeriodId())
                .orElseThrow(() -> new AppException(ErrorCode.PERIOD_NOT_FOUND));

        User user = userRepository.findById(request.getUserId())
                .or(() -> userRepository.findByPersonalId(request.getUserId()))
                .orElseThrow(() -> new AppException(ErrorCode.USER_NOT_FOUND, "Mã nhân sự [" + request.getUserId() + "] không tồn tại trong hệ thống IUH"));

        MonthlyRating rating = monthlyRatingRepository
                .findByUserIdAndPeriodIdAndMonthAndYear(user.getId(), period.getId(), request.getMonth(), request.getYear())
                .orElseGet(() -> MonthlyRating.builder()
                        .userId(user.getId())
                        .period(period)
                        .month(request.getMonth())
                        .year(request.getYear())
                        .createdBy(actorId)
                        .build());

        rating.setRating(request.getRating());
        rating.setNote(request.getNote());
        MonthlyRating saved = monthlyRatingRepository.save(rating);

        return MonthlyRatingResponseDto.builder()
                .id(saved.getId())
                .userId(saved.getUserId())
                .personalId(user.getPersonalId())
                .fullName(user.getFullName())
                .periodId(period.getId())
                .month(saved.getMonth())
                .year(saved.getYear())
                .rating(saved.getRating())
                .note(saved.getNote())
                .build();
    }
}
