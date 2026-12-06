package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model;

import jakarta.persistence.*;
import lombok.Getter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Entity
@Table(name = "invoice_dispatch_logs")
@Getter
public class InvoiceDispatchLog {
    public enum Status { PENDING, PROCESSING, SUCCEEDED, PARTIAL_FAILED, FAILED }
    public enum ChannelStatus { PENDING, SUCCEEDED, FAILED, SKIPPED }

    @Id
    @Column(nullable = false, updatable = false)
    private UUID id;

    @Column(name = "invoice_id", nullable = false)
    private UUID invoiceId;

    @Column(name = "host_id", nullable = false)
    private UUID hostId;

    @Column(name = "customer_id", nullable = false)
    private UUID customerId;

    @Column(name = "sent_by", nullable = false)
    private UUID sentBy;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "selected_channels", nullable = false)
    private List<String> selectedChannels;

    @Column(name = "custom_message", length = 500)
    private String customMessage;

    @Column(name = "paid_resend", nullable = false)
    private boolean paidResend;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "payload", nullable = false)
    private Map<String, Object> payload;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private Status status;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "channel_states", nullable = false)
    private Map<String, String> channelStates;

    @Column(name = "notification_id")
    private UUID notificationId;

    @Column(name = "attempt_count", nullable = false)
    private int attemptCount;

    @Column(name = "max_attempts", nullable = false)
    private int maxAttempts;

    @Column(name = "next_retry_at", nullable = false)
    private Instant nextRetryAt;

    @Column(name = "lease_until")
    private Instant leaseUntil;

    @Column(name = "last_error", length = 500)
    private String lastError;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected InvoiceDispatchLog() {}

    public static InvoiceDispatchLog create(UUID invoiceId,
                                            UUID hostId,
                                            UUID customerId,
                                            UUID sentBy,
                                            List<String> selectedChannels,
                                            String customMessage,
                                            boolean paidResend,
                                            Map<String, Object> payload,
                                            int maxAttempts,
                                            Instant now) {
        var log = new InvoiceDispatchLog();
        log.id = UUID.randomUUID();
        log.invoiceId = invoiceId;
        log.hostId = hostId;
        log.customerId = customerId;
        log.sentBy = sentBy;
        log.selectedChannels = selectedChannels == null ? List.of() : new ArrayList<>(selectedChannels);
        log.customMessage = customMessage;
        log.paidResend = paidResend;
        log.payload = payload == null ? new LinkedHashMap<>() : new LinkedHashMap<>(payload);
        log.status = Status.PENDING;
        log.channelStates = new LinkedHashMap<>();
        for (String channel : log.selectedChannels) {
            log.channelStates.put(channel, ChannelStatus.PENDING.name());
        }
        log.attemptCount = 0;
        log.maxAttempts = Math.max(1, maxAttempts);
        log.nextRetryAt = now;
        log.createdAt = now;
        log.updatedAt = now;
        return log;
    }

    public void markClaimed(Instant leaseUntil, Instant now) {
        this.status = Status.PROCESSING;
        this.leaseUntil = leaseUntil;
        this.updatedAt = now;
    }

    public void linkNotification(UUID notificationId) {
        this.notificationId = notificationId;
    }

    public void markAttemptOutcome(Status nextStatus,
                                   Map<String, String> updatedChannels,
                                   int nextAttemptCount,
                                   Instant nextRetryAt,
                                   String lastError,
                                   Instant now) {
        this.status = nextStatus;
        this.channelStates = updatedChannels == null ? new LinkedHashMap<>() : new LinkedHashMap<>(updatedChannels);
        this.attemptCount = nextAttemptCount;
        this.nextRetryAt = nextRetryAt != null ? nextRetryAt : now;
        this.leaseUntil = null;
        this.lastError = (lastError != null && lastError.length() > 500)
                ? lastError.substring(0, 500)
                : lastError;
        this.updatedAt = now;
    }
}
