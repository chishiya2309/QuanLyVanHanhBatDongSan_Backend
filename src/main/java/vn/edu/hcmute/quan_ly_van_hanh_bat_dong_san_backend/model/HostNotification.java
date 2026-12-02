package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

@Entity
@Table(name = "host_notifications")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class HostNotification {

    public static final String TYPE_AUTO_DRAFT_SUMMARY = "AUTO_DRAFT_SUMMARY";
    public static final String TYPE_PAYMENT_PROOF_SUBMITTED = "PAYMENT_PROOF_SUBMITTED";

    @Id
    @Column(nullable = false, updatable = false)
    private UUID id;

    @Column(name = "host_id", nullable = false, updatable = false)
    private UUID hostId;

    @Column(name = "type", nullable = false, length = 50, updatable = false)
    private String type;

    @Column(name = "title", nullable = false, length = 200, updatable = false)
    private String title;

    @Column(name = "body", nullable = false, columnDefinition = "text", updatable = false)
    private String body;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "metadata", nullable = false, updatable = false)
    private Map<String, Object> metadata = new LinkedHashMap<>();

    @Column(name = "summary_hash", length = 64, updatable = false)
    private String summaryHash;

    @Column(name = "run_date", nullable = false, updatable = false)
    private LocalDate runDate;

    @Column(name = "is_read", nullable = false)
    private boolean read;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    public static HostNotification autoDraftSummary(
            UUID hostId,
            LocalDate runDate,
            String title,
            String body,
            Map<String, Object> metadata,
            String summaryHash,
            Instant now
    ) {
        HostNotification notification = new HostNotification();
        notification.id = UUID.randomUUID();
        notification.hostId = hostId;
        notification.type = TYPE_AUTO_DRAFT_SUMMARY;
        notification.title = title;
        notification.body = body;
        notification.metadata = metadata == null ? Map.of() : new LinkedHashMap<>(metadata);
        notification.summaryHash = summaryHash;
        notification.runDate = runDate;
        notification.read = false;
        notification.createdAt = now;
        return notification;
    }

    public static HostNotification paymentProofSubmitted(
            UUID hostId,
            LocalDate runDate,
            String title,
            String body,
            Map<String, Object> metadata,
            Instant now
    ) {
        HostNotification notification = new HostNotification();
        notification.id = UUID.randomUUID();
        notification.hostId = hostId;
        notification.type = TYPE_PAYMENT_PROOF_SUBMITTED;
        notification.title = title;
        notification.body = body;
        notification.metadata = metadata == null ? Map.of() : new LinkedHashMap<>(metadata);
        notification.summaryHash = null;
        notification.runDate = runDate;
        notification.read = false;
        notification.createdAt = now;
        return notification;
    }
}
