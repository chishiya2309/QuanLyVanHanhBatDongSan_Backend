package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model;

import jakarta.persistence.*;
import lombok.Getter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.io.Serializable;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "invoice_issuance_requests")
@IdClass(InvoiceIssuanceRequest.IdKey.class)
@Getter
public class InvoiceIssuanceRequest {
    public enum Status { PROCESSING, COMPLETED }

    public record IdKey(UUID hostId, String requestKey) implements Serializable {
        public IdKey() { this(null, null); }
    }

    @Id
    @Column(name = "host_id", nullable = false)
    private UUID hostId;

    @Id
    @Column(name = "request_key", nullable = false, length = 128)
    private String requestKey;

    @Column(name = "invoice_id", nullable = false)
    private UUID invoiceId;

    @Column(name = "request_hash", nullable = false, length = 64)
    private String requestHash;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private Status status;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "response_payload")
    private String responsePayload;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected InvoiceIssuanceRequest() {}

    public void markCompleted(String responsePayload, Instant now) {
        this.status = Status.COMPLETED;
        this.responsePayload = responsePayload;
        this.updatedAt = now;
    }
}
