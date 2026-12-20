package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.auth;

import jakarta.validation.Validator;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AccountRole;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.CustomerFailure;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.Principal;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.SessionIdentity;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.AccountRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.AuthSessionRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.CustomerRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.PasswordResetTokenRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl.CustomerAccountServiceImpl;

import java.time.Clock;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

class CustomerAccountServiceAuthorizationTest {
    private final CustomerRepository customers = mock(CustomerRepository.class);
    private final AccountRepository accounts = mock(AccountRepository.class);
    private final AuthSessionRepository sessions = mock(AuthSessionRepository.class);
    private final PasswordResetTokenRepository resetTokens = mock(PasswordResetTokenRepository.class);
    private final PasswordEncoder encoder = mock(PasswordEncoder.class);
    private final Validator validator = mock(Validator.class);
    private final CustomerAccountServiceImpl service = new CustomerAccountServiceImpl(
            customers, accounts, sessions, resetTokens, encoder, Clock.systemUTC(), validator
    );

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void everyOperationRequiresAuthenticationBeforeAccessingBusinessData() {
        denied(HttpStatus.UNAUTHORIZED);
    }

    @ParameterizedTest
    @EnumSource(value = AccountRole.class, names = {"ADMIN", "CUSTOMER"})
    void everyOperationRejectsNonHostEvenWithHostScope(AccountRole role) {
        identify(role, UUID.randomUUID());
        denied(HttpStatus.FORBIDDEN);
    }

    @Test
    void everyOperationRejectsMissingHostProfile() {
        identify(AccountRole.HOST, null);
        denied(HttpStatus.FORBIDDEN);
    }

    @Test
    void fakeHostSessionCannotCallServiceDirectly() {
        identify(AccountRole.HOST, UUID.randomUUID());
        for (var call : calls()) {
            assertEquals(HttpStatus.UNAUTHORIZED, assertThrows(CustomerFailure.class, call::run).getStatus());
        }
        verifyNoInteractions(customers, accounts);
    }

    private void identify(AccountRole role, UUID host) {
        SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                new SessionIdentity(UUID.randomUUID(), new Principal(UUID.randomUUID(), role, host, null), "actor"),
                null, List.of()
        ));
    }

    private List<Runnable> calls() {
        UUID id = UUID.randomUUID();
        return List.of(
                () -> service.getAccount(id),
                () -> service.provisionAccount(id, null),
                () -> service.lockAccount(id),
                () -> service.unlockAccount(id),
                () -> service.resetPassword(id, null)
        );
    }

    private void denied(HttpStatus status) {
        for (var call : calls()) {
            assertEquals(status, assertThrows(CustomerFailure.class, call::run).getStatus());
        }
        verifyNoInteractions(customers, accounts, sessions, resetTokens);
    }
}
