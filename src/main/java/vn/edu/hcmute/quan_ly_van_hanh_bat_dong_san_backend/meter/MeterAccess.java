package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.meter;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.context.SecurityContextHolder;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AccountRole;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.SessionIdentity;
import org.springframework.jdbc.core.JdbcTemplate;
import java.time.Clock;
import java.util.*;

@Component @RequiredArgsConstructor
public class MeterAccess {
    private final JdbcTemplate jdbc;
    private final Clock clock;
    public record Actor(UUID hostId,UUID accountId) {}
    public Actor require() {
        var auth=SecurityContextHolder.getContext().getAuthentication();
        if(auth==null || !auth.isAuthenticated() || !(auth.getPrincipal() instanceof SessionIdentity i) || i.principal()==null || i.sessionId()==null)
            throw new MeterFailure(HttpStatus.UNAUTHORIZED,"SESSION_INVALID","Phiên đăng nhập không hợp lệ");
        var p=i.principal();
        if(p.role()!=AccountRole.HOST || p.hostId()==null) throw new MeterFailure(HttpStatus.FORBIDDEN,"FORBIDDEN","Chỉ Host được truy cập");
        // Read scalar persisted state on every call. EntityManager.find may reuse the session/account
        // loaded before a blocking lock, hiding a revocation or account lock committed while waiting.
        var state=jdbc.query("""
            select s.account_id,s.revoked_at,s.expires_at,s.absolute_expires_at,a.status,a.role,h.id host_id
            from auth_sessions s join accounts a on a.id=s.account_id
            left join hosts h on h.account_id=a.id where s.id=?
            """,(r,n)->new SessionState(r.getObject("account_id",UUID.class),r.getTimestamp("revoked_at")!=null,
                r.getTimestamp("expires_at").toInstant(),r.getTimestamp("absolute_expires_at").toInstant(),
                r.getString("status"),r.getString("role"),r.getObject("host_id",UUID.class)),i.sessionId());
        if(state.size()!=1) throw new MeterFailure(HttpStatus.UNAUTHORIZED,"SESSION_INVALID","Phiên đăng nhập không hợp lệ");
        var s=state.getFirst(); var now=clock.instant();
        if(s.revoked() || !now.isBefore(s.expires()) || !now.isBefore(s.absoluteExpires()) || !"ACTIVE".equals(s.status()) || !Objects.equals(s.accountId(),p.accountId()))
            throw new MeterFailure(HttpStatus.UNAUTHORIZED,"SESSION_INVALID","Phiên đăng nhập không hợp lệ");
        if(!"HOST".equals(s.role()) || !Objects.equals(s.hostId(),p.hostId()))
            throw new MeterFailure(HttpStatus.FORBIDDEN,"FORBIDDEN","Không có quyền trong phạm vi yêu cầu");
        return new Actor(p.hostId(),p.accountId());
    }
    private record SessionState(UUID accountId,boolean revoked,java.time.Instant expires,java.time.Instant absoluteExpires,
            String status,String role,UUID hostId) {}
}
