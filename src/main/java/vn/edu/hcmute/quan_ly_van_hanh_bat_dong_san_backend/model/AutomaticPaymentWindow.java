package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model;

import jakarta.persistence.*;
import lombok.Getter;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "automatic_payment_windows")
@Getter
public class AutomaticPaymentWindow {
    @Id private UUID id;
    @Column(nullable = false) private UUID connectionId;
    @Column(nullable = false) private Instant startedAt;
    private Instant endedAt;

    protected AutomaticPaymentWindow() {}

    public AutomaticPaymentWindow(UUID connectionId, Instant startedAt) {
        id = UUID.randomUUID();
        this.connectionId = connectionId;
        this.startedAt = startedAt;
    }

    public void close(Instant endedAt) {
        this.endedAt = endedAt;
    }
}
