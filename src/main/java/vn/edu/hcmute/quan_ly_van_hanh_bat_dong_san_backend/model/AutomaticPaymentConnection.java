package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model;

import jakarta.persistence.*;
import lombok.Getter;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "automatic_payment_connections")
@Getter
public class AutomaticPaymentConnection {
    public enum State { HEALTHY, DEGRADED, RELINK_REQUIRED, REVOCATION_PENDING, CLOSED }

    @Id private UUID id;
    @Column(nullable = false) private UUID sourceId;
    @Column(nullable = false, unique = true) private UUID setupSessionId;
    @Column(nullable = false, length = 40) private String provider;
    @Column(nullable = false, length = 10) private String mode;
    @Column(nullable = false, length = 100) private String externalId;
    @Column(nullable = false) private Instant connectedAt;
    private Instant checkedAt;
    private Instant endedAt;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 24) private State state;
    @Column(nullable = false) private boolean enabled;
    @Column(length = 32) private String bankhubOutcome;
    @Version private long version;

    protected AutomaticPaymentConnection() {}

    public AutomaticPaymentConnection(AutomaticPaymentSession session, String externalId, boolean enabled, Instant now) {
        id = UUID.randomUUID();
        sourceId = session.getSourceId();
        setupSessionId = session.getId();
        provider = session.getProvider();
        mode = session.getMode();
        this.externalId = externalId;
        this.enabled = enabled;
        connectedAt = now;
        checkedAt = now;
        state = State.HEALTHY;
    }

    public void checked(boolean healthy, Instant now) {
        checkedAt = now;
        state = healthy ? State.HEALTHY : State.DEGRADED;
    }

    public void changeEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public void sourceChanged(boolean bankChanged) {
        if (state != State.REVOCATION_PENDING && state != State.RELINK_REQUIRED) {
            state = bankChanged ? State.RELINK_REQUIRED : State.DEGRADED;
        }
    }

    public void requestRevocation() {
        state = State.REVOCATION_PENDING;
        enabled = false;
    }

    public void close(Instant now) {
        endedAt = now;
        state = State.CLOSED;
        enabled = false;
    }

    public void bankHubUnlinked(String outcome, Instant now) {
        close(now);
        bankhubOutcome = outcome;
    }
}
