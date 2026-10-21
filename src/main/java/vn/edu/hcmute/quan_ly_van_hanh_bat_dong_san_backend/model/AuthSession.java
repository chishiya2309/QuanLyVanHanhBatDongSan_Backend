package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "auth_sessions")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class AuthSession {
    public static final Duration IDLE_TIMEOUT = Duration.ofDays(7);
    public static final Duration ABSOLUTE_TIMEOUT = Duration.ofDays(30);

    @Id private UUID id = UUID.randomUUID();
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "account_id", nullable = false, updatable = false)
    @JsonIgnore private Account account;
    @Column(name = "token_hash", nullable = false, unique = true, length = 64)
    @JsonIgnore private String tokenHash;
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;
    @Column(name = "last_activity_at", nullable = false)
    private Instant lastActivityAt;
    @Column(name = "absolute_expires_at", nullable = false, updatable = false)
    private Instant absoluteExpiresAt;
    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;
    @Column(name = "revoked_at") private Instant revokedAt;

    public AuthSession(Account account, String tokenHash, Instant now) {
        this.account = account;
        this.tokenHash = tokenHash;
        createdAt = lastActivityAt = now;
        absoluteExpiresAt = now.plus(ABSOLUTE_TIMEOUT);
        expiresAt = now.plus(IDLE_TIMEOUT);
    }

    public boolean isValid(Instant at) {
        return revokedAt == null && at.isBefore(expiresAt) && at.isBefore(absoluteExpiresAt);
    }

    public void revoke(Instant at) {
        if (revokedAt == null) revokedAt = at;
    }

    public void rotate(String newHash) { tokenHash = newHash; }

    public void recordActivity(Instant at) {
        if (!isValid(at) || at.isBefore(lastActivityAt)) return;
        lastActivityAt = at;
        Instant idleExpiry = at.plus(IDLE_TIMEOUT);
        expiresAt = idleExpiry.isBefore(absoluteExpiresAt) ? idleExpiry : absoluteExpiresAt;
    }
}
