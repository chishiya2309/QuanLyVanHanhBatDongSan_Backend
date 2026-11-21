-- V22: Document Templates, Versions and Exported Documents (UC77, UC78, UC79)

CREATE TABLE IF NOT EXISTS document_templates (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    host_id UUID NOT NULL REFERENCES hosts(id) ON DELETE CASCADE,
    name VARCHAR(100) NOT NULL,
    type VARCHAR(30) NOT NULL,
    description TEXT,
    is_default BOOLEAN NOT NULL DEFAULT FALSE,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE UNIQUE INDEX IF NOT EXISTS uq_document_template_host_type_default
    ON document_templates(host_id, type)
    WHERE is_default = TRUE AND active = TRUE;

CREATE INDEX IF NOT EXISTS idx_document_template_host_type
    ON document_templates(host_id, type);

CREATE TABLE IF NOT EXISTS template_versions (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    template_id UUID NOT NULL REFERENCES document_templates(id) ON DELETE CASCADE,
    version_no INT NOT NULL,
    file_url VARCHAR(500) NOT NULL,
    file_key VARCHAR(255) NOT NULL,
    file_name VARCHAR(255) NOT NULL,
    file_size BIGINT NOT NULL,
    file_type VARCHAR(20) NOT NULL, -- DOCX, PDF
    change_note TEXT,
    detected_variables JSONB NOT NULL DEFAULT '[]',
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE UNIQUE INDEX IF NOT EXISTS uq_template_versions_template_no
    ON template_versions(template_id, version_no);

CREATE INDEX IF NOT EXISTS idx_template_versions_template_id
    ON template_versions(template_id);

CREATE TABLE IF NOT EXISTS exported_documents (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    host_id UUID NOT NULL REFERENCES hosts(id) ON DELETE CASCADE,
    template_version_id UUID NOT NULL REFERENCES template_versions(id) ON DELETE RESTRICT,
    contract_id UUID REFERENCES contracts(id) ON DELETE SET NULL,
    handover_id UUID REFERENCES handover_reports(id) ON DELETE SET NULL,
    invoice_id UUID,
    entry_id UUID,
    file_url VARCHAR(500) NOT NULL,
    file_key VARCHAR(255) NOT NULL,
    file_name VARCHAR(255) NOT NULL,
    format VARCHAR(10) NOT NULL, -- PDF, DOCX
    file_size BIGINT NOT NULL,
    data_snapshot JSONB NOT NULL DEFAULT '{}',
    generated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_exported_document_xor_source CHECK (
        (CASE WHEN contract_id IS NOT NULL THEN 1 ELSE 0 END +
         CASE WHEN handover_id IS NOT NULL THEN 1 ELSE 0 END +
         CASE WHEN invoice_id IS NOT NULL THEN 1 ELSE 0 END +
         CASE WHEN entry_id IS NOT NULL THEN 1 ELSE 0 END) = 1
    )
);

CREATE INDEX IF NOT EXISTS idx_exported_documents_contract ON exported_documents(contract_id);
CREATE INDEX IF NOT EXISTS idx_exported_documents_handover ON exported_documents(handover_id);
CREATE INDEX IF NOT EXISTS idx_exported_documents_template_version ON exported_documents(template_version_id);
