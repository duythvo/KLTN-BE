-- 2026-11-30 PHASE-17 bước 2: bỏ bảng / cột của các luồng đã ngừng (docs/PLAN-PHASE-17-TOI-UU-DB-EES.md).

-- Thẩm định cấp Trường kiểu cũ (PHASE-15), phiếu giấy, quyết định khen thưởng, CV bổ sung, thâm niên / khen thưởng cao
DROP TABLE IF EXISTS ees_council_reviews CASCADE;
DROP TABLE IF EXISTS ees_paper_ballot_results CASCADE;
DROP TABLE IF EXISTS ees_emulation_decisions CASCADE;
DROP TABLE IF EXISTS ees_personal_cvs CASCADE;
DROP TABLE IF EXISTS ees_historical_awards CASCADE;
DROP TABLE IF EXISTS ees_service_periods CASCADE;

-- Phiên bầu CSTĐCS của Hội đồng trường kiểu cũ (enum đã bỏ SCHOOL_CSTDCS / SCHOOL_CSTDCS_TIE)
DELETE FROM ees_ballots WHERE session_id IN (SELECT id FROM ees_vote_sessions WHERE kind IN ('SCHOOL_CSTDCS', 'SCHOOL_CSTDCS_TIE'));
DELETE FROM ees_vote_participations WHERE session_id IN (SELECT id FROM ees_vote_sessions WHERE kind IN ('SCHOOL_CSTDCS', 'SCHOOL_CSTDCS_TIE'));
DELETE FROM ees_vote_candidates WHERE session_id IN (SELECT id FROM ees_vote_sessions WHERE kind IN ('SCHOOL_CSTDCS', 'SCHOOL_CSTDCS_TIE'));
DELETE FROM ees_vote_sessions WHERE kind IN ('SCHOOL_CSTDCS', 'SCHOOL_CSTDCS_TIE');

-- Thư ký ký biên bản (bình xét online không còn thư ký), danh hiệu tập thể do Nhà trường chốt kiểu cũ
ALTER TABLE ees_emulation_dossiers DROP COLUMN IF EXISTS meeting_secretary_id;
ALTER TABLE ees_emulation_dossiers DROP COLUMN IF EXISTS minutes_sign_requested;
ALTER TABLE ees_emulation_dossiers DROP COLUMN IF EXISTS secretary_signature;
ALTER TABLE ees_emulation_dossiers DROP COLUMN IF EXISTS secretary_signed_at;
ALTER TABLE ees_emulation_dossiers DROP COLUMN IF EXISTS secretary_signed_fingerprint;
ALTER TABLE ees_emulation_dossiers DROP COLUMN IF EXISTS secretary_reject_reason;
ALTER TABLE ees_emulation_dossiers DROP COLUMN IF EXISTS school_collective_title;
ALTER TABLE ees_emulation_dossiers DROP COLUMN IF EXISTS school_collective_note;

-- "Nhà trường đã xem hồ sơ" của thẩm định cấp Trường kiểu cũ
ALTER TABLE ees_personal_evaluations DROP COLUMN IF EXISTS school_reviewed;
