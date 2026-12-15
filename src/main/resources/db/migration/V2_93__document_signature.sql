-- 2026-12-15: trưởng đơn vị (QTV khoa) ký xác nhận Mẫu 2 hàng loạt sau khi Khoa duyệt. Mỗi dòng = một lần ký (lịch sử).
CREATE TABLE IF NOT EXISTS document_signature (
    id                    VARCHAR(36) PRIMARY KEY,
    generated_document_id VARCHAR(255) NOT NULL REFERENCES generated_documents(generated_document_id) ON DELETE CASCADE,
    innovation_id         VARCHAR(255) NOT NULL REFERENCES innovations(id) ON DELETE CASCADE,
    field_name            VARCHAR(255) NOT NULL,
    signer_user_id        VARCHAR(255),
    signer_name           VARCHAR(255),
    method                VARCHAR(20)  NOT NULL,
    signed_at             TIMESTAMP    NOT NULL DEFAULT now()
);
CREATE UNIQUE INDEX IF NOT EXISTS uq_document_signature_field ON document_signature (generated_document_id, field_name);
CREATE INDEX IF NOT EXISTS ix_document_signature_innovation ON document_signature (innovation_id);

-- Ô "Xác nhận của đơn vị" của Mẫu 2 do trưởng đơn vị ký (bước 2), tác giả không điền.
UPDATE template_version v
SET fields_v2_json = (
    SELECT jsonb_agg(CASE WHEN e->>'name' = 'xac_nhan_cua_don' AND e->>'type' = 'signature'
                          THEN e || '{"fillStep":2,"signer":{"kind":"UNIT_ROLE","role":"QUAN_TRI_VIEN_KHOA","step":2}}'::jsonb
                          ELSE e END ORDER BY t.ord)
    FROM jsonb_array_elements(v.fields_v2_json) WITH ORDINALITY AS t(e, ord))
WHERE jsonb_typeof(v.fields_v2_json) = 'array'
  AND v.fields_v2_json @> '[{"name":"xac_nhan_cua_don","type":"signature"}]'
  AND v.form_template_id IN (SELECT formt_template_id FROM form_template WHERE template_type = 'MAU_2');
