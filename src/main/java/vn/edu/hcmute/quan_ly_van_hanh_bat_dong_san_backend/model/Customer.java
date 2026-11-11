package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.IdentityType;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.CustomerInfo;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;

@Entity
@Table(name = "customers", uniqueConstraints = @UniqueConstraint(
        name = "uk_customers_host_identity", columnNames = {"host_id", "identity_type", "identity_no"}))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Customer {
    @jakarta.persistence.Version
    @Column(nullable = false)
    @org.hibernate.annotations.ColumnDefault("0")
    private Long version;

    @Id
    @Column(nullable = false, updatable = false)
    private UUID id = UUID.randomUUID();

    @NotBlank
    @Column(name = "full_name", nullable = false)
    private String fullName;

    private String phone;

    @Email
    private String email;

    @Enumerated(EnumType.STRING)
    @Column(name = "identity_type")
    private IdentityType identityType;

    @Column(name = "identity_no")
    private String identityNo;

    @Column(name = "birth_date")
    private LocalDate birthDate;

    @Column(columnDefinition = "text")
    private String address;

    @Column(columnDefinition = "text")
    private String note;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "host_id", nullable = false, updatable = false)
    private Host host;

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "account_id", unique = true)
    private Account account;

    @OneToMany(mappedBy = "customer", fetch = FetchType.LAZY,
            cascade = {CascadeType.PERSIST, CascadeType.MERGE})
    @org.hibernate.annotations.OptimisticLock(excluded = true)
    private List<Vehicle> vehicles = new ArrayList<>();

    public Customer(Host host, CustomerInfo info) {
        this.host = Objects.requireNonNull(host, "host");
        update(info);
        host.addCustomer(this);
    }

    /** Replaces profile fields; identity type and number must be supplied together. */
    public void update(CustomerInfo info) {
        Objects.requireNonNull(info, "info");
        String newFullName = ModelValues.requiredText(info.fullName(), "fullName");
        String newIdentityNo = ModelValues.optionalText(info.identityNo());
        if ((info.identityType() == null) != (newIdentityNo == null)) {
            throw new IllegalArgumentException("identityType and identityNo must be supplied together");
        }
        fullName = newFullName;
        identityType = info.identityType();
        identityNo = newIdentityNo == null ? null : newIdentityNo.toUpperCase(Locale.ROOT);
        phone = ModelValues.optionalText(info.phone());
        email = ModelValues.optionalText(info.email());
        birthDate = info.birthDate();
        address = ModelValues.optionalText(info.address());
        note = ModelValues.optionalText(info.note());
    }

    public void linkAccount(Account account) {
        Objects.requireNonNull(account, "account");
        if (this.account != null && !this.account.getId().equals(account.getId())) {
            throw new IllegalStateException("Customer already has an Account");
        }
        account.attachCustomer(this);
        this.account = account;
    }

    public List<Vehicle> getVehicles() {
        return Collections.unmodifiableList(vehicles);
    }

    void addVehicle(Vehicle vehicle) {
        if (!vehicle.getCustomer().getId().equals(getId())) {
            throw new IllegalArgumentException("Vehicle belongs to another Customer");
        }
        if (vehicles.stream().noneMatch(existing -> existing.getId().equals(vehicle.getId()))) {
            vehicles.add(vehicle);
        }
    }
}
