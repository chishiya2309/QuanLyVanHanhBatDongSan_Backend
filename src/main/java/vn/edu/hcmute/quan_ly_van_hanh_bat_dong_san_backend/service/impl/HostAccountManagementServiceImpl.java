package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl;

import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AccountRole;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AccountStatus;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.HostAccountFailure;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.Account;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.Host;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.SessionIdentity;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.AccountRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.AuthSessionRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.HostAccountManagementService;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.ProfileImageStorageService;
import java.time.Clock;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.HostAccountMessages.*;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class HostAccountManagementServiceImpl implements HostAccountManagementService {
    private final AccountRepository accounts;
    private final AuthSessionRepository sessions;
    private final ProfileImageStorageService images;
    private final Clock clock;

    @Override public List<HostAccountSummaryResponse> listHosts() {
        requireAdmin();
        return accounts.findHostAccounts(AccountRole.HOST).stream().map(account ->
                new HostAccountSummaryResponse(account.getId(), account.getLoginName(),
                        account.getHostProfile() == null ? null : account.getHostProfile().getBusinessName(),
                        account.getStatus(), account.getCreatedAt())).toList();
    }

    @Override public HostAccountDetailResponse getHost(UUID accountId) {
        requireAdmin();
        Account account = accounts.findById(accountId).orElseThrow(() -> new HostAccountFailure(HttpStatus.NOT_FOUND, NOT_FOUND));
        Host host = requireHost(account);
        String logo = logoUrl(host);
        return new HostAccountDetailResponse(account.getId(), account.getLoginName(), host.getBusinessName(),
                account.getStatus(), account.getCreatedAt(), host.getOfficeAddress(), host.getBusinessPhone(),
                host.getBusinessEmail(), logo);
    }

    @Override @Transactional(rollbackFor = Exception.class)
    public void lockHost(UUID accountId) {
        Account account = lockTarget(accountId);
        if (account.getStatus() == AccountStatus.LOCKED) throw new HostAccountFailure(HttpStatus.CONFLICT, ALREADY_LOCKED);
        account.lock();
        var now = clock.instant();
        sessions.lockActiveByAccountId(accountId).forEach(session -> session.revoke(now));
    }

    @Override @Transactional(rollbackFor = Exception.class)
    public void unlockHost(UUID accountId) {
        Account account = lockTarget(accountId);
        if (account.getStatus() == AccountStatus.ACTIVE) throw new HostAccountFailure(HttpStatus.CONFLICT, ALREADY_ACTIVE);
        account.unlock();
    }

    private Account lockTarget(UUID accountId) {
        requireAdmin();
        Account account = accounts.lockById(accountId).orElseThrow(() -> new HostAccountFailure(HttpStatus.NOT_FOUND, NOT_FOUND));
        requireHost(account);
        return account;
    }

    private Host requireHost(Account account) {
        if (account.getRole() != AccountRole.HOST) throw new HostAccountFailure(HttpStatus.BAD_REQUEST, WRONG_ROLE);
        Host host = account.getHostProfile();
        if (host == null || !Objects.equals(account.getId(), host.getAccount().getId()))
            throw new HostAccountFailure(HttpStatus.CONFLICT, PROFILE_MISSING);
        return host;
    }

    private void requireAdmin() {
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()
                || !(authentication.getPrincipal() instanceof SessionIdentity identity)
                || identity.sessionId() == null || identity.principal() == null || identity.principal().accountId() == null)
            throw new HostAccountFailure(HttpStatus.UNAUTHORIZED, SESSION_INVALID);
        if (identity.principal().role() != AccountRole.ADMIN) throw new HostAccountFailure(HttpStatus.FORBIDDEN, FORBIDDEN);
    }

    private String logoUrl(Host host) {
        if (host.getLogoObjectKey() == null) return host.getLogoUrl();
        try { return images.presign(host.getLogoObjectKey()); }
        catch (RuntimeException ignored) { throw new HostAccountFailure(HttpStatus.INTERNAL_SERVER_ERROR, DETAIL_FAILURE); }
    }
}
