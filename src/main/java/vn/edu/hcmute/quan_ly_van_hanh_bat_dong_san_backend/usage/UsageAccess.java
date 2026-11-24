package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.usage;

import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AccountRole;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.SessionIdentity;

import java.time.Clock;
import java.util.Objects;
import java.util.UUID;

@Component
@RequiredArgsConstructor
public class UsageAccess {
    private final JdbcTemplate jdbc;
    private final Clock clock;

    public record Actor(UUID hostId, UUID accountId) {}

    public Actor require() {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || !(auth.getPrincipal() instanceof SessionIdentity i) || i.principal() == null || i.sessionId() == null) {
            throw new UsageFailure(HttpStatus.UNAUTHORIZED, "SESSION_INVALID", "Phiên đăng nhập đã hết hạn hoặc không hợp lệ. Vui lòng đăng nhập lại.");
        }
        var p = i.principal();
        if (p.role() != AccountRole.HOST || p.hostId() == null) {
            throw new UsageFailure(HttpStatus.FORBIDDEN, "FORBIDDEN", "Chỉ Host mới có quyền truy cập chức năng này.");
        }

        var state = jdbc.query("""
            select s.account_id, s.revoked_at, s.expires_at, s.absolute_expires_at, a.status, a.role, h.id as host_id
            from auth_sessions s 
            join accounts a on a.id = s.account_id
            left join hosts h on h.account_id = a.id 
            where s.id = ?
            """, (r, n) -> new SessionState(
                r.getObject("account_id", UUID.class),
                r.getTimestamp("revoked_at") != null,
                r.getTimestamp("expires_at").toInstant(),
                r.getTimestamp("absolute_expires_at").toInstant(),
                r.getString("status"),
                r.getString("role"),
                r.getObject("host_id", UUID.class)
            ), i.sessionId());

        if (state.size() != 1) {
            throw new UsageFailure(HttpStatus.UNAUTHORIZED, "SESSION_INVALID", "Phiên đăng nhập đã hết hạn hoặc không hợp lệ. Vui lòng đăng nhập lại.");
        }
        var s = state.getFirst();
        var now = clock.instant();
        if (s.revoked() || !now.isBefore(s.expires()) || !now.isBefore(s.absoluteExpires()) || !"ACTIVE".equals(s.status()) || !Objects.equals(s.accountId(), p.accountId())) {
            throw new UsageFailure(HttpStatus.UNAUTHORIZED, "SESSION_INVALID", "Phiên đăng nhập đã hết hạn hoặc không hợp lệ. Vui lòng đăng nhập lại.");
        }
        if (!"HOST".equals(s.role()) || !Objects.equals(s.hostId(), p.hostId())) {
            throw new UsageFailure(HttpStatus.FORBIDDEN, "FORBIDDEN", "Không có quyền trong phạm vi yêu cầu.");
        }
        return new Actor(p.hostId(), p.accountId());
    }

    private record SessionState(UUID accountId, boolean revoked, java.time.Instant expires, java.time.Instant absoluteExpires, String status, String role, UUID hostId) {}
}
