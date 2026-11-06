package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.auth;

import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AccountRole;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.CatalogFailure;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.PriceRevisionService;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl.*;
import java.time.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ServicePolicyAuthorizationTest {
    private final AccountRepository accounts = mock(AccountRepository.class);
    private final HostRepository hosts = mock(HostRepository.class);
    private final CatalogServiceRepository services = mock(CatalogServiceRepository.class);
    private final BuildingRepository buildings = mock(BuildingRepository.class);
    private final BuildingServiceConfigRepository buildingConfigs = mock(BuildingServiceConfigRepository.class);
    private final RoomServiceConfigRepository rooms = mock(RoomServiceConfigRepository.class);
    private final RoomRepository roomRepository = mock(RoomRepository.class);
    private final PriceRevisionRepository revisions = mock(PriceRevisionRepository.class);
    private final PriceRevisionService pricing = mock(PriceRevisionService.class);
    private final Clock clock = Clock.systemUTC();
    private final ServicePolicyServiceImpl policies = new ServicePolicyServiceImpl(accounts, hosts, services, buildings, buildingConfigs, revisions, pricing, clock);
    private final ServiceMethodUsageServiceImpl usage = new ServiceMethodUsageServiceImpl(accounts, services, clock);
    private final ServiceTermsResolverImpl resolver = new ServiceTermsResolverImpl(accounts, rooms, buildingConfigs, revisions, pricing, clock);
    private final RoomServiceApplicationServiceImpl applications = new RoomServiceApplicationServiceImpl(accounts, hosts, buildings, services, buildingConfigs, rooms, roomRepository, revisions, pricing, clock);
    @AfterEach void clear() { SecurityContextHolder.clearContext(); }
    @Test void directServiceCallsRequireAuthentication() { denied(401); }
    @ParameterizedTest @EnumSource(value = AccountRole.class, names = {"ADMIN", "CUSTOMER"})
    void directServiceCallsDoNotInheritGenericAdminAccess(AccountRole role) {
        var principal = new Principal(UUID.randomUUID(), role, UUID.randomUUID(), UUID.randomUUID());
        SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                new SessionIdentity(UUID.randomUUID(), principal, "actor"), null, List.of()));
        denied(403);
    }
    private void denied(int status) {
        for (Runnable operation : List.<Runnable>of(() -> policies.get(UUID.randomUUID()), () -> policies.update(UUID.randomUUID(), null),
                () -> usage.markUsed(UUID.randomUUID()), () -> resolver.resolveAt(UUID.randomUUID(), Instant.now()),
                () -> applications.prepare(UUID.randomUUID()), () -> applications.apply(null, null)))
            assertEquals(status, assertThrows(CatalogFailure.class, operation::run).getStatus().value());
        verifyNoInteractions(accounts, hosts, services, buildings, buildingConfigs, rooms, roomRepository, revisions, pricing);
    }
}
