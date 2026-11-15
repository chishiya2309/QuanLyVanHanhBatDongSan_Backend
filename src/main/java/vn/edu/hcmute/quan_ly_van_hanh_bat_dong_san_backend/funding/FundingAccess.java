package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.funding;

import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AccountRole;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.SessionIdentity;
import java.time.Clock;
import java.sql.Timestamp;
import java.util.Objects;
import java.util.UUID;

@Component @RequiredArgsConstructor
public class FundingAccess {
    private final JdbcTemplate jdbc;
    private final Clock clock;
    public UUID requireHost() {
        var auth=SecurityContextHolder.getContext().getAuthentication();
        if(auth==null || !auth.isAuthenticated() || !(auth.getPrincipal() instanceof SessionIdentity i)
                || i.principal()==null || i.sessionId()==null) throw unauthorized();
        var p=i.principal();
        if(p.role()!=AccountRole.HOST || p.hostId()==null)
            throw new FundingFailure(HttpStatus.FORBIDDEN,"FORBIDDEN","Chỉ Host có quyền quản lý nguồn tiền");
        // Read persisted state, even if Hibernate has cached an earlier AuthSession in this transaction.
        var owners=jdbc.query("""
            select h.id from auth_sessions s join accounts a on a.id=s.account_id
            join hosts h on h.account_id=a.id
            where s.id=? and a.id=? and a.role='HOST' and a.status='ACTIVE'
              and s.revoked_at is null and s.expires_at>? and s.absolute_expires_at>?
            """,(r,n)->r.getObject(1,UUID.class),i.sessionId(),p.accountId(),Timestamp.from(clock.instant()),Timestamp.from(clock.instant()));
        if(owners.isEmpty()) throw unauthorized();
        if(!Objects.equals(owners.getFirst(),p.hostId()))
            throw new FundingFailure(HttpStatus.FORBIDDEN,"FORBIDDEN","Không có quyền quản lý nguồn tiền");
        return p.hostId();
    }
    private static FundingFailure unauthorized() {
        return new FundingFailure(HttpStatus.UNAUTHORIZED,"SESSION_INVALID","Phiên đăng nhập đã hết hạn hoặc không hợp lệ. Vui lòng đăng nhập lại.");
    }
}
