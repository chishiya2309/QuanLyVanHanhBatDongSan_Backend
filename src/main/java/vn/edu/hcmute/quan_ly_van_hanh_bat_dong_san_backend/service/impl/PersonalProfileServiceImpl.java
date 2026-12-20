package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AccountRole;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.ProfileFailure;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.validation.*;
import java.util.Map;
import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.ProfileMessages.*;

@Service
@RequiredArgsConstructor
@Slf4j
public class PersonalProfileServiceImpl implements PersonalProfileService {
    private final ProfileTransactionService transactions;
    private final ProfileImageStorageService images;
    private final ProfilePatchValidator patches;
    private final ProfileImageValidator imageValidator;

    @Override public PersonalProfileResponse getCurrentProfile() {
        var snapshot = transactions.read(principal());
        if (snapshot.data() instanceof HostProfileResponse host && snapshot.logoObjectKey() != null) {
            try {
                return host.withLogoUrl(images.presign(snapshot.logoObjectKey()));
            } catch (RuntimeException failure) {
                log.warn("Profile logo presign unavailable on read: profileId={} exceptionType={}",
                        snapshot.profileId(), failure.getClass().getSimpleName());
                return host.withLogoUrl(null);
            }
        }
        return snapshot.data();
    }

    @Override public PersonalProfileResponse updateCurrentProfile(ProfileUpdateRequest request, MultipartFile logo, Map<String, String> targets) {
        var principal = principal();
        if (principal.role() == AccountRole.CUSTOMER || !targets.isEmpty()) throw new ProfileFailure(HttpStatus.FORBIDDEN, FORBIDDEN);
        var patch = patches.validate(request, principal.role());
        var before = transactions.read(principal);
        if (logo != null && !(patch instanceof HostProfileUpdateRequest))
            throw new ProfileFailure(HttpStatus.BAD_REQUEST, FIELD_PROTECTED, Map.of("logo", FIELD_PROTECTED));
        if (logo != null && ((HostProfileUpdateRequest) patch).removeLogo())
            throw new ProfileFailure(HttpStatus.BAD_REQUEST, IMAGE_FAILURE, Map.of("logo", IMAGE_FAILURE));
        String key = logo == null ? null : images.upload(before.profileId(), imageValidator.validate(logo));
        try {
            return transactions.update(principal, patch, key).data();
        } catch (RuntimeException failure) {
            compensate(key);
            if (failure instanceof ProfileFailure expected) throw expected;
            log.error("Profile save failed: exceptionType={}", failure.getClass().getSimpleName());
            throw persistenceFailure(failure);
        }
    }

    private Principal principal() {
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated() || !(authentication.getPrincipal() instanceof SessionIdentity identity))
            throw new ProfileFailure(HttpStatus.UNAUTHORIZED, SESSION_INVALID);
        return identity.principal();
    }

    private void compensate(String key) {
        if (key == null) return;
        try {
            if (!transactions.isLogoReferenced(key)) images.deleteUnreferenced(key);
        } catch (RuntimeException failure) {
            log.warn("Profile image cleanup deferred: exceptionType={}", failure.getClass().getSimpleName());
        }
    }

    private ProfileFailure persistenceFailure(RuntimeException failure) {
        for (Throwable cause = failure; cause != null; cause = cause.getCause()) {
            if (cause instanceof org.hibernate.exception.ConstraintViolationException violation
                    && "23505".equals(violation.getSQLState()) && "uk_hosts_business_phone".equals(violation.getConstraintName()))
                return new ProfileFailure(HttpStatus.CONFLICT, PHONE_DUPLICATE, Map.of("phoneNumber", PHONE_DUPLICATE));
        }
        return new ProfileFailure(HttpStatus.INTERNAL_SERVER_ERROR, SAVE_FAILURE);
    }
}
