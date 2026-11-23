-- Đợt sáng kiến đang hoạt động mà mẫu (đã cấu hình xong) vẫn ở trạng thái nháp → kích hoạt mẫu,
-- để giảng viên tạo sáng kiến được ngay. Từ nay việc này làm tự động khi kích hoạt đợt / lấy mẫu vào đợt.
UPDATE form_template ft
SET status = 'ACTIVE'
FROM innovation_rounds r
WHERE ft.innovation_round_id = r.id
  AND r.innovation_round_status = 'ACTIVE'
  AND ft.status = 'DRAFT'
  AND EXISTS (
      SELECT 1 FROM template_version v
      WHERE v.form_template_id = ft.formt_template_id
        AND v.version_number = (SELECT max(v2.version_number) FROM template_version v2 WHERE v2.form_template_id = ft.formt_template_id)
        AND v.engine_version = 'v3'
        AND v.fields_v2_json IS NOT NULL
        AND v.fields_v2_json NOT IN ('[]'::jsonb, '{}'::jsonb, 'null'::jsonb)
  );
