package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "pending_external_logins")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PendingExternalLogin {
    @Id private UUID id = UUID.randomUUID();
    @Column(name = "provider_subject", nullable = false, updatable = false, length = 255)
    private String providerSubject;
    @Column(name = "expires_at", nullable = false, updatable = false)
    private Instant expiresAt;
    @Column(name = "consumed_at") private Instant consumedAt;

    public PendingExternalLogin(String subject, Instant now) {
        providerSubject = ModelValues.requiredText(subject, "providerSubject");
        expiresAt = now.plus(Duration.ofMinutes(5));
    }

    public boolean isValid(Instant now) { return consumedAt == null && now.isBefore(expiresAt); }
    public void consume(Instant now) { consumedAt = now; }
}
