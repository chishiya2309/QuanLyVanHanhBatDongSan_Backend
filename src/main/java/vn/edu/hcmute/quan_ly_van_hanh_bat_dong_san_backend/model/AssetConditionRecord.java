package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.Immutable;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AssetState;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

@Entity
@Immutable
@Table(name = "asset_condition_records", indexes = @Index(name = "ix_asset_conditions_asset", columnList = "asset_id, recorded_at"))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class AssetConditionRecord {
    @Id @GeneratedValue(strategy = GenerationType.UUID)
    @Column(nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "asset_id", nullable = false, updatable = false)
    private Asset asset;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "placement_id", updatable = false)
    private AssetPlacement placement;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false, length = 16)
    private AssetState condition;

    @Column(name = "recorded_at", nullable = false, updatable = false)
    private Instant recordedAt;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "actor_account_id", nullable = false, updatable = false)
    private Account recordedBy;

    @Column(updatable = false, length = 2000)
    private String note;

    AssetConditionRecord(Asset asset, AssetState condition, String note, Account actor, Instant at) {
        this(asset, condition, note, actor, at, null);
    }

    AssetConditionRecord(Asset asset, AssetState condition, String note, Account actor, Instant at, AssetPlacement placement) {
        this.asset = Objects.requireNonNull(asset, "asset");
        this.condition = Objects.requireNonNull(condition, "condition");
        this.note = ModelValues.optionalText(note);
        this.recordedBy = Objects.requireNonNull(actor, "actor");
        this.recordedAt = Objects.requireNonNull(at, "at");
        if (placement != null && (placement.getAsset() != asset || !placement.isEffectiveAt(at)))
            throw new IllegalArgumentException("Condition record must belong to its asset's effective placement");
        this.placement = placement;
    }
}
