package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response;

import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AccountRole;
import java.util.UUID;

public record AuthenticatedUserResponse(UUID accountId, String loginName, AccountRole role,
                                        UUID hostId, UUID customerId) {}
