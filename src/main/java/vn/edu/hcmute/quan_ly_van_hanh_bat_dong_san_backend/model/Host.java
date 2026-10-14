package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.BrandInfo;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

@Entity
@Table(name = "hosts")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Host {
    @Id
    @Column(nullable = false, updatable = false)
    private UUID id = UUID.randomUUID();

    @NotBlank
    @Column(name = "business_name", nullable = false)
    private String businessName;

    @Column(name = "office_address", columnDefinition = "text")
    private String officeAddress;

    @Column(name = "business_phone")
    private String businessPhone;

    @Email
    @Column(name = "business_email")
    private String businessEmail;

    @Column(name = "logo_url", columnDefinition = "text")
    private String logoUrl;

    @NotNull
    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "account_id", nullable = false, unique = true, updatable = false)
    private Account account;

    @OneToMany(mappedBy = "host", fetch = FetchType.LAZY)
    private List<Customer> customers = new ArrayList<>();

    public Host(Account account, BrandInfo info) {
        Objects.requireNonNull(account, "account");
        updateBrand(info);
        account.attachHost(this);
        this.account = account;
    }

    public void updateBrand(BrandInfo info) {
        Objects.requireNonNull(info, "info");
        businessName = ModelValues.requiredText(info.businessName(), "businessName");
        officeAddress = ModelValues.optionalText(info.officeAddress());
        businessPhone = ModelValues.optionalText(info.phone());
        businessEmail = ModelValues.optionalText(info.email());
        logoUrl = ModelValues.optionalText(info.logoUrl());
    }

    public List<Customer> getCustomers() {
        return Collections.unmodifiableList(customers);
    }

    void addCustomer(Customer customer) {
        if (!customer.getHost().getId().equals(getId())) {
            throw new IllegalArgumentException("Customer belongs to another Host");
        }
        if (customers.stream().noneMatch(existing -> existing.getId().equals(customer.getId()))) {
            customers.add(customer);
        }
    }
}
