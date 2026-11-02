package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AssetState;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/** A room occupied by one asset during the half-open interval [fromAt, toAt). */
@Entity
@Table(name = "asset_placements", uniqueConstraints = @UniqueConstraint(
        name = "uk_asset_placements_id_asset", columnNames = {"id", "asset_id"}))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class AssetPlacement {
    @Id @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "asset_id", nullable = false, updatable = false)
    private Asset asset;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "room_id", nullable = false, updatable = false)
    private Room room;

    @Column(name = "from_at", nullable = false, updatable = false)
    private Instant fromAt;

    @Column(name = "to_at")
    private Instant toAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "condition_at_start", nullable = false, updatable = false, length = 16)
    private AssetState conditionAtStart;

    public AssetPlacement(Asset asset, Room room, Instant fromAt) {
        this.asset = Objects.requireNonNull(asset, "asset");
        this.room = Objects.requireNonNull(room, "room");
        this.fromAt = Objects.requireNonNull(fromAt, "fromAt");
        this.conditionAtStart = asset.getCondition();
    }

    public boolean isEffectiveAt(Instant at) {
        return !at.isBefore(fromAt) && (toAt == null || at.isBefore(toAt));
    }

    public void end(Instant at) {
        Objects.requireNonNull(at, "at");
        if (toAt != null || !at.isAfter(fromAt))
            throw new IllegalArgumentException("Placement must end after its start and can only end once");
        toAt = at;
    }
}
