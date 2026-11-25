-- UC53: Invoice Export Audit Logs & Export Cache Index

create table if not exists document_export_audit_logs (
    id uuid primary key,
    actor_account_id uuid not null references accounts(id),
    actor_role varchar(20) not null,
    host_id uuid not null references hosts(id),
    customer_id uuid references customers(id),
    invoice_id uuid references invoices(id) on delete set null,
    exported_document_id uuid references exported_documents(id) on delete set null,
    template_version_id uuid references template_versions(id) on delete set null,
    action varchar(32) not null,
    format varchar(16) not null,
    detail varchar(500),
    created_at timestamptz not null default now()
);

create index if not exists ix_doc_export_audit_invoice
    on document_export_audit_logs (invoice_id, created_at desc);

create index if not exists ix_doc_export_audit_host
    on document_export_audit_logs (host_id, created_at desc);

create index if not exists ix_exported_docs_invoice_ver_fmt
    on exported_documents (invoice_id, template_version_id, format, generated_at desc)
    where invoice_id is not null;
