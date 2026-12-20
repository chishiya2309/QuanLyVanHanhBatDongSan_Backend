package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.ProfileFailure;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.ProfileTransactionService;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.ProfileImageStorageService;
import org.springframework.http.HttpStatus;
import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AccountRole.*;
import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.ProfileMessages.*;

@Service
@RequiredArgsConstructor
@Slf4j
public class ProfileTransactionServiceImpl implements ProfileTransactionService {
    private final AdminProfileRepository admins;
    private final HostRepository hosts;
    private final CustomerRepository customers;
    private final ProfileImageStorageService images;

    @Override @Transactional(readOnly = true)
    public ProfileSnapshot read(Principal principal) {
        return switch (principal.role()) {
            case ADMIN -> snapshot(admins.findByAccountId(principal.accountId()).orElseThrow(this::missing));
            case HOST -> snapshot(hosts.findByAccountId(principal.accountId()).orElseThrow(this::missing));
            case CUSTOMER -> snapshot(customers.findByAccountId(principal.accountId()).orElseThrow(this::missing));
        };
    }

    @Override @Transactional(rollbackFor = Exception.class)
    public ProfileSnapshot update(Principal principal, PersonalProfilePatch patch, String newLogoKey) {
        if (principal.role() == ADMIN && patch instanceof AdminProfileUpdateRequest(
                PatchField<String> fullName, PatchField<String> phoneNumber
        )) {
            var profile = admins.lockByAccountId(principal.accountId()).orElseThrow(this::missing);
            profile.updatePersonalDetails(fullName.orElse(profile.getFullName()), phoneNumber.orElse(profile.getPhoneNumber()));
            return snapshot(profile);
        }
        if (principal.role() == HOST && patch instanceof HostProfileUpdateRequest(
                PatchField<String> businessName, PatchField<String> phoneNumber, PatchField<String> officeAddress,
                boolean removeLogo
        )) {
            var profile = hosts.lockByAccountId(principal.accountId()).orElseThrow(this::missing);
            String phone = phoneNumber.orElse(profile.getBusinessPhone());
            if (hosts.existsByBusinessPhoneAndIdNot(phone, profile.getId()))
                throw new ProfileFailure(HttpStatus.CONFLICT, PHONE_DUPLICATE, java.util.Map.of("phoneNumber", PHONE_DUPLICATE));
            profile.updatePersonalDetails(businessName.orElse(profile.getBusinessName()), phone,
                    officeAddress.orElse(profile.getOfficeAddress()));
            if (newLogoKey != null) profile.replaceLogo(newLogoKey);
            else if (removeLogo) profile.removeLogo();
            var result = snapshot(profile);
            if (result.logoObjectKey() == null) return result;
            String signedUrl = presignOnUpdate(result.profileId(), result.logoObjectKey(), newLogoKey != null);
            return new ProfileSnapshot(result.profileId(),
                    ((HostProfileResponse) result.data()).withLogoUrl(signedUrl), result.logoObjectKey());
        }
        throw new ProfileFailure(org.springframework.http.HttpStatus.FORBIDDEN,
                vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.ProfileMessages.FORBIDDEN);
    }

    @Override @Transactional(readOnly = true)
    public boolean isLogoReferenced(String objectKey) { return hosts.existsByLogoObjectKey(objectKey); }

    private ProfileSnapshot snapshot(AdminProfile profile) {
        return new ProfileSnapshot(profile.getId(), new AdminProfileResponse(ADMIN, profile.getFullName(), profile.getPhoneNumber(), profile.getEmail()), null);
    }
    private ProfileSnapshot snapshot(Host profile) {
        return new ProfileSnapshot(profile.getId(), new HostProfileResponse(HOST, profile.getBusinessName(), profile.getBusinessPhone(),
                profile.getBusinessEmail(), profile.getOfficeAddress(), profile.getLogoUrl()), profile.getLogoObjectKey());
    }
    private ProfileSnapshot snapshot(Customer profile) {
        return new ProfileSnapshot(profile.getId(), new CustomerProfileResponse(CUSTOMER, profile.getFullName(), profile.getPhone(), profile.getEmail(),
                profile.getIdentityType(), profile.getIdentityNo(), profile.getBirthDate(), profile.getAddress()), null);
    }
    private String presignOnUpdate(java.util.UUID profileId, String objectKey, boolean logoJustUploaded) {
        if (logoJustUploaded) return images.presign(objectKey);
        try {
            return images.presign(objectKey);
        } catch (RuntimeException failure) {
            log.warn("Existing profile logo presign unavailable after text update: profileId={} exceptionType={}",
                    profileId, failure.getClass().getSimpleName());
            return null;
        }
    }

    private ProfileFailure missing() { return new ProfileFailure(HttpStatus.NOT_FOUND, NOT_FOUND); }
}
