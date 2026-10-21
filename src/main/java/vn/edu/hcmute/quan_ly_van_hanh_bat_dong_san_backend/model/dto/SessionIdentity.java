package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto;

import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.AuthenticatedUserResponse;
import java.util.UUID;

public record SessionIdentity(UUID sessionId, Principal principal, String loginName) {
    public AuthenticatedUserResponse user() {
        return new AuthenticatedUserResponse(principal.accountId(), loginName, principal.role(),
                principal.hostId(), principal.customerId());
    }
}
