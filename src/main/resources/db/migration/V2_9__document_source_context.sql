ALTER TABLE generated_documents ADD COLUMN IF NOT EXISTS source_context_json JSONB;
CREATE INDEX IF NOT EXISTS idx_document_innovation_template_latest
    ON generated_documents (innovation_id, form_template_id, created_at DESC, generated_document_id DESC);
