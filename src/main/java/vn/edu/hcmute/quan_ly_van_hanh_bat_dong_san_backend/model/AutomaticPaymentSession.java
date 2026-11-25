package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model;

import jakarta.persistence.*;
import lombok.Getter;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "automatic_payment_sessions")
@Getter
public class AutomaticPaymentSession {
    public enum State { STARTING, OPEN, VERIFYING, COMPLETED, CANCEL_REQUESTED, CLEANUP_PENDING, CLOSED }

    @Id private UUID id;
    @Column(nullable = false) private UUID sourceId;
    @Column(nullable = false) private UUID hostId;
    @Column(nullable = false) private long sourceVersion;
    @Column(nullable = false, length = 40) private String provider;
    @Column(nullable = false, length = 10) private String mode;
    @Column(nullable = false, length = 64) private String codeHash;
    @Column(nullable = false) private Instant expiresAt;
    private UUID bankhubCompanyXid;
    @Column(unique = true) private UUID bankhubTokenXid;
    @Column(length = 40) private String bankhubPurpose;
    @Column(length = 30) private String bankhubAccountType;
    private UUID bankhubAccountXid;
    private UUID bankhubAuthSessionId;
    private UUID bankhubActorId;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 24) private State state;

    protected AutomaticPaymentSession() {}

    public AutomaticPaymentSession(UUID id, FundingSource source, UUID hostId, String provider,
                                   String mode, String codeHash, Instant expiresAt) {
        this.id = id;
        sourceId = source.getId();
        this.hostId = hostId;
        sourceVersion = source.getVersion();
        this.provider = provider;
        this.mode = mode;
        this.codeHash = codeHash;
        this.expiresAt = expiresAt;
        state = State.STARTING;
    }

    public void transition(State state) {
        this.state = state;
    }

    public void bankHubRequest(UUID company, String purpose, String accountType, UUID account, UUID authSession, UUID actor) {
        bankhubCompanyXid = company;
        bankhubPurpose = purpose;
        bankhubAccountType = accountType;
        bankhubAccountXid = account;
        bankhubAuthSessionId = authSession;
        bankhubActorId = actor;
    }

    public void bankHubLink(UUID token, Instant expiry) {
        bankhubTokenXid = token;
        expiresAt = expiry;
        if (state == State.STARTING) state = State.OPEN;
    }
}
