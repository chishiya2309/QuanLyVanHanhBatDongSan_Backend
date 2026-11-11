package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.security;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.context.SecurityContextHolder;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AccountRole;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.CustomerFailure;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.Host;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.SessionIdentity;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.AuthSessionRepository;
import java.time.Clock;
import java.util.Objects;
import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.CustomerMessages.*;

public final class CustomerHostAccess {
    /** Validates the persisted session even when application services are called directly. */
    public static Host requireHost(AuthSessionRepository sessions, Clock clock) {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || !(auth.getPrincipal() instanceof SessionIdentity identity)
                || identity.sessionId() == null || identity.principal() == null || identity.principal().accountId() == null)
            throw new CustomerFailure(HttpStatus.UNAUTHORIZED, SESSION_INVALID);
        var principal = identity.principal();
        if (principal.role() != AccountRole.HOST || principal.hostId() == null)
            throw new CustomerFailure(HttpStatus.FORBIDDEN, FORBIDDEN);
        var session = sessions.findById(identity.sessionId()).orElseThrow(() -> new CustomerFailure(HttpStatus.UNAUTHORIZED, SESSION_INVALID));
        var account = session.getAccount();
        if (!session.isValid(clock.instant()) || !account.canLogin() || !Objects.equals(account.getId(), principal.accountId()))
            throw new CustomerFailure(HttpStatus.UNAUTHORIZED, SESSION_INVALID);
        if (account.getRole() != AccountRole.HOST || account.getHostProfile() == null
                || !Objects.equals(account.getHostProfile().getId(), principal.hostId()))
            throw new CustomerFailure(HttpStatus.FORBIDDEN, FORBIDDEN);
        return account.getHostProfile();
    }
    private CustomerHostAccess() {}
}
