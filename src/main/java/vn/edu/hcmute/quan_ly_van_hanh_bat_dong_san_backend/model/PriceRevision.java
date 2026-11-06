package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.Money;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

@Entity
@Table(name = "service_price_revisions")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PriceRevision {
    @Id @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "service_id", updatable = false)
    private CatalogService catalogService;
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "building_service_config_id", updatable = false)
    private BuildingServiceConfig buildingServiceConfig;
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "room_service_config_id", updatable = false)
    private RoomServiceConfig roomServiceConfig;
    @Column(name = "effective_from", nullable = false, updatable = false)
    private Instant effectiveFrom;
    @Column(name = "effective_to")
    private Instant effectiveTo;
    @Convert(converter = MoneyVndConverter.class)
    @Column(name = "unit_price", updatable = false, precision = 19, scale = 0)
    private Money unitPrice;
    @Column(updatable = false)
    private Boolean prorate;
    @Column(nullable = false, updatable = false)
    private boolean enabled;

    public PriceRevision(CatalogService owner, Money price, Instant from) { this(owner, price, from, false, true); }
    public PriceRevision(CatalogService owner, Money price, Instant from, boolean prorate, boolean enabled) {
        this.catalogService = Objects.requireNonNull(owner);
        this.unitPrice = Objects.requireNonNull(price);
        this.effectiveFrom = Objects.requireNonNull(from);
        this.prorate = prorate;
        this.enabled = enabled;
    }
    public static PriceRevision forBuilding(BuildingServiceConfig owner, Money price, Boolean prorate, boolean enabled, Instant at) {
        var revision = terms(price, prorate, enabled, at);
        revision.buildingServiceConfig = Objects.requireNonNull(owner);
        return revision;
    }
    public static PriceRevision forRoom(RoomServiceConfig owner, Money price, Boolean prorate, boolean enabled, Instant at) {
        var revision = terms(price, prorate, enabled, at);
        revision.roomServiceConfig = Objects.requireNonNull(owner);
        return revision;
    }
    private static PriceRevision terms(Money price, Boolean prorate, boolean enabled, Instant at) {
        var revision = new PriceRevision();
        revision.unitPrice = price;
        revision.prorate = prorate;
        revision.enabled = enabled;
        revision.effectiveFrom = Objects.requireNonNull(at);
        return revision;
    }
    /** Catalog-only convenience retained for UC19. Nullable inheritance uses getProrate(). */
    public boolean isProrate() { return Boolean.TRUE.equals(prorate); }
    public void end(Instant at) {
        if (effectiveTo != null || !at.isAfter(effectiveFrom)) throw new IllegalArgumentException("Invalid revision end");
        effectiveTo = at;
    }
    public boolean effectiveAt(Instant at) {
        return !at.isBefore(effectiveFrom) && (effectiveTo == null || at.isBefore(effectiveTo));
    }
}
