package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AccountRole;
public record AdminProfileResponse(AccountRole role, String fullName, String phoneNumber, String email) implements PersonalProfileResponse {}
