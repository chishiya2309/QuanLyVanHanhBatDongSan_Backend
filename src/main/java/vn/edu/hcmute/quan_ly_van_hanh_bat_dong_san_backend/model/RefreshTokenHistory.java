package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import java.time.Instant;

@Entity
@Table(name = "refresh_token_history")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class RefreshTokenHistory {
    @Id @Column(name = "token_hash", length = 64) private String tokenHash;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "session_id", nullable = false, updatable = false)
    private AuthSession session;
    @Column(name = "replaced_at", nullable = false, updatable = false)
    private Instant replacedAt;

    public RefreshTokenHistory(String tokenHash, AuthSession session, Instant replacedAt) {
        this.tokenHash = tokenHash;
        this.session = session;
        this.replacedAt = replacedAt;
    }
}
