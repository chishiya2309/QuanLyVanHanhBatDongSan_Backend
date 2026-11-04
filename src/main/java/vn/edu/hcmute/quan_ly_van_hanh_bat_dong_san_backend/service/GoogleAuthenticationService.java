package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.AuthFailure;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.VerifiedGoogleIdentity;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.*;
import java.time.Clock;
import java.util.UUID;
import static org.springframework.http.HttpStatus.*;
import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AuthMessages.*;
import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.ExternalAuthProvider.GOOGLE;

@Service
@RequiredArgsConstructor
public class GoogleAuthenticationService {
    private final AccountRepository accounts;
    private final ExternalIdentityRepository identities;
    private final PendingExternalLoginRepository pending;
    private final SessionService sessions;
    private final AuthorizationService authorization;
    private final Clock clock;

    @Transactional
    public GoogleResult google(VerifiedGoogleIdentity identity) {
        var linked = identities.findByProviderAndProviderSubject(GOOGLE, identity.subject());
        if (linked.isPresent()) return new GoogleResult(sessions.create(linked.get().getAccount().getId()), null);
        if (!identity.authoritativeEmail()) throw new AuthFailure(FORBIDDEN, GOOGLE_EMAIL_UNSUPPORTED);
        var existing = accounts.lockByLoginNameNorm(identity.email());
        if (existing.isPresent()) {
            var account = existing.get();
            SessionService.requireActive(account);
            authorization.principal(account);
            if (identities.existsByAccountIdAndProvider(account.getId(), GOOGLE)) throw new AuthFailure(CONFLICT, GOOGLE_CONFLICT);
            if (account.getEmailVerifiedAt() != null) {
                identities.saveAndFlush(new ExternalIdentity(account, identity.subject(), clock.instant()));
                return new GoogleResult(sessions.create(account.getId()), null);
            }
        }
        var challenge = pending.saveAndFlush(new PendingExternalLogin(identity, existing.map(Account::getId).orElse(null), clock.instant()));
        return new GoogleResult(null, challenge.getId());
    }

    public record GoogleResult(SessionGrant grant, UUID pendingId) {
        @Override public String toString() { return "GoogleResult[redacted]"; }
    }
}
