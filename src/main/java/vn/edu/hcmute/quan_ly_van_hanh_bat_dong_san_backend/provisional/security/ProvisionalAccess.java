package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.provisional.security;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AccountRole;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.SessionIdentity;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.provisional.exception.ProvisionalChargeException;
import java.time.*;
import java.util.*;

@Component @RequiredArgsConstructor
public class ProvisionalAccess {
    public static final ZoneId ZONE=ZoneId.of("Asia/Ho_Chi_Minh");
    private final JdbcTemplate jdbc;
    private final Clock clock;
    public record Actor(UUID accountId, UUID hostId, UUID customerId, AccountRole role) {}
    public Actor require(AccountRole role) {
        var auth=SecurityContextHolder.getContext().getAuthentication();
        if(auth==null || !auth.isAuthenticated() || !(auth.getPrincipal() instanceof SessionIdentity identity)
                || identity.principal()==null || identity.sessionId()==null) throw ProvisionalChargeException.session();
        var p=identity.principal();
        if(p.accountId()==null || p.role()==null) throw ProvisionalChargeException.session();
        var states=jdbc.query("""
            select s.account_id,s.revoked_at,s.expires_at,s.absolute_expires_at,a.status,a.role,
                h.id host_id,customer.id customer_id,customer.host_id customer_host_id
            from auth_sessions s join accounts a on a.id=s.account_id
            left join hosts h on h.account_id=a.id
            left join customers customer on customer.account_id=a.id where s.id=?
            """,(r,n)->new State(r.getObject("account_id",UUID.class),r.getTimestamp("revoked_at")!=null,
                r.getTimestamp("expires_at").toInstant(),r.getTimestamp("absolute_expires_at").toInstant(),
                r.getString("status"),r.getString("role"),r.getObject("host_id",UUID.class),
                r.getObject("customer_id",UUID.class),r.getObject("customer_host_id",UUID.class)),identity.sessionId());
        if(states.size()!=1) throw ProvisionalChargeException.session();
        var s=states.getFirst(); var now=clock.instant();
        if(s.revoked || !now.isBefore(s.expires) || !now.isBefore(s.absoluteExpires) || !"ACTIVE".equals(s.status)
                || !Objects.equals(s.account,p.accountId()) || !Objects.equals(s.role,p.role().name()))
            throw ProvisionalChargeException.session();
        UUID host=role==AccountRole.HOST?s.host:s.customerHost;
        if(p.role()!=role || host==null || !Objects.equals(host,p.hostId())
                || role==AccountRole.CUSTOMER && (s.customer==null || !Objects.equals(s.customer,p.customerId())))
            throw ProvisionalChargeException.denied();
        return new Actor(s.account,host,role==AccountRole.CUSTOMER?s.customer:null,role);
    }
    public LocalDate today() { return clock.instant().atZone(ZONE).toLocalDate(); }
    private record State(UUID account,boolean revoked,Instant expires,Instant absoluteExpires,String status,
                         String role,UUID host,UUID customer,UUID customerHost) {}
}
