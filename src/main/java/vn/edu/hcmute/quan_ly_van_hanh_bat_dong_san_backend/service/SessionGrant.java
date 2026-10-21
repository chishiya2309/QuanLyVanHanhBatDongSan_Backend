package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service;

import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.AuthenticatedUserResponse;
import java.time.Instant;

/** Internal result returned through the transaction proxy before any cookies are written. */
public record SessionGrant(String accessToken, String refreshToken, Instant accessExpiresAt,
                           Instant sessionExpiresAt, AuthenticatedUserResponse user) {
    @Override public String toString() { return "SessionGrant[redacted]"; }
}
