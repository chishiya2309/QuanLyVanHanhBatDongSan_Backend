package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.*;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

@Entity
@Table(name = "catalog_services", uniqueConstraints = @UniqueConstraint(name = "uk_catalog_host_system", columnNames = {"host_id", "system_code"}))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class CatalogService {
    @Id @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "host_id", nullable = false, updatable = false)
    private Host host;
    @Enumerated(EnumType.STRING) @Column(name = "system_code", length = 16, updatable = false)
    private CatalogSystemCode systemCode;
    @Column(nullable = false, length = 255)
    private String name;
    @Column(nullable = false, length = 50)
    private String unit;
    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 16)
    private ChargeMethod method;
    @Column(name = "method_locked_at")
    private Instant methodLockedAt;
    @Column(nullable = false)
    private boolean active;
    @Enumerated(EnumType.STRING) @Column(name = "pricing_status", nullable = false, length = 16)
    private PricingStatus pricingStatus;
    @Column(name = "price_initialized_at")
    private Instant priceInitializedAt;
    @Version @Column(nullable = false)
    private long version;
    // Aggregate mutation counter ensures @Version also changes for child-only price changes,
    // including operations sharing the same microsecond. It is never client writable.
    @Column(name = "mutation_counter", nullable = false)
    private long mutationCounter;
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    public CatalogService(Host host, String name, String unit, ChargeMethod method, Instant at) {
        this.host = Objects.requireNonNull(host);
        this.name = ModelValues.requiredText(name, "name");
        this.unit = ModelValues.requiredText(unit, "unit");
        this.method = Objects.requireNonNull(method);
        this.pricingStatus = PricingStatus.CONFIGURED;
        this.priceInitializedAt = at;
        this.active = true;
        this.createdAt = Objects.requireNonNull(at);
        this.updatedAt = at;
    }

    public static CatalogService provision(Host host, CatalogSystemCode code, Instant at) {
        var service = new CatalogService(host, code == CatalogSystemCode.ELECTRICITY ? "Điện" : "Nước",
                code == CatalogSystemCode.ELECTRICITY ? "kWh" : "m³", ChargeMethod.METERED, at);
        service.systemCode = Objects.requireNonNull(code);
        service.pricingStatus = PricingStatus.UNCONFIGURED;
        service.priceInitializedAt = null;
        service.active = false;
        return service;
    }

    public void updateInfo(String name, String unit) {
        this.name = ModelValues.requiredText(name, "name");
        this.unit = ModelValues.requiredText(unit, "unit");
    }
    public void initializePrice(Instant at) {
        initializePrice(at, true);
    }
    public void initializePrice(Instant at, boolean activate) {
        if (pricingStatus != PricingStatus.UNCONFIGURED || systemCode == null)
            throw new IllegalStateException("Price already initialized");
        pricingStatus = PricingStatus.CONFIGURED;
        priceInitializedAt = Objects.requireNonNull(at);
        if (activate) active = true;
    }
    public void configureMethod(ChargeMethod value) {
        Objects.requireNonNull(value);
        if (value != method && methodLockedAt != null) throw new IllegalStateException("Method is locked by usage");
        method = value;
    }
    public void markUsed(Instant at) {
        if (methodLockedAt == null) methodLockedAt = Objects.requireNonNull(at);
    }
    public void setActive(boolean enabled) {
        if (enabled && pricingStatus != PricingStatus.CONFIGURED) throw new IllegalStateException("Price required");
        active = enabled;
    }
    public void changedAt(Instant at) {
        if (at.isBefore(updatedAt)) throw new IllegalArgumentException("Clock moved backwards");
        updatedAt = at;
        mutationCounter = Math.incrementExact(mutationCounter);
    }
}
