-- deploy_v6: biểu mẫu theo đợt — mỗi đợt ghim một phiên bản mẫu V3 cho từng chức năng (sửa mẫu ở thư viện tạo phiên bản
-- mới, đợt giữ phiên bản đã ghim). Không khoá ngoại tới form_template để xoá mẫu thư viện không làm hỏng migration.
CREATE TABLE IF NOT EXISTS ees_period_templates (
    id                  VARCHAR(36)  PRIMARY KEY,
    period_id           VARCHAR(36)  NOT NULL REFERENCES ees_evaluation_periods (id) ON DELETE CASCADE,
    form_code           VARCHAR(64)  NOT NULL,
    form_template_id    VARCHAR(255) NOT NULL,
    template_version_id VARCHAR(255) NOT NULL,
    created_at          TIMESTAMP    NOT NULL DEFAULT now(),
    CONSTRAINT uk_period_template_code UNIQUE (period_id, form_code)
);

-- Đối tượng của mẫu EES theo chức năng (mẫu tạo từ hộp thoại trước đây luôn lưu "Đơn vị/Khoa/Viện")
UPDATE form_template SET target_audience = CASE
        WHEN upper(template_type) IN ('EES:MAU_01', 'EES:MAU_02', 'EES:MAU_06_CSTDCS') THEN 'Viên chức / Người lao động'
        WHEN upper(template_type) = 'EES:MAU_03' THEN 'Chi bộ (Bí thư, chi ủy)'
        WHEN upper(template_type) IN ('EES:MAU_1_TO_TRINH', 'EES:MAU_2_BIEN_BAN', 'EES:MAU_4_TAP_THE_LDTT', 'EES:MAU_5_TAP_THE_LDXS', 'EES:MAU_07_DON_VI')
            THEN 'Đơn vị (Trưởng đơn vị, thư ký)'
        WHEN upper(template_type) IN ('EES:QD_KHEN_THUONG', 'EES:BIEN_BAN_HD_TRUONG') THEN 'Nhà trường (TC-HC, Hội đồng, Hiệu trưởng)'
        ELSE target_audience END
WHERE upper(template_type) LIKE 'EES:%'
  AND (target_audience IS NULL OR target_audience NOT IN ('Viên chức / Người lao động', 'Chi bộ (Bí thư, chi ủy)',
       'Đơn vị (Trưởng đơn vị, thư ký)', 'Nhà trường (TC-HC, Hội đồng, Hiệu trưởng)'));
