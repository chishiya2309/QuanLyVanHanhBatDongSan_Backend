package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "document_export_audit_logs")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class DocumentExportAuditLog {

    @Id
    private UUID id;

    @Column(name = "actor_account_id", nullable = false)
    private UUID actorAccountId;

    @Column(name = "actor_role", nullable = false, length = 20)
    private String actorRole;

    @Column(name = "host_id", nullable = false)
    private UUID hostId;

    @Column(name = "customer_id")
    private UUID customerId;

    @Column(name = "invoice_id")
    private UUID invoiceId;

    @Column(name = "entry_id")
    private UUID entryId;

    @Column(name = "exported_document_id")
    private UUID exportedDocumentId;

    @Column(name = "template_version_id")
    private UUID templateVersionId;

    @Column(name = "action", nullable = false, length = 32)
    private String action;

    @Column(name = "format", nullable = false, length = 16)
    private String format;

    @Column(name = "detail", length = 500)
    private String detail;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;
}
