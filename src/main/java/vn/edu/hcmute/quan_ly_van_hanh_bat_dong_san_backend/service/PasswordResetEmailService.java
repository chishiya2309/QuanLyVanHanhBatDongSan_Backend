package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service;

public interface PasswordResetEmailService {
    void send(String recipient, String token);
}
