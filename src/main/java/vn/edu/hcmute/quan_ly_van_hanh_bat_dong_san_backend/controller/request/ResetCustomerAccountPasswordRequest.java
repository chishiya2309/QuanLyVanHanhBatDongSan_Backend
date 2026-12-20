package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request;

public record ResetCustomerAccountPasswordRequest(
    String password,
    String confirmPassword
) {}
