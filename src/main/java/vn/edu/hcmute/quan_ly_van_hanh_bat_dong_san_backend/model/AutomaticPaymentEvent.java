package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model;

import jakarta.persistence.*;
import lombok.Getter;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "automatic_payment_events")
@Getter
public class AutomaticPaymentEvent {
    public enum Decision { ELIGIBLE_FOR_RECONCILIATION, MANUAL_REVIEW, ALREADY_HANDLED }

    @Id private UUID id;
    @Column(nullable = false) private UUID connectionId;
    @Column(nullable = false) private UUID sourceId;
    @Column(nullable = false, length = 40) private String provider;
    @Column(nullable = false, length = 10) private String mode;
    @Column(nullable = false, length = 100) private String eventId;
    private Instant occurredAt;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30) private Decision decision;

    protected AutomaticPaymentEvent() {}

    public AutomaticPaymentEvent(AutomaticPaymentConnection connection, String eventId, Instant occurredAt, Decision decision) {
        id = UUID.randomUUID();
        connectionId = connection.getId();
        sourceId = connection.getSourceId();
        provider = connection.getProvider();
        mode = connection.getMode();
        this.eventId = eventId;
        this.occurredAt = occurredAt;
        this.decision = decision;
    }
}
