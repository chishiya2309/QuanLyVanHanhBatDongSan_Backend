package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model;

import jakarta.persistence.*;
import lombok.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.RoomServiceSource;

@Entity
@Table(name = "room_service_configs", uniqueConstraints = @UniqueConstraint(name = "uk_room_service_config", columnNames = {"room_id", "service_id"}))
@Getter @NoArgsConstructor(access = AccessLevel.PROTECTED)
public class RoomServiceConfig {
    @Id @GeneratedValue(strategy = GenerationType.UUID) private UUID id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "room_id", nullable = false, updatable = false) private Room room;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "service_id", nullable = false, updatable = false) private CatalogService catalogService;
    @Column(name = "applied_at", nullable = false, updatable = false) private Instant appliedAt;
    @Column(name = "default_quantity", nullable = false, precision = 19, scale = 6) private BigDecimal defaultQuantity;
    @Column(name = "initialized_at", nullable = false, updatable = false) private Instant initializedAt;
    @Column(name = "created_at", nullable = false, updatable = false) private Instant createdAt;
    @Enumerated(EnumType.STRING)
    @Column(name = "application_source", nullable = false, updatable = false, length = 32)
    private RoomServiceSource applicationSource;
    @Column(name = "updated_at", nullable = false) private Instant updatedAt;

    public RoomServiceConfig(Room room, CatalogService service, Instant at, RoomServiceSource source) {
        this.room = Objects.requireNonNull(room);
        this.catalogService = Objects.requireNonNull(service);
        this.appliedAt = this.initializedAt = this.createdAt = this.updatedAt = Objects.requireNonNull(at);
        this.defaultQuantity = BigDecimal.ZERO;
        this.applicationSource = Objects.requireNonNull(source);
    }

    public void changedAt(Instant at) {
        if (at.isBefore(updatedAt)) throw new IllegalArgumentException("Clock moved backwards");
        this.updatedAt = at;
    }
}
