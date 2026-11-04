package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.auth;

import org.junit.jupiter.api.Test;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.AuthFailure;
import java.time.*;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class SessionPolicyTest {
    private final Instant start = Instant.parse("2026-10-21T00:00:00Z");
    private final Account account = new Account("admin", "hash", AccountRole.ADMIN);

    @Test void idleExpiryIsExclusiveAndCannotBeRevived() {
        var session = new AuthSession(account, "hash", start);
        assertTrue(session.isValid(start.plus(Duration.ofDays(7)).minusNanos(1)));
        assertFalse(session.isValid(start.plus(Duration.ofDays(7))));
        session.recordActivity(start.plus(Duration.ofDays(7)));
        assertEquals(start.plus(Duration.ofDays(7)), session.getExpiresAt());
    }

    @Test void frequentActivityNeverExceedsThirtyDays() {
        var session = new AuthSession(account, "hash", start);
        for (int day = 1; day < 30; day++) session.recordActivity(start.plus(Duration.ofDays(day)));
        assertEquals(start.plus(Duration.ofDays(30)), session.getExpiresAt());
        assertFalse(session.isValid(start.plus(Duration.ofDays(30))));
        session.recordActivity(start.minusSeconds(1));
        assertEquals(start.plus(Duration.ofDays(29)), session.getLastActivityAt());
    }

    @Test void revocationIsIdempotentAndPreventsActivity() {
        var session = new AuthSession(account, "hash", start);
        session.revoke(start.plusSeconds(1));
        session.revoke(start.plusSeconds(2));
        session.recordActivity(start.plusSeconds(3));
        assertEquals(start.plusSeconds(1), session.getRevokedAt());
        assertFalse(session.isValid(start.plusSeconds(2)));
        assertEquals(start, session.getLastActivityAt());
    }

    @Test void pendingGoogleIdentityExpiresAndIsSingleUse() {
        var pending = new PendingExternalLogin(new vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.VerifiedGoogleIdentity("subject", "user@gmail.com", true, null, null), null, start);
        assertTrue(pending.isValid(start.plusSeconds(899)));
        assertFalse(pending.isValid(start.plusSeconds(900)));
        pending.consume(start.plusSeconds(1));
        assertFalse(pending.isValid(start.plusSeconds(2)));
    }

    @Test void activeStatusAlsoRequiresCanLogin() {
        Account disabled = mock(Account.class);
        when(disabled.getStatus()).thenReturn(AccountStatus.ACTIVE);
        when(disabled.canLogin()).thenReturn(false);
        assertThrows(AuthFailure.class, () -> SessionService.requireActive(disabled));
    }

    @Test void scopedQueriesFailClosedAndAdminIsExplicitlyGlobal() {
        var authorization = new AuthorizationService();
        assertNull(authorization.scopedQuery(authorization.principal(account)).hostId());
        var host = new Principal(UUID.randomUUID(), AccountRole.HOST, UUID.randomUUID(), null);
        assertEquals(host.hostId(), authorization.scopedQuery(host).hostId());
        assertThrows(AuthFailure.class, () -> authorization.require(host, new ResourceScope(UUID.randomUUID(), null)));
        assertThrows(AuthFailure.class, () -> authorization.scopedQuery(new Principal(host.accountId(), AccountRole.CUSTOMER, host.hostId(), null)));
        assertThrows(AuthFailure.class, () -> authorization.scopedQuery(null));
    }

    @Test void opaqueTokensHaveIndependent256BitValuesAndOnlyHashesAreStored() {
        var tokens = new RefreshTokens();
        String first = tokens.generate(), second = tokens.generate();
        assertEquals(32, java.util.Base64.getUrlDecoder().decode(first).length);
        assertNotEquals(first, second);
        assertEquals(64, tokens.hash(first).length());
        assertFalse(tokens.isWellFormed("invalid"));
    }
}
