package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.ExternalAuthProvider;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "external_identities", uniqueConstraints = {
        @UniqueConstraint(name = "uk_external_provider_subject", columnNames = {"provider", "provider_subject"}),
        @UniqueConstraint(name = "uk_external_account_provider", columnNames = {"account_id", "provider"})})
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ExternalIdentity {
    @Id private UUID id = UUID.randomUUID();
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "account_id", nullable = false, updatable = false)
    private Account account;
    @Enumerated(EnumType.STRING) @Column(nullable = false, updatable = false, length = 32)
    private ExternalAuthProvider provider;
    @Column(name = "provider_subject", nullable = false, updatable = false, length = 255)
    private String providerSubject;
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    public ExternalIdentity(Account account, String subject, Instant now) {
        this.account = account;
        provider = ExternalAuthProvider.GOOGLE;
        providerSubject = ModelValues.requiredText(subject, "providerSubject");
        createdAt = now;
    }
}
