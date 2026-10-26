package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.ResetPasswordRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.*;
import java.util.Locale;

@Service
@RequiredArgsConstructor
@Slf4j
public class PasswordResetServiceImpl implements PasswordResetService {
    private final PasswordResetTransactionService transactions;
    private final PasswordResetEmailService email;

    @Override public void requestReset(String address) {
        try {
            transactions.issue(address.trim().toLowerCase(Locale.ROOT))
                    .ifPresent(issued -> email.send(issued.recipient(), issued.token()));
        } catch (RuntimeException failure) {
            log.warn("Password reset request could not be processed: exceptionType={}", failure.getClass().getSimpleName());
        }
    }

    @Override public void validateToken(String token) { transactions.validateToken(token); }
    @Override public void reset(ResetPasswordRequest request) { transactions.reset(request); }
}
