package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.GoogleOnboardingPurpose;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.GoogleOnboardingResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.AuthFailure;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.*;
import java.time.Clock;
import java.util.*;
import static org.springframework.http.HttpStatus.*;
import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AuthMessages.*;
import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.ExternalAuthProvider.GOOGLE;
import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.GoogleOnboardingPurpose.*;

@Service
@RequiredArgsConstructor
public class GoogleOnboardingTransactions {
    private final PendingExternalLoginRepository pending;
    private final AccountRepository accounts;
    private final ExternalIdentityRepository identities;
    private final AuthSessionRepository sessions;
    private final PasswordResetTokenRepository resets;
    private final HostAccountCreator creator;
    private final SessionService sessionService;
    private final AuthorizationService authorization;
    private final Clock clock;

    @Transactional(readOnly = true)
    public GoogleOnboardingResponse context(UUID id) {
        var p = valid(id, false);
        return new GoogleOnboardingResponse(p.getId(), p.getPurpose(), p.getEmail(), p.getSuggestedName(), p.getExpiresAt());
    }

    @Transactional(readOnly = true)
    public Preparation prepare(UUID id, GoogleOnboardingPurpose purpose) {
        var p = valid(id, false);
        requirePurpose(p, purpose);
        if (purpose == REGISTER_HOST) return new Preparation(null);
        var account = accounts.findById(p.getTargetAccountId()).orElseThrow(() -> new AuthFailure(CONFLICT, GOOGLE_RESTART));
        checkTarget(p, account);
        return new Preparation(account.getPasswordHash());
    }

    @Transactional
    public SessionGrant register(UUID id, GoogleRegisterRequest request, String passwordHash) {
        var p = valid(id, true);
        requirePurpose(p, REGISTER_HOST);
        requireUnlinked(p);
        if (accounts.existsByLoginNameNorm(p.getEmail())) throw new AuthFailure(CONFLICT, GOOGLE_RESTART);
        var account = creator.create(p.getEmail(), request.fullName(), request.phoneNumber(), passwordHash);
        account.verifyEmail(clock.instant());
        return finish(p, account);
    }

    @Transactional
    public SessionGrant setPassword(UUID id, String newHash, Preparation preparation) {
        var p = valid(id, true);
        requirePurpose(p, SET_PASSWORD);
        var account = accounts.lockById(p.getTargetAccountId()).orElseThrow(() -> new AuthFailure(CONFLICT, GOOGLE_RESTART));
        checkTarget(p, account);
        requireUnlinked(p);
        if (account.getEmailVerifiedAt() != null || !Objects.equals(account.getPasswordHash(), preparation.oldHash()))
            throw new AuthFailure(CONFLICT, GOOGLE_RESTART);
        if (identities.existsByAccountIdAndProvider(account.getId(), GOOGLE)) throw new AuthFailure(CONFLICT, GOOGLE_CONFLICT);
        account.changePassword(newHash);
        var now = clock.instant();
        account.verifyEmail(now);
        resets.invalidateAllUnused(account.getId(), now);
        sessions.lockActiveByAccountId(account.getId()).forEach(s -> s.revoke(now));
        return finish(p, account);
    }

    @Transactional
    public void cancel(UUID id) {
        if (id != null) pending.lockById(id).ifPresent(p -> { if (p.getConsumedAt() == null) p.consume(clock.instant()); });
    }

    private SessionGrant finish(PendingExternalLogin p, Account account) {
        identities.saveAndFlush(new ExternalIdentity(account, p.getProviderSubject(), clock.instant()));
        var grant = sessionService.create(account.getId());
        if (!p.isValid(clock.instant())) throw new AuthFailure(UNAUTHORIZED, PENDING_EXPIRED);
        p.consume(clock.instant());
        return grant;
    }

    private PendingExternalLogin valid(UUID id, boolean lock) {
        if (id == null) throw new AuthFailure(UNAUTHORIZED, PENDING_EXPIRED);
        return (lock ? pending.lockById(id) : pending.findById(id)).filter(p -> p.isValid(clock.instant()))
                .orElseThrow(() -> new AuthFailure(UNAUTHORIZED, PENDING_EXPIRED));
    }
    private void requirePurpose(PendingExternalLogin p, GoogleOnboardingPurpose purpose) {
        if (p.getPurpose() != purpose) throw new AuthFailure(CONFLICT, GOOGLE_FLOW_CHANGED);
    }
    private void requireUnlinked(PendingExternalLogin p) {
        if (identities.findByProviderAndProviderSubject(GOOGLE, p.getProviderSubject()).isPresent()) throw new AuthFailure(CONFLICT, GOOGLE_CONFLICT);
    }
    private void checkTarget(PendingExternalLogin p, Account a) {
        if (!a.getLoginNameNorm().equals(p.getEmail())) throw new AuthFailure(CONFLICT, GOOGLE_RESTART);
        SessionService.requireActive(a);
        authorization.principal(a);
    }
    public record Preparation(String oldHash) {
        @Override public String toString() { return "Preparation[redacted]"; }
    }
}
