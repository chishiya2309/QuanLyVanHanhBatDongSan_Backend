package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service;

import org.junit.jupiter.api.Test;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AccountRole;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.ExpiryThresholdResponse.Source;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.BadRequestException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.Host;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.Principal;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.SessionIdentity;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.HostRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl.HostExpirySettingsServiceImpl;

import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class HostExpirySettingsServiceTest {
    @Test
    void usesFallbackForInvalidStoredValuesAndRejectsInvalidUpdates() {
        HostRepository hosts = mock(HostRepository.class);
        var service = new HostExpirySettingsServiceImpl(new AuthorizationService(), hosts);
        var hostId = UUID.randomUUID();
        var identity = new SessionIdentity(UUID.randomUUID(),
                new Principal(UUID.randomUUID(), AccountRole.HOST, hostId, null), "host");
        var host = mock(Host.class);
        when(host.getExpiryThresholdDays()).thenReturn(400);
        when(hosts.findById(hostId)).thenReturn(Optional.of(host));

        var result = service.get(identity);
        assertEquals(60, result.expiryThresholdDays());
        assertEquals(Source.BACKEND_DEFAULT, result.source());
        assertThrows(BadRequestException.class, () -> service.update(identity, 400));
        verify(hosts, never()).updateExpiryThreshold(any(), anyInt());
    }
}
