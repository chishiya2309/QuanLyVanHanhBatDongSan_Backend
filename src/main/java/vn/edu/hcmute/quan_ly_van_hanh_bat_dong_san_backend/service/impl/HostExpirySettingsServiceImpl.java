package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AccountRole;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.PropertyMessages;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.ExpiryThresholdResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.ExpiryThresholdResponse.Source;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.AuthFailure;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.BadRequestException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.SessionIdentity;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.HostRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.AuthorizationService;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.HostExpirySettingsService;

import java.util.UUID;

@Service
@Slf4j
@RequiredArgsConstructor
public class HostExpirySettingsServiceImpl implements HostExpirySettingsService {
    private static final int DEFAULT_EXPIRY_THRESHOLD_DAYS = 60;

    private final AuthorizationService authorizationService;
    private final HostRepository hosts;

    @Override
    @Transactional(readOnly = true)
    public ExpiryThresholdResponse get(SessionIdentity identity) {
        UUID hostId = hostId(identity, authorizationService);
        Integer days = hosts.findById(hostId)
                .orElseThrow(() -> new AuthFailure(HttpStatus.FORBIDDEN, PropertyMessages.FORBIDDEN))
                .getExpiryThresholdDays();
        if (days != null && valid(days)) {
            return new ExpiryThresholdResponse(days, Source.HOST_OVERRIDE);
        }
        if (days != null) {
            log.warn("Invalid expiry threshold for host {}", hostId);
        }
        return new ExpiryThresholdResponse(DEFAULT_EXPIRY_THRESHOLD_DAYS, Source.BACKEND_DEFAULT);
    }

    @Override
    @Transactional
    public ExpiryThresholdResponse update(SessionIdentity identity, int days) {
        UUID hostId = hostId(identity, authorizationService);
        if (!valid(days)) {
            throw new BadRequestException("Ngưỡng theo dõi phải là số nguyên từ 1 đến 365.");
        }
        if (hosts.updateExpiryThreshold(hostId, days) != 1) {
            throw new AuthFailure(HttpStatus.FORBIDDEN, PropertyMessages.FORBIDDEN);
        }
        return new ExpiryThresholdResponse(days, Source.HOST_OVERRIDE);
    }

    private static boolean valid(int days) {
        return days >= 1 && days <= 365;
    }

    static UUID hostId(SessionIdentity identity, AuthorizationService authorizationService) {
        if (identity == null) {
            throw new AuthFailure(HttpStatus.UNAUTHORIZED, PropertyMessages.SESSION_INVALID);
        }
        if (identity.principal() == null || identity.principal().role() != AccountRole.HOST
                || identity.principal().hostId() == null) {
            throw new AuthFailure(HttpStatus.FORBIDDEN, PropertyMessages.FORBIDDEN);
        }
        return authorizationService.scopedQuery(identity.principal()).hostId();
    }
}
