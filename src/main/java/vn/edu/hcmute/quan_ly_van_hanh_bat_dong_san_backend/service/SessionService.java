package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service;

import lombok.RequiredArgsConstructor;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.AuthFailure;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.SessionIdentity;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.Principal;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.*;
import java.time.Clock;
import java.util.*;
import static org.springframework.http.HttpStatus.UNAUTHORIZED;
import static org.springframework.http.HttpStatus.FORBIDDEN;
import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AuthMessages.*;

@Service
@RequiredArgsConstructor
public class SessionService {
    private final AccountRepository accounts;
    private final AuthSessionRepository sessions;
    private final RefreshTokenHistoryRepository history;
    private final RefreshTokens tokens;
    private final JwtService jwt;
    private final JwtDecoder decoder;
    private final AuthorizationService authorization;
    private final Clock clock;

    @Transactional
    public SessionGrant create(UUID accountId) {
        Account account = accounts.lockById(accountId).orElseThrow(() -> new AuthFailure(UNAUTHORIZED, SESSION_INVALID));
        requireActive(account);
        authorization.principal(account);
        String raw = tokens.generate();
        AuthSession session = sessions.saveAndFlush(new AuthSession(account, tokens.hash(raw), clock.instant()));
        return grant(session, raw);
    }

    @Transactional
    public RefreshResult rotate(String raw) {
        UUID id = locate(raw).orElseThrow(() -> new AuthFailure(UNAUTHORIZED, SESSION_INVALID));
        UUID accountId = sessions.findAccountIdById(id).orElseThrow(() -> new AuthFailure(UNAUTHORIZED, SESSION_INVALID));
        Account account = accounts.lockById(accountId).orElseThrow(() -> new AuthFailure(UNAUTHORIZED, SESSION_INVALID));
        AuthSession session = sessions.lockById(id).orElseThrow(() -> new AuthFailure(UNAUTHORIZED, SESSION_INVALID));
        if (!accountId.equals(session.getAccount().getId())) throw new AuthFailure(UNAUTHORIZED, SESSION_INVALID);
        if (!session.isValid(clock.instant())) return new RefreshResult(null, new AuthFailure(UNAUTHORIZED, SESSION_INVALID));
        String hash = tokens.hash(raw);
        if (!session.getTokenHash().equals(hash)) {
            session.revoke(clock.instant());
            return new RefreshResult(null, new AuthFailure(UNAUTHORIZED, TOKEN_REUSED));
        }
        try { requireActive(account); authorization.principal(account); }
        catch (AuthFailure failure) {
            session.revoke(clock.instant());
            return new RefreshResult(null, failure);
        }
        String replacement = tokens.generate();
        history.save(new RefreshTokenHistory(hash, session, clock.instant()));
        session.rotate(tokens.hash(replacement));
        sessions.flush();
        return new RefreshResult(grant(session, replacement), null);
    }

    @Transactional(readOnly = true)
    public SessionIdentity authenticate(Jwt token) {
        AuthSession session = authenticatedSession(token, false);
        return new SessionIdentity(session.getId(), authorization.principal(session.getAccount()), session.getAccount().getLoginName());
    }

    @Transactional(readOnly = true)
    public SessionIdentity authenticateProfile(Jwt token) {
        return profileIdentity(authenticatedSession(token, false));
    }

    @Transactional(readOnly = true)
    public SessionIdentity authenticateRentalProfile(Jwt token) {
        return profileIdentity(authenticatedSession(token, true));
    }

    private SessionIdentity profileIdentity(AuthSession session) {
        Account account = session.getAccount();
        return new SessionIdentity(session.getId(), new Principal(account.getId(), account.getRole(), null, null), account.getLoginName());
    }

    private AuthSession authenticatedSession(Jwt token, boolean reportAccountLock) {
        UUID accountId;
        UUID sessionId;
        try {
            accountId = UUID.fromString(Objects.requireNonNull(token.getSubject()));
            sessionId = UUID.fromString(Objects.requireNonNull(token.getClaimAsString("sid")));
        } catch (RuntimeException _) { throw new AuthFailure(UNAUTHORIZED, SESSION_INVALID); }
        AuthSession session = sessions.findById(sessionId)
                .orElseThrow(() -> new AuthFailure(UNAUTHORIZED, SESSION_INVALID));
        var now = clock.instant();
        Account account = session.getAccount();
        // Locking an account also revokes its sessions. UC23 reports the lock for an otherwise unexpired credential.
        if (reportAccountLock && Objects.equals(account.getId(), accountId)
                && account.getRole().name().equals(token.getClaimAsString("role"))
                && now.isBefore(session.getExpiresAt()) && now.isBefore(session.getAbsoluteExpiresAt())) {
            requireActive(account);
        }
        if (!session.isValid(now) || !Objects.equals(account.getId(), accountId))
            throw new AuthFailure(UNAUTHORIZED, SESSION_INVALID);
        requireActive(account);
        if (!account.getRole().name().equals(token.getClaimAsString("role")))
            throw new AuthFailure(UNAUTHORIZED, SESSION_INVALID);
        return session;
    }

    @Transactional(rollbackFor = Exception.class)
    public void logout(String refreshToken, String accessToken) {
        var refreshId = locate(refreshToken);
        var session = refreshId.isPresent() ? sessions.lockById(refreshId.get()) : accessSession(accessToken);
        var now = clock.instant();
        session.filter(s -> s.isValid(now)).ifPresent(s -> s.revoke(now));
    }

    private Optional<AuthSession> accessSession(String raw) {
        if (raw == null || raw.isBlank()) return Optional.empty();
        UUID sessionId;
        UUID accountId;
        String role;
        try {
            Jwt token = decoder.decode(raw);
            String sid = token.getClaimAsString("sid");
            String subject = token.getSubject();
            role = token.getClaimAsString("role");
            if (sid == null || subject == null || role == null) return Optional.empty();
            sessionId = UUID.fromString(sid);
            accountId = UUID.fromString(subject);
        } catch (JwtException | IllegalArgumentException _) {
            return Optional.empty();
        }
        return sessions.lockById(sessionId).filter(s -> {
            assert s.getAccount().getId() != null;
            return s.getAccount().getId().equals(accountId)
                    && s.getAccount().getRole().name().equals(role);
        });
    }

    @Transactional
    public void recordActivity(UUID id) {
        sessions.lockById(id).filter(s -> s.getAccount().canLogin()).ifPresent(s -> s.recordActivity(clock.instant()));
    }

    public static void requireActive(Account account) {
        if (account.getStatus() != vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AccountStatus.ACTIVE
                || !account.canLogin()) throw new AuthFailure(FORBIDDEN, LOCKED);
    }

    private Optional<UUID> locate(String raw) {
        if (!tokens.isWellFormed(raw)) return Optional.empty();
        String hash = tokens.hash(raw);
        return sessions.findIdByTokenHash(hash).or(() -> history.findSessionIdByTokenHash(hash));
    }

    private SessionGrant grant(AuthSession session, String raw) {
        var principal = authorization.principal(session.getAccount());
        Jwt access = jwt.issue(session);
        return new SessionGrant(access.getTokenValue(), raw, access.getExpiresAt(), session.getExpiresAt(),
                new SessionIdentity(session.getId(), principal, session.getAccount().getLoginName()).user());
    }

    public record RefreshResult(SessionGrant grant, AuthFailure failure) {
        @Override public String toString() { return "RefreshResult[redacted]"; }
    }
}
