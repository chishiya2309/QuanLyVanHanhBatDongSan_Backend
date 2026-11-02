package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AssetState;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.Money;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

@Entity
@Table(name = "assets", indexes = @Index(name = "ix_assets_host_created", columnList = "host_id, created_at, id"))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Asset {
    @Id @GeneratedValue(strategy = GenerationType.UUID)
    @Column(nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "host_id", nullable = false, updatable = false)
    private Host host;

    @Column(nullable = false, length = 255)
    private String name;

    @Convert(converter = MoneyVndConverter.class)
    @Column(name = "purchase_value", nullable = false, precision = 19, scale = 0)
    private Money purchaseValue;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private AssetState condition;

    @Column(length = 2000)
    private String note;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    public Asset(Host host, String name, Money purchaseValue, Instant at) {
        this.host = Objects.requireNonNull(host, "host");
        this.name = ModelValues.requiredText(name, "name");
        this.purchaseValue = Objects.requireNonNull(purchaseValue, "purchaseValue");
        this.condition = AssetState.GOOD;
        this.createdAt = Objects.requireNonNull(at, "at");
        this.updatedAt = at;
    }

    public void update(String name, Money value, String note, Instant at) {
        this.name = ModelValues.requiredText(name, "name");
        this.purchaseValue = Objects.requireNonNull(value, "value");
        this.note = ModelValues.optionalText(note);
        this.updatedAt = Objects.requireNonNull(at, "at");
    }

    public AssetConditionRecord recordCondition(AssetState condition, String note, Account actor, Instant at) {
        return recordCondition(condition, note, actor, at, null);
    }

    public AssetConditionRecord recordCondition(AssetState condition, String note, Account actor, Instant at, AssetPlacement placement) {
        var record = new AssetConditionRecord(this, condition, note, actor, at, placement);
        this.condition = condition;
        this.updatedAt = at;
        return record;
    }
}
