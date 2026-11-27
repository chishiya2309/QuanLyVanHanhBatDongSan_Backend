package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "security_audit_logs")
@Getter
public class SecurityAuditLog {
    @Id
    @Column(nullable = false, updatable = false)
    private UUID id;

    @Column(name = "actor_account_id")
    private UUID actorAccountId;

    @Column(name = "actor_role", nullable = false, length = 30)
    private String actorRole;

    @Column(name = "host_id")
    private UUID hostId;

    @Column(name = "customer_id")
    private UUID customerId;

    @Column(name = "resource_type", nullable = false, length = 50)
    private String resourceType;

    @Column(name = "resource_id")
    private UUID resourceId;

    @Column(name = "event_type", nullable = false, length = 60)
    private String eventType;

    @Column(name = "detail", nullable = false, length = 500)
    private String detail;

    @Column(name = "occurred_at", nullable = false, updatable = false)
    private Instant occurredAt;

    protected SecurityAuditLog() {}

    public static SecurityAuditLog create(UUID actorAccountId, String actorRole, UUID hostId,
                                          UUID customerId, String resourceType, UUID resourceId,
                                          String eventType, String detail, Instant occurredAt) {
        var log = new SecurityAuditLog();
        log.id = UUID.randomUUID();
        log.actorAccountId = actorAccountId;
        log.actorRole = actorRole;
        log.hostId = hostId;
        log.customerId = customerId;
        log.resourceType = resourceType;
        log.resourceId = resourceId;
        log.eventType = eventType;
        log.detail = detail != null && detail.length() > 500 ? detail.substring(0, 500) : detail;
        log.occurredAt = occurredAt;
        return log;
    }
}
