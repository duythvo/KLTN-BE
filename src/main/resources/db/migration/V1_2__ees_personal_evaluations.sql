-- =========================================================================================
-- FLYWAY MIGRATION: V1_2__ees_personal_evaluations.sql
-- GIAI ĐOẠN 2: MODULE 1 - KÊ KHAI & ĐÁNH GIÁ CÁ NHÂN (MẪU 02, MẪU 06, MẪU 09, MẪU 10)
-- BẢO VỆ DỮ LIỆU CÁ NHÂN NHẠY CẢM TUÂN THỦ NGHỊ ĐỊNH 13/2023/NĐ-CP
-- =========================================================================================

-- 1. BẢNG HỒ SƠ TỰ ĐÁNH GIÁ CÁ NHÂN (Personal Evaluation Dossier)
CREATE TABLE IF NOT EXISTS ees_personal_evaluations (
    id VARCHAR(36) PRIMARY KEY,
    period_id VARCHAR(36) NOT NULL,
    user_id VARCHAR(36) NOT NULL,
    form_type VARCHAR(30) NOT NULL, -- MAU_02_VIEN_CHUC, MAU_06_NGUOI_LAO_DONG
    status VARCHAR(30) NOT NULL DEFAULT 'DRAFT', -- DRAFT, SUBMITTED, PARTY_REVIEWED, UNIT_REVIEWED, FINAL_APPROVED, RETURNED
    self_rating VARCHAR(50) NOT NULL, -- HOAN_THANH_XUAT_SAC_NHIEM_VU, HOAN_THANH_TOT_NHIEM_VU, HOAN_THANH_NHIEM_VU, KHONG_HOAN_THANH_NHIEM_VU
    registered_titles_json JSONB, -- Mảng danh hiệu đăng ký: ["TITLE_LDTT_CN", "TITLE_CSTDCS"]
    strengths TEXT, -- Ưu điểm, kết quả công tác nổi bật
    weaknesses TEXT, -- Hạn chế, khuyết điểm
    remedies TEXT, -- Phương hướng biện pháp khắc phục
    criteria_scores_json JSONB, -- Điểm hoặc đánh giá chi tiết các tiêu chí I, II, III
    is_proxy BOOLEAN DEFAULT FALSE, -- Cờ nộp hộ (Thư ký nộp hộ cán bộ không dùng máy tính)
    proxy_user_id VARCHAR(36), -- Mã người nộp hộ
    proxy_signature_scan_url VARCHAR(500), -- Bản scan chữ ký xác nhận của cán bộ
    is_manager BOOLEAN DEFAULT FALSE, -- Cán bộ giữ chức vụ lãnh đạo/quản lý
    is_party_member BOOLEAN DEFAULT FALSE, -- Là Đảng viên
    party_cell_id VARCHAR(36), -- Chi bộ trực thuộc
    return_reason TEXT, -- Lý do bị đơn vị hoặc chi bộ trả về chỉnh sửa
    submitted_at TIMESTAMP,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    created_by VARCHAR(100),
    updated_by VARCHAR(100),
    CONSTRAINT fk_eval_period FOREIGN KEY (period_id) REFERENCES ees_evaluation_periods(id) ON DELETE CASCADE,
    CONSTRAINT fk_eval_user FOREIGN KEY (user_id) REFERENCES users(user_id) ON DELETE CASCADE,
    CONSTRAINT fk_eval_proxy_user FOREIGN KEY (proxy_user_id) REFERENCES users(user_id) ON DELETE SET NULL,
    CONSTRAINT fk_eval_party_cell FOREIGN KEY (party_cell_id) REFERENCES ees_party_cells(id) ON DELETE SET NULL,
    CONSTRAINT uk_personal_eval_period_user UNIQUE (period_id, user_id)
);

CREATE INDEX IF NOT EXISTS idx_personal_eval_period_status ON ees_personal_evaluations(period_id, status);
CREATE INDEX IF NOT EXISTS idx_personal_eval_user ON ees_personal_evaluations(user_id);
CREATE INDEX IF NOT EXISTS idx_personal_eval_party_cell ON ees_personal_evaluations(party_cell_id, status);

-- 2. BẢNG Ý KIẾN NHẬN XÉT CỦA CẤP ỦY CHI BỘ (Party Cell Review - Áp dụng cho Cán bộ Quản lý là Đảng viên)
CREATE TABLE IF NOT EXISTS ees_party_cell_reviews (
    id VARCHAR(36) PRIMARY KEY,
    evaluation_id VARCHAR(36) NOT NULL,
    party_cell_id VARCHAR(36) NOT NULL,
    reviewer_id VARCHAR(36) NOT NULL, -- Bí thư hoặc Chi ủy viên nhận xét
    political_moral_assessment TEXT NOT NULL, -- Về tư tưởng chính trị, đạo đức, lối sống, tác phong
    leadership_assessment TEXT NOT NULL, -- Về năng lực lãnh đạo, quản lý, tinh thần trách nhiệm
    suggested_rating VARCHAR(50) NOT NULL, -- Mức đề xuất: HOAN_THANH_XUAT_SAC_NHIEM_VU, HOAN_THANH_TOT_NHIEM_VU...
    reviewed_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_party_review_evaluation FOREIGN KEY (evaluation_id) REFERENCES ees_personal_evaluations(id) ON DELETE CASCADE,
    CONSTRAINT fk_party_review_party_cell FOREIGN KEY (party_cell_id) REFERENCES ees_party_cells(id) ON DELETE CASCADE,
    CONSTRAINT fk_party_review_reviewer FOREIGN KEY (reviewer_id) REFERENCES users(user_id) ON DELETE CASCADE,
    CONSTRAINT uk_party_review_evaluation UNIQUE (evaluation_id)
);

-- 3. BẢNG PHIẾU BỔ SUNG LÝ LỊCH (Personal CV - Mẫu 09 & 10) - MÃ HÓA AES-256 TUÂN THỦ NĐ 13/2023
CREATE TABLE IF NOT EXISTS ees_personal_cvs (
    id VARCHAR(36) PRIMARY KEY,
    evaluation_id VARCHAR(36) NOT NULL,
    user_id VARCHAR(36) NOT NULL,
    academic_year VARCHAR(50) NOT NULL,
    cv_type VARCHAR(30) NOT NULL, -- MAU_09_VIEN_CHUC, MAU_10_NGUOI_LAO_DONG
    current_position VARCHAR(255),
    current_academic_rank VARCHAR(100),
    current_degree VARCHAR(100),
    salary_grade_encrypted VARCHAR(500), -- Ngạch, bậc lương, hệ số (Mã hóa AES-256)
    family_circumstance_encrypted TEXT, -- Quan hệ gia đình, thân nhân phát sinh (Mã hóa AES-256)
    health_status_encrypted VARCHAR(500), -- Tình trạng sức khỏe (Mã hóa AES-256)
    assets_and_income_encrypted TEXT, -- Kê khai tài sản, biến động thu nhập (Mã hóa AES-256)
    foreign_relations_encrypted TEXT, -- Tham gia tổ chức nước ngoài, xuất ngoại (Mã hóa AES-256)
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_personal_cv_evaluation FOREIGN KEY (evaluation_id) REFERENCES ees_personal_evaluations(id) ON DELETE CASCADE,
    CONSTRAINT fk_personal_cv_user FOREIGN KEY (user_id) REFERENCES users(user_id) ON DELETE CASCADE,
    CONSTRAINT uk_personal_cv_evaluation UNIQUE (evaluation_id)
);

CREATE INDEX IF NOT EXISTS idx_personal_cv_user ON ees_personal_cvs(user_id);

