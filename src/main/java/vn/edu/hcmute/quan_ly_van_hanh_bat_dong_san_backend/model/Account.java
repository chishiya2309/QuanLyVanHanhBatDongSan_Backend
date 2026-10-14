package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AccountRole;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AccountStatus;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.ProfileInfo;

import java.time.Instant;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;

@Entity
@Table(name = "accounts", uniqueConstraints =
        @UniqueConstraint(name = "uk_accounts_login_name_norm", columnNames = "login_name_norm"))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Account {
    @Id
    @Column(nullable = false, updatable = false)
    private UUID id = UUID.randomUUID();

    @NotBlank
    @Column(name = "login_name", nullable = false, updatable = false)
    private String loginName;

    @NotBlank
    @Column(name = "login_name_norm", nullable = false, updatable = false)
    private String loginNameNorm;

    @NotBlank
    @Column(name = "password_hash", nullable = false)
    private String passwordHash;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false)
    private AccountRole role;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private AccountStatus status = AccountStatus.ACTIVE;

    @NotBlank
    @Column(name = "full_name", nullable = false)
    private String fullName;

    private String phone;

    @NotBlank
    @Email
    @Column(nullable = false)
    private String email;

    @Column(columnDefinition = "text")
    private String address;

    @Column(name = "avatar_url", columnDefinition = "text")
    private String avatarUrl;

    @NotNull
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    @OneToOne(mappedBy = "account")
    private Host hostProfile;

    @OneToOne(mappedBy = "account")
    private Customer customerProfile;

    public Account(String loginName, String passwordHash, AccountRole role, ProfileInfo info) {
        this.loginName = ModelValues.requiredText(loginName, "loginName");
        this.loginNameNorm = this.loginName.toLowerCase(Locale.ROOT);
        this.passwordHash = ModelValues.requiredText(passwordHash, "passwordHash");
        this.role = Objects.requireNonNull(role, "role");
        updateProfile(info);
    }

    public boolean canLogin() {
        return status == AccountStatus.ACTIVE;
    }

    public void updateProfile(ProfileInfo info) {
        Objects.requireNonNull(info, "info");
        String newFullName = ModelValues.requiredText(info.fullName(), "fullName");
        String newEmail = ModelValues.requiredText(info.email(), "email");
        fullName = newFullName;
        email = newEmail;
        phone = ModelValues.optionalText(info.phone());
        address = ModelValues.optionalText(info.address());
        avatarUrl = ModelValues.optionalText(info.avatarUrl());
    }

    public void changePassword(String hash) {
        passwordHash = ModelValues.requiredText(hash, "passwordHash");
    }

    public void lock() {
        status = AccountStatus.LOCKED;
    }

    public void unlock() {
        status = AccountStatus.ACTIVE;
    }

    void attachHost(Host host) {
        if (role != AccountRole.HOST || customerProfile != null) {
            throw new IllegalArgumentException("Only a HOST account can have a Host profile");
        }
        if (hostProfile != null && !hostProfile.getId().equals(host.getId())) {
            throw new IllegalStateException("Account already has a Host profile");
        }
        hostProfile = host;
    }

    void attachCustomer(Customer customer) {
        if (role != AccountRole.CUSTOMER || hostProfile != null) {
            throw new IllegalArgumentException("Only a CUSTOMER account can have a Customer profile");
        }
        if (customerProfile != null && !customerProfile.getId().equals(customer.getId())) {
            throw new IllegalStateException("Account already has a Customer profile");
        }
        customerProfile = customer;
    }
}
