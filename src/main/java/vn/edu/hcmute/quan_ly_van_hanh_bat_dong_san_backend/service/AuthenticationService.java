package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.LoginRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.AuthFailure;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.*;
import java.time.Clock;
import java.util.UUID;
import static org.springframework.http.HttpStatus.*;
import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AuthMessages.*;
import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.ExternalAuthProvider.GOOGLE;

@Service
public class AuthenticationService {
    private final AccountRepository accounts;
    private final ExternalIdentityRepository identities;
    private final PendingExternalLoginRepository pending;
    private final SessionService sessions;
    private final PasswordEncoder encoder;
    private final Clock clock;
    private final String dummyHash;

    public AuthenticationService(AccountRepository accounts, ExternalIdentityRepository identities,
                                 PendingExternalLoginRepository pending, SessionService sessions,
                                 PasswordEncoder encoder, Clock clock) {
        this.accounts = accounts;
        this.identities = identities;
        this.pending = pending;
        this.sessions = sessions;
        this.encoder = encoder;
        this.clock = clock;
        dummyHash = encoder.encode(UUID.randomUUID().toString());
    }

    @Transactional
    public SessionGrant login(LoginRequest request) { return sessions.create(credentials(request).getId()); }

    public SessionGrant refresh(String raw) {
        var result = sessions.rotate(raw);
        if (result.failure() != null) throw result.failure();
        return result.grant();
    }

    @Transactional
    public GoogleResult google(String verifiedSubject) {
        var existing = identities.findByProviderAndProviderSubject(GOOGLE, verifiedSubject);
        if (existing.isPresent()) return new GoogleResult(sessions.create(existing.get().getAccount().getId()), null);
        var challenge = pending.saveAndFlush(new PendingExternalLogin(verifiedSubject, clock.instant()));
        return new GoogleResult(null, challenge.getId());
    }

    @Transactional
    public SessionGrant link(UUID pendingId, LoginRequest request) {
        if (pendingId == null) throw new AuthFailure(UNAUTHORIZED, PENDING_EXPIRED);
        var challenge = pending.lockById(pendingId).filter(p -> p.isValid(clock.instant()))
                .orElseThrow(() -> new AuthFailure(UNAUTHORIZED, PENDING_EXPIRED));
        Account account = credentials(request);
        if (identities.findByProviderAndProviderSubject(GOOGLE, challenge.getProviderSubject()).isPresent()
                || identities.existsByAccountIdAndProvider(account.getId(), GOOGLE))
            throw new AuthFailure(CONFLICT, GOOGLE_CONFLICT);
        identities.saveAndFlush(new ExternalIdentity(account, challenge.getProviderSubject(), clock.instant()));
        SessionGrant grant = sessions.create(account.getId());
        challenge.consume(clock.instant());
        return grant;
    }

    private Account credentials(LoginRequest request) {
        var account = accounts.lockByLoginNameNorm(request.loginName());
        boolean matches;
        try { matches = encoder.matches(request.password(), account.map(Account::getPasswordHash).orElse(dummyHash)); }
        catch (IllegalArgumentException _) { matches = false; }
        if (account.isEmpty() || !matches) throw new AuthFailure(UNAUTHORIZED, INVALID_CREDENTIALS);
        SessionService.requireActive(account.get());
        return account.get();
    }

    public record GoogleResult(SessionGrant grant, UUID pendingId) {
        @Override public String toString() { return "GoogleResult[redacted]"; }
    }
}
