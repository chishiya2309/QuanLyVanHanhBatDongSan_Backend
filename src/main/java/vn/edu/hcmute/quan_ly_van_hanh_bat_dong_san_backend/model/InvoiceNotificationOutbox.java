package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model;

import jakarta.persistence.*;
import lombok.Getter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

@Entity
@Table(name = "invoice_notification_outbox")
@Getter
public class InvoiceNotificationOutbox {
    public enum Status { PENDING, PROCESSING, SUCCEEDED, PARTIAL_FAILED, FAILED, NO_CHANNEL }
    public enum ChannelStatus { PENDING, SUCCEEDED, FAILED, UNAVAILABLE }

    @Id
    @Column(nullable = false, updatable = false)
    private UUID id;

    @Column(name = "event_key", nullable = false, unique = true, length = 128)
    private String eventKey;

    @Column(name = "invoice_id", nullable = false)
    private UUID invoiceId;

    @Column(name = "host_id", nullable = false)
    private UUID hostId;

    @Column(name = "customer_id", nullable = false)
    private UUID customerId;

    @Column(name = "event_type", nullable = false, length = 40)
    private String eventType;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "payload", nullable = false)
    private Map<String, Object> payload;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private Status status;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "channel_states", nullable = false)
    private Map<String, String> channelStates;

    @Column(name = "attempt_count", nullable = false)
    private int attemptCount;

    @Column(name = "max_attempts", nullable = false)
    private int maxAttempts;

    @Column(name = "next_retry_at", nullable = false)
    private Instant nextRetryAt;

    @Column(name = "lease_until")
    private Instant leaseUntil;

    @Column(name = "last_error")
    private String lastError;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected InvoiceNotificationOutbox() {}

    public static InvoiceNotificationOutbox newInvoice(UUID invoiceId, UUID hostId, UUID customerId,
                                                       Map<String, Object> payload, Instant now) {
        var outbox = new InvoiceNotificationOutbox();
        outbox.id = UUID.randomUUID();
        outbox.eventKey = "NEW_INVOICE:" + invoiceId;
        outbox.invoiceId = invoiceId;
        outbox.hostId = hostId;
        outbox.customerId = customerId;
        outbox.eventType = "NEW_INVOICE";
        outbox.payload = payload == null ? Map.of() : new LinkedHashMap<>(payload);
        outbox.status = Status.PENDING;
        outbox.channelStates = new LinkedHashMap<>();
        outbox.attemptCount = 0;
        outbox.maxAttempts = 5;
        outbox.nextRetryAt = now;
        outbox.createdAt = now;
        outbox.updatedAt = now;
        return outbox;
    }

    public void markAttemptOutcome(Status nextStatus, Map<String, String> updatedChannels, int nextAttemptCount,
                                   Instant nextRetryAt, String lastError, Instant now) {
        this.status = nextStatus;
        this.channelStates = updatedChannels == null ? new LinkedHashMap<>() : new LinkedHashMap<>(updatedChannels);
        this.attemptCount = nextAttemptCount;
        this.nextRetryAt = nextRetryAt != null ? nextRetryAt : now;
        this.leaseUntil = null;
        this.lastError = (lastError != null && lastError.length() > 255)
            ? lastError.substring(0, 255)
            : lastError;
        this.updatedAt = now;
    }

    public void markClaimed(Instant leaseUntil, Instant now) {
        this.status = Status.PROCESSING;
        this.leaseUntil = leaseUntil;
        this.updatedAt = now;
    }

    public void resetForManualResend(Map<String, Object> refreshedPayload, Instant now) {
        if (refreshedPayload != null && !refreshedPayload.isEmpty()) {
            this.payload = new LinkedHashMap<>(refreshedPayload);
        }
        this.status = Status.PENDING;
        this.channelStates = new LinkedHashMap<>();
        this.attemptCount = 0;
        this.nextRetryAt = now;
        this.leaseUntil = null;
        this.lastError = null;
        this.updatedAt = now;
    }
}
