-- 2026-12-15: Mẫu 2 dựng lại trên fe2 / máy chủ đặt tên ô ký đơn vị là chu_ky_don_vi (V2_93 chỉ đánh dấu xac_nhan_cua_don).
-- Đánh dấu cả hai tên: ô do trưởng đơn vị (QTV khoa) ký ở bước 2, tác giả không điền.
UPDATE template_version v
SET fields_v2_json = (
    SELECT jsonb_agg(CASE WHEN e->>'name' IN ('chu_ky_don_vi', 'xac_nhan_cua_don') AND e->>'type' = 'signature'
                          THEN e || '{"fillStep":2,"signer":{"kind":"UNIT_ROLE","role":"QUAN_TRI_VIEN_KHOA","step":2}}'::jsonb
                          ELSE e END ORDER BY t.ord)
    FROM jsonb_array_elements(v.fields_v2_json) WITH ORDINALITY AS t(e, ord))
WHERE jsonb_typeof(v.fields_v2_json) = 'array'
  AND (v.fields_v2_json @> '[{"name":"chu_ky_don_vi","type":"signature"}]'
       OR v.fields_v2_json @> '[{"name":"xac_nhan_cua_don","type":"signature"}]')
  AND v.form_template_id IN (SELECT formt_template_id FROM form_template WHERE template_type = 'MAU_2');
