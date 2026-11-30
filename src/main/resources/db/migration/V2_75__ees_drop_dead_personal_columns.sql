-- 2026-11-30 PHASE-18 bước A: hồ sơ cá nhân bỏ cột không còn nơi ghi / trùng lặp.
-- school_*: mục IV Nhà trường xếp loại (luồng thẩm định cấp Trường cũ đã bỏ) — luôn rỗng.
-- approved_at: đặt ngay lúc nộp (tự vào danh sách bình xét) — trùng submitted_at.
-- return_reason: hồ sơ cá nhân không còn bị trả về (AUTO_APPROVE).
-- is_party_member: đã bỏ chi bộ; hiển thị "Đảng viên" lấy từ users.is_party_member.
ALTER TABLE ees_personal_evaluations DROP COLUMN IF EXISTS school_rating;
ALTER TABLE ees_personal_evaluations DROP COLUMN IF EXISTS school_comment;
ALTER TABLE ees_personal_evaluations DROP COLUMN IF EXISTS school_rating_note;
ALTER TABLE ees_personal_evaluations DROP COLUMN IF EXISTS approved_at;
ALTER TABLE ees_personal_evaluations DROP COLUMN IF EXISTS return_reason;
ALTER TABLE ees_personal_evaluations DROP COLUMN IF EXISTS is_party_member;
