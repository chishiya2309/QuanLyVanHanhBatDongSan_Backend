package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.auth;

import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AccountRole;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.CatalogFailure;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.Principal;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.SessionIdentity;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl.ServiceCatalogServiceImpl;
import java.time.Clock;
import java.time.Instant;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class CatalogServiceAuthorizationTest {
    private final CatalogServiceRepository services = mock(CatalogServiceRepository.class);
    private final PriceRevisionRepository revisions = mock(PriceRevisionRepository.class);
    private final AccountRepository accounts = mock(AccountRepository.class);
    private final ServiceCatalogServiceImpl catalog = new ServiceCatalogServiceImpl(services, revisions, accounts, Clock.systemUTC(), mock(vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.PriceRevisionService.class));
    @AfterEach void clear() { SecurityContextHolder.clearContext(); }
    @Test void authenticationIsRequiredByEveryServiceOperation() { assertDenied(HttpStatus.UNAUTHORIZED); }
    @ParameterizedTest @EnumSource(value = AccountRole.class, names = {"ADMIN", "CUSTOMER"})
    void broadGenericAuthorizationNeverGrantsAccessToNonHosts(AccountRole role) {
        var principal = new Principal(UUID.randomUUID(), role, UUID.randomUUID(), UUID.randomUUID());
        SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                new SessionIdentity(UUID.randomUUID(), principal, "actor"), null, List.of()));
        assertDenied(HttpStatus.FORBIDDEN);
    }
    private void assertDenied(HttpStatus status) {
        for (Runnable call : List.<Runnable>of(() -> catalog.list(), () -> catalog.get(UUID.randomUUID()),
                () -> catalog.create(null), () -> catalog.update(UUID.randomUUID(), null),
                () -> catalog.changeStatus(UUID.randomUUID(), null), () -> catalog.resolveRateAt(UUID.randomUUID(), Instant.now())))
            assertEquals(status, assertThrows(CatalogFailure.class, call::run).getStatus());
        verifyNoInteractions(services, revisions, accounts);
    }
}
