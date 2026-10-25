package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.*;
import java.time.LocalDate;
public record CustomerProfileResponse(AccountRole role, String fullName, String phoneNumber, String email,
        IdentityType identityType, String identityNo, LocalDate birthDate, String address) implements PersonalProfileResponse {}
