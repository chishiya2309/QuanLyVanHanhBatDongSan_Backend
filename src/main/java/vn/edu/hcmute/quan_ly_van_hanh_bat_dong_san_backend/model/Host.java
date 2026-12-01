package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OneToOne;
import jakarta.persistence.PostLoad;
import jakarta.persistence.PostPersist;
import jakarta.persistence.Transient;
import org.springframework.data.domain.Persistable;
import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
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
import java.util.Locale;
import java.util.UUID;

@Entity
@Table(name = "hosts", uniqueConstraints = {
        @UniqueConstraint(name = "uk_hosts_business_email", columnNames = "business_email"),
        @UniqueConstraint(name = "uk_hosts_business_phone", columnNames = "business_phone")})
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Host implements Persistable<UUID> {
    @Transient
    private boolean newEntity = true;

    @Override
    @JsonIgnore
    public boolean isNew() {
        return newEntity;
    }

    @PostLoad
    @PostPersist
    private void markPersisted() {
        newEntity = false;
    }

    @Id
    @Column(nullable = false, updatable = false)
    private UUID id = UUID.randomUUID();

    @NotBlank
    @Column(name = "business_name", nullable = false)
    private String businessName;

    @Column(name = "office_address", columnDefinition = "text")
    private String officeAddress;

    @NotBlank
    @Column(name = "business_phone", nullable = false, length = 16)
    private String businessPhone;

    @Email
    @NotBlank
    @Column(name = "business_email", nullable = false, length = 254)
    private String businessEmail;

    @Column(name = "logo_url", columnDefinition = "text")
    private String logoUrl;

    @Column(name = "logo_object_key", columnDefinition = "text")
    private String logoObjectKey;

    // Written through the settings repository update so profile saves cannot overwrite it.
    @Column(name = "expiry_threshold_days", updatable = false)
    private Integer expiryThresholdDays;

    @org.hibernate.annotations.ColumnDefault("false")
    @Column(name = "auto_draft_enabled", nullable = false, updatable = false)
    private boolean autoDraftEnabled;

    @Column(name = "auto_draft_updated_at", updatable = false)
    private java.time.Instant autoDraftUpdatedAt;

    @NotNull
    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "account_id", nullable = false, unique = true, updatable = false)
    private Account account;

    @OneToMany(mappedBy = "host", fetch = FetchType.LAZY)
    private List<Customer> customers = new ArrayList<>();

    @OneToMany(mappedBy = "host", fetch = FetchType.LAZY)
    private List<Area> areas = new ArrayList<>();

    public List<Area> getAreas() {
        return Collections.unmodifiableList(areas);
    }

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
        if (businessEmail != null) {
            businessEmail = businessEmail.toLowerCase(Locale.ROOT);
        }
        logoUrl = ModelValues.optionalText(info.logoUrl());
    }

    public List<Customer> getCustomers() {
        return Collections.unmodifiableList(customers);
    }

    public void updatePersonalDetails(String businessName, String businessPhone, String officeAddress) {
        this.businessName = ModelValues.requiredText(businessName, "businessName");
        this.businessPhone = ModelValues.requiredText(businessPhone, "businessPhone");
        this.officeAddress = ModelValues.optionalText(officeAddress);
    }

    public void replaceLogo(String objectKey) {
        logoObjectKey = ModelValues.requiredText(objectKey, "objectKey");
        logoUrl = null;
    }

    public void removeLogo() {
        logoObjectKey = null;
        logoUrl = null;
    }

    public void applyBrandLogo(String logoUrl, String logoObjectKey) {
        this.logoUrl = ModelValues.optionalText(logoUrl);
        this.logoObjectKey = ModelValues.optionalText(logoObjectKey);
    }

    void addCustomer(Customer customer) {
        if (!Objects.equals(customer.getHost().getId(), getId())) {
            throw new IllegalArgumentException("Customer belongs to another Host");
        }
        if (customers.stream().noneMatch(existing -> Objects.equals(existing.getId(), customer.getId()))) {
            customers.add(customer);
        }
    }
}
