package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl;

import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.ResetPasswordRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.PasswordResetFailure;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.Account;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.PasswordResetToken;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.PasswordResetTransactionService;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.RefreshTokens;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.PasswordResetMessages.*;

@Service
@RequiredArgsConstructor
public class PasswordResetTransactionServiceImpl implements PasswordResetTransactionService {
    private final AccountRepository accounts;
    private final PasswordResetTokenRepository resetTokens;
    private final AuthSessionRepository sessions;
    private final RefreshTokens secrets;
    private final PasswordEncoder encoder;
    private final Clock clock;

    @Override @Transactional(rollbackFor = Exception.class)
    public Optional<IssuedReset> issue(String email) {
        return accounts.lockByLoginNameNorm(email).filter(Account::canLogin).map(account -> {
            String raw = secrets.generate();
            resetTokens.saveAndFlush(new PasswordResetToken(account, secrets.hash(raw), clock.instant()));
            return new IssuedReset(account.getLoginNameNorm(), raw);
        });
    }

    @Override @Transactional(readOnly = true)
    public void validateToken(String raw) {
        if (!secrets.isWellFormed(raw)) throw new PasswordResetFailure(LINK_INVALID);
        PasswordResetToken token = resetTokens.findByTokenHash(secrets.hash(raw))
                .orElseThrow(() -> new PasswordResetFailure(LINK_INVALID));
        if (!token.isValid(clock.instant()) || !token.getAccount().canLogin())
            throw new PasswordResetFailure(LINK_INVALID);
    }

    @Override @Transactional(rollbackFor = Exception.class)
    public void reset(ResetPasswordRequest request) {
        validatePassword(request);
        String hash = tokenHash(request.token());
        var accountId = resetTokens.findAccountIdByTokenHash(hash)
                .orElseThrow(() -> new PasswordResetFailure(REQUEST_INVALID));
        Account account = accounts.lockById(accountId)
                .orElseThrow(() -> new PasswordResetFailure(REQUEST_INVALID));
        PasswordResetToken token = resetTokens.lockByTokenHash(hash)
                .orElseThrow(() -> new PasswordResetFailure(REQUEST_INVALID));
        if (!token.isValid(clock.instant()) || !account.canLogin()) throw new PasswordResetFailure(REQUEST_INVALID);
        // BCrypt can take time; recheck expiry after hashing while both rows remain locked.
        String newHash = encoder.encode(request.newPassword());
        var now = clock.instant();
        if (!token.isValid(now) || !account.canLogin()) throw new PasswordResetFailure(REQUEST_INVALID);
        account.changePassword(newHash);
        account.verifyEmail(now);
        token.consume(now);
        resetTokens.invalidateUnused(accountId, token.getId(), now);
        sessions.lockActiveByAccountId(accountId).forEach(session -> session.revoke(now));
        sessions.flush();
    }

    private String tokenHash(String raw) {
        if (!secrets.isWellFormed(raw)) throw new PasswordResetFailure(REQUEST_INVALID);
        return secrets.hash(raw);
    }

    private void validatePassword(ResetPasswordRequest request) {
        Map<String, String> errors = new LinkedHashMap<>();
        if (request.newPassword() == null || request.newPassword().isBlank())
            errors.put("newPassword", NEW_PASSWORD_REQUIRED);
        if (request.confirmPassword() == null || request.confirmPassword().isBlank())
            errors.put("confirmPassword", CONFIRM_PASSWORD_REQUIRED);
        if (!errors.isEmpty()) throw fieldFailure(errors);
        if (request.newPassword().length() < 8) errors.put("newPassword", MIN_LENGTH);
        else if (request.newPassword().getBytes(StandardCharsets.UTF_8).length > 72)
            errors.put("newPassword", MAX_BYTES);
        if (!request.newPassword().equals(request.confirmPassword())) errors.put("confirmPassword", MISMATCH);
        if (!errors.isEmpty()) throw fieldFailure(errors);
    }

    private PasswordResetFailure fieldFailure(Map<String, String> errors) {
        return new PasswordResetFailure(HttpStatus.BAD_REQUEST, errors.values().iterator().next(), errors);
    }
}
