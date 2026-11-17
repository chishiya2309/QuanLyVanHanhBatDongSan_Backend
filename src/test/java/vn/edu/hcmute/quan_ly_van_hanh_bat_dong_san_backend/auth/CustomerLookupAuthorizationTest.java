package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.auth;

import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AccountRole;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.CustomerFailure;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl.CustomerLookupServiceImpl;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.validation.CustomerInputValidator;
import java.time.Clock;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class CustomerLookupAuthorizationTest {
    private final CustomerLookupRepository repository = mock(CustomerLookupRepository.class);
    private final AuthSessionRepository sessions = mock(AuthSessionRepository.class);
    private final CustomerInputValidator input = mock(CustomerInputValidator.class);
    private final CustomerLookupServiceImpl service = new CustomerLookupServiceImpl(repository, sessions, input, Clock.systemUTC());
    @AfterEach void clear() { SecurityContextHolder.clearContext(); }
    @Test void absentAuthenticationPrecedesValidationAndDataAccess() { denied(401); verifyNoInteractions(sessions); }
    @ParameterizedTest @EnumSource(value = AccountRole.class, names = {"ADMIN", "CUSTOMER"})
    void wrongRolePrecedesValidationAndDataAccess(AccountRole role) { identify(role, UUID.randomUUID()); denied(403); verifyNoInteractions(sessions); }
    @Test void missingHostScopeCannotCallReadServices() { identify(AccountRole.HOST, null); denied(403); }
    @Test void forgedSessionCannotCallReadServices() { identify(AccountRole.HOST, UUID.randomUUID()); denied(401); }
    private void identify(AccountRole role, UUID hostId) {
        SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                new SessionIdentity(UUID.randomUUID(), new Principal(UUID.randomUUID(), role, hostId, null), "actor"), null, List.of()));
    }
    private void denied(int expected) {
        assertEquals(expected, assertThrows(CustomerFailure.class, () -> service.search(null)).getStatus().value());
        assertEquals(expected, assertThrows(CustomerFailure.class, () -> service.history(null)).getStatus().value());
        verifyNoInteractions(repository, input);
    }
}
