package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AccountRole;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.DuplicateResourceException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.BrandInfo;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.*;
import java.util.LinkedHashMap;
import java.util.Map;
import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.RegistrationMessages.*;

/** Shared persistence for UC01 and Google onboarding; callers own the transaction. */
@Service
@RequiredArgsConstructor
public class HostAccountCreator {
    private final AccountRepository accounts;
    private final HostRepository hosts;
    private final CatalogProvisioningService catalog;

    @Transactional(propagation = Propagation.MANDATORY)
    public Account create(String email, String fullName, String phone, String passwordHash) {
        Map<String, String> errors = new LinkedHashMap<>();
        if (accounts.existsByLoginNameNorm(email) || hosts.existsByEmailIgnoreCase(email)) errors.put("email", DUPLICATE_EMAIL);
        if (hosts.existsByPhoneNumber(phone)) errors.put("phoneNumber", DUPLICATE_PHONE);
        if (!errors.isEmpty()) throw new DuplicateResourceException(errors);
        Account account = accounts.saveAndFlush(new Account(email, passwordHash, AccountRole.HOST));
        Host host = hosts.saveAndFlush(new Host(account, new BrandInfo(fullName, null, phone, email, null)));
        catalog.provisionDefaults(host);
        return account;
    }
}
