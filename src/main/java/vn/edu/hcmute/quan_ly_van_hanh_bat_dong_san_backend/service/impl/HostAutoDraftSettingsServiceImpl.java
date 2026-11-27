package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl;

import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.PropertyMessages;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.AuthFailure;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.Host;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.SessionIdentity;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.HostRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.AuthorizationService;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.HostAutoDraftSettingsService;

import java.time.Clock;
import java.time.Instant;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class HostAutoDraftSettingsServiceImpl implements HostAutoDraftSettingsService {
    private final AuthorizationService authorizationService;
    private final HostRepository hosts;
    private final Clock clock;

    @Override
    @Transactional(readOnly = true)
    public AutoDraftSettingsResponse getSettings(SessionIdentity identity) {
        UUID hostId = HostExpirySettingsServiceImpl.hostId(identity, authorizationService);
        Host host = hosts.findById(hostId)
                .orElseThrow(() -> new AuthFailure(HttpStatus.FORBIDDEN, PropertyMessages.FORBIDDEN));
        return new AutoDraftSettingsResponse(host.isAutoDraftEnabled(), host.getAutoDraftUpdatedAt());
    }

    @Override
    @Transactional
    public AutoDraftSettingsResponse updateSettings(SessionIdentity identity, boolean enabled) {
        UUID hostId = HostExpirySettingsServiceImpl.hostId(identity, authorizationService);
        Instant now = clock.instant();
        if (hosts.updateAutoDraftEnabled(hostId, enabled, now) != 1) {
            throw new AuthFailure(HttpStatus.FORBIDDEN, PropertyMessages.FORBIDDEN);
        }
        return new AutoDraftSettingsResponse(enabled, now);
    }
}
