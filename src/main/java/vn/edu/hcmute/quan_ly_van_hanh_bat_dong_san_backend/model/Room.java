package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "rooms", uniqueConstraints = {
        @UniqueConstraint(name = "uk_room_floor_code", columnNames = {"floor_id", "code"})
}, indexes = {
        @Index(name = "idx_room_floor_id", columnList = "floor_id")
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Room {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", updatable = false, nullable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "floor_id", nullable = false)
    private Floor floor;

    @Column(name = "code", nullable = false, length = 50)
    private String code;

    @Column(name = "name", nullable = false, length = 150)
    private String name;

    @Column(name = "area", nullable = false, precision = 10, scale = 2)
    private BigDecimal area;

    @Column(name = "default_rent", nullable = false, precision = 18, scale = 2)
    private BigDecimal defaultRent;

    @Column(name = "default_deposit", nullable = false, precision = 18, scale = 2)
    private BigDecimal defaultDeposit;

    @Column(name = "maintenance", nullable = false)
    @Builder.Default
    private Boolean maintenance = false;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at")
    private Instant updatedAt;

    @PrePersist
    protected void onCreate() {
        if (createdAt == null) {
            createdAt = Instant.now();
        }
        if (updatedAt == null) {
            updatedAt = Instant.now();
        }
        if (maintenance == null) {
            maintenance = false;
        }
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = Instant.now();
    }

    // --- Domain Methods ---

    public void update(String name, BigDecimal area, BigDecimal defaultRent, BigDecimal defaultDeposit) {
        this.name = name;
        this.area = area;
        this.defaultRent = defaultRent;
        this.defaultDeposit = defaultDeposit;
    }

    public void updateFull(String code, String name, BigDecimal area, BigDecimal defaultRent, BigDecimal defaultDeposit) {
        if (code != null && !code.isBlank()) {
            this.code = code;
        }
        if (name != null && !name.isBlank()) {
            this.name = name;
        }
        if (area != null) {
            this.area = area;
        }
        this.defaultRent = defaultRent;
        this.defaultDeposit = defaultDeposit;
    }

    public void updatePricingOnly(BigDecimal defaultRent, BigDecimal defaultDeposit) {
        this.defaultRent = defaultRent;
        this.defaultDeposit = defaultDeposit;
    }

    public void setMaintenanceStatus(boolean maintenance) {
        this.maintenance = maintenance;
    }
}

