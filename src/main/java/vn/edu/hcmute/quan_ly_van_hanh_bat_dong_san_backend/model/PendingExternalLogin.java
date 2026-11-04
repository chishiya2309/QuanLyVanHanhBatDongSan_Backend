package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.GoogleOnboardingPurpose;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.VerifiedGoogleIdentity;

@Entity
@Table(name = "pending_external_logins")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PendingExternalLogin {
    @Id private UUID id = UUID.randomUUID();
    @Column(name = "provider_subject", nullable = false, updatable = false, length = 255)
    private String providerSubject;
    @Column(nullable = false, updatable = false, length = 254) private String email;
    @Column(name = "suggested_name", updatable = false) private String suggestedName;
    @Enumerated(EnumType.STRING) @Column(nullable = false, updatable = false, length = 32)
    private GoogleOnboardingPurpose purpose;
    @Column(name = "target_account_id", updatable = false) private UUID targetAccountId;
    @Column(name = "expires_at", nullable = false, updatable = false)
    private Instant expiresAt;
    @Column(name = "consumed_at") private Instant consumedAt;

    public PendingExternalLogin(VerifiedGoogleIdentity identity, UUID accountId, Instant now) {
        if (!identity.authoritativeEmail()) throw new IllegalArgumentException("Authoritative email required");
        providerSubject = identity.subject();
        email = identity.email();
        suggestedName = identity.suggestedName();
        targetAccountId = accountId;
        purpose = accountId == null ? GoogleOnboardingPurpose.REGISTER_HOST : GoogleOnboardingPurpose.SET_PASSWORD;
        expiresAt = now.plus(Duration.ofMinutes(15));
    }

    public boolean isValid(Instant now) { return consumedAt == null && now.isBefore(expiresAt); }
    public void consume(Instant now) { consumedAt = now; }
}
