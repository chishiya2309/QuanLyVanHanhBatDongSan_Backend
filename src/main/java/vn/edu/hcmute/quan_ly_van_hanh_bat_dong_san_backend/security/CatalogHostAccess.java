package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.security;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.context.SecurityContextHolder;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AccountRole;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.CatalogFailure;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.Host;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.SessionIdentity;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.AccountRepository;
import java.util.Objects;
import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.CatalogMessages.*;

/** Invoked within application service transactions; generic ADMIN authorization is insufficient. */
public final class CatalogHostAccess {
    public static Host requireHost(AccountRepository accounts) {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || !(auth.getPrincipal() instanceof SessionIdentity identity)
                || identity.sessionId() == null || identity.principal() == null || identity.principal().accountId() == null)
            throw new CatalogFailure(HttpStatus.UNAUTHORIZED, SESSION_INVALID);
        var principal = identity.principal();
        if (principal.role() != AccountRole.HOST || principal.hostId() == null) throw new CatalogFailure(HttpStatus.FORBIDDEN, FORBIDDEN);
        var account = accounts.findById(principal.accountId()).orElseThrow(() -> new CatalogFailure(HttpStatus.UNAUTHORIZED, SESSION_INVALID));
        if (!account.canLogin()) throw new CatalogFailure(HttpStatus.UNAUTHORIZED, SESSION_INVALID);
        if (account.getRole() != AccountRole.HOST || account.getHostProfile() == null
                || !Objects.equals(account.getHostProfile().getId(), principal.hostId()))
            throw new CatalogFailure(HttpStatus.FORBIDDEN, FORBIDDEN);
        return account.getHostProfile();
    }
    private CatalogHostAccess() {}
}
