package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AccountRole;
public record HostProfileResponse(AccountRole role, String businessName, String phoneNumber, String email,
        String officeAddress, String logoUrl) implements PersonalProfileResponse {
    public HostProfileResponse withLogoUrl(String url) { return new HostProfileResponse(role, businessName, phoneNumber, email, officeAddress, url); }
}
