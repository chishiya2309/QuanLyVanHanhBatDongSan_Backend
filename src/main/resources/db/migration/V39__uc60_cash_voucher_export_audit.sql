-- UC60: Cash Voucher Export Audit Logs & Export Cache Index

alter table document_export_audit_logs
    add column if not exists entry_id uuid references cash_entries(id) on delete set null;

create index if not exists ix_doc_export_audit_entry
    on document_export_audit_logs (entry_id, created_at desc)
    where entry_id is not null;

create index if not exists ix_exported_docs_entry_ver_fmt
    on exported_documents (entry_id, template_version_id, format, generated_at desc)
    where entry_id is not null;
