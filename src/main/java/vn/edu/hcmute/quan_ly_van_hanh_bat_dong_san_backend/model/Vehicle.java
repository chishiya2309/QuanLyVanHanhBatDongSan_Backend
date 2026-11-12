package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.VehicleType;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.VehicleInfo;

import java.util.Objects;
import java.util.UUID;

@Entity
@Table(name = "vehicles")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Vehicle {
    @jakarta.persistence.Version
    @Column(nullable = false)
    @org.hibernate.annotations.ColumnDefault("0")
    private Long version;

    @Id
    @Column(nullable = false, updatable = false)
    private UUID id = UUID.randomUUID();

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private VehicleType type;

    @NotBlank
    @Column(name = "plate_number", nullable = false)
    private String plateNumber;

    @Column(columnDefinition = "text")
    private String note;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "customer_id", nullable = false, updatable = false)
    private Customer customer;

    public Vehicle(Customer customer, VehicleInfo info) {
        Objects.requireNonNull(info, "info");
        if (info.id() != null) {
            throw new IllegalArgumentException("A new Vehicle must not supply an existing id");
        }
        this.customer = Objects.requireNonNull(customer, "customer");
        update(info);
        customer.addVehicle(this);
    }

    public void update(VehicleInfo info) {
        Objects.requireNonNull(info, "info");
        if (info.id() != null && !info.id().equals(id)) {
            throw new IllegalArgumentException("Vehicle id does not match");
        }
        VehicleType newType = Objects.requireNonNull(info.type(), "type");
        String newPlateNumber = ModelValues.requiredText(info.plateNumber(), "plateNumber");
        type = newType;
        plateNumber = newPlateNumber;
        note = ModelValues.optionalText(info.note());
    }
}
