package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model;

import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "room_tenancies", indexes = {
        @Index(name = "idx_room_tenancies_contract", columnList = "rental_contract_id"),
        @Index(name = "idx_room_tenancies_room", columnList = "room_id"),
        @Index(name = "idx_room_tenancies_dates", columnList = "from_date, to_date")
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class RoomTenancy {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", updatable = false, nullable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "rental_contract_id", nullable = false)
    private RentalContract rentalContract;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "room_id", nullable = false)
    private Room room;

    @Column(name = "from_date", nullable = false)
    private LocalDate fromDate;

    @Column(name = "to_date")
    private LocalDate toDate;

    @Column(name = "rent", nullable = false, precision = 18, scale = 2)
    private BigDecimal rent;

    @Column(name = "start_electricity_index", precision = 10, scale = 2)
    private BigDecimal startElectricityIndex;

    @Column(name = "start_water_index", precision = 10, scale = 2)
    private BigDecimal startWaterIndex;

    @Column(name = "end_electricity_index", precision = 10, scale = 2)
    private BigDecimal endElectricityIndex;

    @Column(name = "end_water_index", precision = 10, scale = 2)
    private BigDecimal endWaterIndex;

    @Column(name = "handover_note", columnDefinition = "text")
    private String handoverNote;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @PrePersist
    void onCreate() {
        Instant now = Instant.now();
        if (this.createdAt == null) {
            this.createdAt = now;
        }
        if (this.updatedAt == null) {
            this.updatedAt = now;
        }
    }

    @PreUpdate
    void onUpdate() {
        this.updatedAt = Instant.now();
    }
}

