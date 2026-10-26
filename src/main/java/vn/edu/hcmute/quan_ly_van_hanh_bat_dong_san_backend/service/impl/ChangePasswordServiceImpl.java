package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl;

import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AccountStatus;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.ChangePasswordMessages;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.ChangePasswordRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.ChangePasswordFailure;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.Account;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.AuthSession;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.AccountRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.AuthSessionRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.ChangePasswordService;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class ChangePasswordServiceImpl implements ChangePasswordService {
    private final AccountRepository accounts;
    private final AuthSessionRepository sessions;
    private final PasswordEncoder passwordEncoder;
    private final Clock clock;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void changePassword(UUID accountId, ChangePasswordRequest request) {
        if (accountId == null) {
            throw new ChangePasswordFailure(HttpStatus.UNAUTHORIZED, ChangePasswordMessages.SESSION_INVALID);
        }

        Account account = accounts.findById(accountId)
                .orElseThrow(() -> new ChangePasswordFailure(HttpStatus.UNAUTHORIZED, ChangePasswordMessages.SESSION_INVALID));

        if (account.getStatus() != AccountStatus.ACTIVE || !account.canLogin()) {
            throw new ChangePasswordFailure(HttpStatus.FORBIDDEN, ChangePasswordMessages.ACCOUNT_NOT_ALLOWED);
        }

        if (!passwordEncoder.matches(request.currentPassword(), account.getPasswordHash())) {
            throw new ChangePasswordFailure(HttpStatus.BAD_REQUEST, ChangePasswordMessages.CURRENT_PASSWORD_INCORRECT,
                    Map.of("currentPassword", ChangePasswordMessages.CURRENT_PASSWORD_INCORRECT));
        }

        if (request.newPassword().length() < 8) {
            throw new ChangePasswordFailure(HttpStatus.BAD_REQUEST, ChangePasswordMessages.NEW_PASSWORD_MIN_LENGTH,
                    Map.of("newPassword", ChangePasswordMessages.NEW_PASSWORD_MIN_LENGTH));
        }

        if (request.newPassword().getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new ChangePasswordFailure(HttpStatus.BAD_REQUEST, ChangePasswordMessages.NEW_PASSWORD_MAX_BYTES,
                    Map.of("newPassword", ChangePasswordMessages.NEW_PASSWORD_MAX_BYTES));
        }

        if (!request.newPassword().equals(request.confirmPassword())) {
            throw new ChangePasswordFailure(HttpStatus.BAD_REQUEST, ChangePasswordMessages.CONFIRM_PASSWORD_MISMATCH,
                    Map.of("confirmPassword", ChangePasswordMessages.CONFIRM_PASSWORD_MISMATCH));
        }

        String newHash = passwordEncoder.encode(request.newPassword());
        account.changePassword(newHash);
        accounts.save(account);

        Instant now = clock.instant();
        List<AuthSession> activeSessions = sessions.lockActiveByAccountId(accountId);
        for (AuthSession session : activeSessions) {
            session.revoke(now);
        }
        sessions.saveAll(activeSessions);
        sessions.flush();
    }
}
