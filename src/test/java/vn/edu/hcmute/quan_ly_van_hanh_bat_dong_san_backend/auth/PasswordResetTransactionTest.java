package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.auth;

import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AccountRole;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.ResetPasswordRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.PasswordResetFailure;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.RefreshTokens;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl.PasswordResetTransactionServiceImpl;
import java.time.Duration;
import java.util.Optional;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.PasswordResetMessages.REQUEST_INVALID;

class PasswordResetTransactionTest {
    @Test void expiryDuringBcryptIsRecheckedBeforeAnyAccountTokenOrSessionMutation() {
        var accounts = mock(AccountRepository.class);
        var tokens = mock(PasswordResetTokenRepository.class);
        var sessions = mock(AuthSessionRepository.class);
        var encoder = mock(PasswordEncoder.class);
        var clock = new MutableClock();
        var secrets = new RefreshTokens();
        var account = new Account("user@example.test", "original-hash", AccountRole.ADMIN);
        String raw = secrets.generate(); String hash = secrets.hash(raw);
        var token = new PasswordResetToken(account, hash, clock.instant());
        when(tokens.findAccountIdByTokenHash(hash)).thenReturn(Optional.of(account.getId()));
        when(accounts.lockById(account.getId())).thenReturn(Optional.of(account));
        when(tokens.lockByTokenHash(hash)).thenReturn(Optional.of(token));
        when(encoder.encode("newPassword123")).thenAnswer(invocation -> {
            clock.advance(Duration.ofMinutes(30));
            return "new-hash";
        });
        var service = new PasswordResetTransactionServiceImpl(accounts, tokens, sessions, secrets, encoder, clock);
        var failure = assertThrows(PasswordResetFailure.class,
                () -> service.reset(new ResetPasswordRequest(raw, "newPassword123", "newPassword123")));
        assertEquals(REQUEST_INVALID, failure.getMessage());
        assertEquals("original-hash", account.getPasswordHash()); assertNull(token.getUsedAt());
        verifyNoInteractions(sessions);
        verify(tokens, never()).invalidateUnused(any(), any(), any());
    }
}
