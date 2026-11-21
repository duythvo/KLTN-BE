package fit.iuh.evaluation.dto;

import java.util.Date;

/** Một dòng lịch sử xử lý hồ sơ (hiện trên trang kê khai và hộp thoại xem hồ sơ của đơn vị). */
public record EvaluationActionLogDto(String action, String actorPersonalId, String actorName, String note, Date createdAt) {
}
