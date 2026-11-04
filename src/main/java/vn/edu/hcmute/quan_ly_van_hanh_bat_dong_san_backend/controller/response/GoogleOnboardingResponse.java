package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response;
import java.time.Instant;
import java.util.UUID;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.GoogleOnboardingPurpose;
public record GoogleOnboardingResponse(UUID flowId, GoogleOnboardingPurpose purpose, String email,
                                       String suggestedName, Instant expiresAt) {
    @Override public String toString() { return "GoogleOnboardingResponse[redacted]"; }
}
