package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.security;

import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.AuthSessionRepository;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AccountRole;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.SessionIdentity;
import java.time.Clock;
import java.util.Objects;
import java.util.UUID;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.FundingFailure;

@Component @RequiredArgsConstructor
public class FundingAccess {
    private final AuthSessionRepository sessions;
    private final Clock clock;
    public UUID requireHost() {
        return requireHostIdentity().principal().hostId();
    }

    public SessionIdentity requireHostIdentity() {
        var auth=SecurityContextHolder.getContext().getAuthentication();
        if(auth==null || !auth.isAuthenticated() || !(auth.getPrincipal() instanceof SessionIdentity i)
                || i.principal()==null || i.sessionId()==null) throw unauthorized();
        var p=i.principal();
        if(p.role()!=AccountRole.HOST || p.hostId()==null)
            throw new FundingFailure(HttpStatus.FORBIDDEN,"FORBIDDEN","Chỉ Host có quyền quản lý nguồn tiền");
        // Read persisted state, even if Hibernate has cached an earlier AuthSession in this transaction.
        var owner=sessions.findValidHostId(i.sessionId(),p.accountId(),clock.instant()).orElseThrow(FundingAccess::unauthorized);
        if(!Objects.equals(owner,p.hostId()))
            throw new FundingFailure(HttpStatus.FORBIDDEN,"FORBIDDEN","Không có quyền quản lý nguồn tiền");
        return i;
    }
    private static FundingFailure unauthorized() {
        return new FundingFailure(HttpStatus.UNAUTHORIZED,"SESSION_INVALID","Phiên đăng nhập đã hết hạn hoặc không hợp lệ. Vui lòng đăng nhập lại.");
    }
}
