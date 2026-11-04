package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.OneToOne;
import jakarta.persistence.PostLoad;
import jakarta.persistence.PostPersist;
import jakarta.persistence.Transient;
import org.springframework.data.domain.Persistable;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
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
public class Account implements Persistable<UUID> {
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
    @Column(name = "login_name", nullable = false, updatable = false)
    private String loginName;

    @NotBlank
    @Column(name = "login_name_norm", nullable = false, updatable = false)
    private String loginNameNorm;

    @NotBlank
    @JsonIgnore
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

    @NotNull
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    @Column(name = "email_verified_at")
    private Instant emailVerifiedAt;

    public void verifyEmail(Instant now) {
        if (emailVerifiedAt == null) emailVerifiedAt = Objects.requireNonNull(now, "now");
    }

    @JsonIgnore
    @OneToOne(mappedBy = "account")
    private Host hostProfile;

    @JsonIgnore
    @OneToOne(mappedBy = "account")
    private Customer customerProfile;

    public Account(String loginName, String passwordHash, AccountRole role) {
        this.loginName = ModelValues.requiredText(loginName, "loginName");
        this.loginNameNorm = this.loginName.toLowerCase(Locale.ROOT);
        this.passwordHash = ModelValues.requiredText(passwordHash, "passwordHash");
        this.role = Objects.requireNonNull(role, "role");
    }

    /** Compatibility constructor; profile data is owned by Host or Customer. */
    public Account(String loginName, String passwordHash, AccountRole role, ProfileInfo info) {
        this(loginName, passwordHash, role);
        updateProfile(info);
    }

    public boolean canLogin() {
        return status == AccountStatus.ACTIVE;
    }

    public void updateProfile(ProfileInfo info) {
        Objects.requireNonNull(info, "info");
        ModelValues.requiredText(info.fullName(), "fullName");
        ModelValues.requiredText(info.email(), "email");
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
        if (hostProfile != null && !Objects.equals(hostProfile.getId(), host.getId())) {
            throw new IllegalStateException("Account already has a Host profile");
        }
        hostProfile = host;
    }

    void attachCustomer(Customer customer) {
        if (role != AccountRole.CUSTOMER || hostProfile != null) {
            throw new IllegalArgumentException("Only a CUSTOMER account can have a Customer profile");
        }
        if (customerProfile != null && !Objects.equals(customerProfile.getId(), customer.getId())) {
            throw new IllegalStateException("Account already has a Customer profile");
        }
        customerProfile = customer;
    }
}
