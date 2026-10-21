package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service;

import org.springframework.stereotype.Service;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.Account;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.AuthFailure;
import java.util.Objects;
import static org.springframework.http.HttpStatus.FORBIDDEN;
import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AuthMessages.*;

@Service
public class AuthorizationService {
    public Principal principal(Account account) {
        return switch (account.getRole()) {
            case ADMIN -> new Principal(account.getId(), account.getRole(), null, null);
            case HOST -> {
                if (account.getHostProfile() == null) throw new AuthFailure(FORBIDDEN, PROFILE_MISSING);
                yield new Principal(account.getId(), account.getRole(), account.getHostProfile().getId(), null);
            }
            case CUSTOMER -> {
                var customer = account.getCustomerProfile();
                if (customer == null || customer.getHost() == null) throw new AuthFailure(FORBIDDEN, PROFILE_MISSING);
                yield new Principal(account.getId(), account.getRole(), customer.getHost().getId(), customer.getId());
            }
        };
    }

    public void require(Principal principal, ResourceScope resource) {
        if (principal == null || principal.accountId() == null || principal.role() == null || resource == null)
            throw new AuthFailure(FORBIDDEN, ACCESS_DENIED);
        boolean permitted = switch (principal.role()) {
            case ADMIN -> true;
            case HOST -> principal.hostId() != null && Objects.equals(principal.hostId(), resource.hostId());
            case CUSTOMER -> principal.hostId() != null && principal.customerId() != null
                    && Objects.equals(principal.hostId(), resource.hostId())
                    && Objects.equals(principal.customerId(), resource.customerId());
        };
        if (!permitted) throw new AuthFailure(FORBIDDEN, ACCESS_DENIED);
    }

    public ScopedQuery scopedQuery(Principal principal) {
        if (principal == null || principal.accountId() == null || principal.role() == null)
            throw new AuthFailure(FORBIDDEN, ACCESS_DENIED);
        if (principal.role() != vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AccountRole.ADMIN)
            require(principal, new ResourceScope(principal.hostId(), principal.customerId()));
        return new ScopedQuery(principal.hostId(), principal.customerId(), null, 0, 20);
    }
}
