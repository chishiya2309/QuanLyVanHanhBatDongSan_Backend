package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "invoice_payment_links")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class InvoicePaymentLink {

    @Id
    @Column(nullable = false, updatable = false)
    private UUID id;

    @Column(name = "invoice_id", nullable = false, updatable = false)
    private UUID invoiceId;

    @Column(name = "host_id", nullable = false, updatable = false)
    private UUID hostId;

    @Column(name = "token_hash", nullable = false, unique = true, length = 64, updatable = false)
    private String tokenHash;

    @Column(name = "expires_at", nullable = false, updatable = false)
    private Instant expiresAt;

    @Column(name = "revoked", nullable = false)
    private boolean revoked;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    public static InvoicePaymentLink create(UUID invoiceId, UUID hostId, String tokenHash, Instant expiresAt, Instant now) {
        InvoicePaymentLink link = new InvoicePaymentLink();
        link.id = UUID.randomUUID();
        link.invoiceId = invoiceId;
        link.hostId = hostId;
        link.tokenHash = tokenHash;
        link.expiresAt = expiresAt;
        link.revoked = false;
        link.createdAt = now;
        return link;
    }

    public boolean isUsable(Instant now) {
        return !revoked && expiresAt != null && expiresAt.isAfter(now);
    }

    public void revoke() {
        this.revoked = true;
    }
}
