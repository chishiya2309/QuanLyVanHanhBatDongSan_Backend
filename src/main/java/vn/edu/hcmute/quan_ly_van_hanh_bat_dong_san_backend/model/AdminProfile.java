package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model;

import jakarta.persistence.*;
import jakarta.validation.constraints.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AccountRole;
import java.util.UUID;

@Entity
@Table(name = "admin_profiles")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class AdminProfile {
    @Id private UUID id = UUID.randomUUID();
    @NotBlank @Column(name = "full_name", nullable = false) private String fullName;
    @NotBlank @Email @Column(nullable = false, updatable = false, length = 254) private String email;
    @Column(name = "phone_number", length = 16) private String phoneNumber;
    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "account_id", nullable = false, unique = true, updatable = false)
    private Account account;

    public AdminProfile(Account account, String fullName, String email, String phoneNumber) {
        if (account == null || account.getRole() != AccountRole.ADMIN)
            throw new IllegalArgumentException("Admin profile requires an ADMIN account");
        this.account = account;
        this.email = ModelValues.requiredText(email, "email");
        updatePersonalDetails(fullName, phoneNumber);
    }

    public void updatePersonalDetails(String fullName, String phoneNumber) {
        this.fullName = ModelValues.requiredText(fullName, "fullName");
        this.phoneNumber = ModelValues.optionalText(phoneNumber);
    }
}
