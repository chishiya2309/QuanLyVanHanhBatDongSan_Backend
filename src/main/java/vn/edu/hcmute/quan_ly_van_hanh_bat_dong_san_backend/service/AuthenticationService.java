package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.LoginRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.AuthFailure;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.*;
import java.util.UUID;
import static org.springframework.http.HttpStatus.*;
import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AuthMessages.*;

@Service
public class AuthenticationService {
    private final AccountRepository accounts;
    private final SessionService sessions;
    private final PasswordEncoder encoder;
    private final String dummyHash;

    public AuthenticationService(AccountRepository accounts, SessionService sessions, PasswordEncoder encoder) {
        this.accounts = accounts;
        this.sessions = sessions;
        this.encoder = encoder;
        dummyHash = encoder.encode(UUID.randomUUID().toString());
    }

    @Transactional
    public SessionGrant login(LoginRequest request) { return sessions.create(credentials(request).getId()); }

    public SessionGrant refresh(String raw) {
        var result = sessions.rotate(raw);
        if (result.failure() != null) throw result.failure();
        return result.grant();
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

}
