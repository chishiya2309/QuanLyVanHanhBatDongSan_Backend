package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl;

import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.HostRegistrationService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AccountRole;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.HostRegistrationRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.DuplicateResourceException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.FieldValidationException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.Account;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.Host;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.BrandInfo;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.AccountRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.HostRepository;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.RegistrationMessages.*;

@Service
@RequiredArgsConstructor
@Slf4j
public class HostRegistrationServiceImpl implements HostRegistrationService {
    private final AccountRepository accounts;
    private final HostRepository hosts;
    private final PasswordEncoder passwordEncoder;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void register(HostRegistrationRequest request) {
        if (!request.password().equals(request.confirmPassword())) {
            throw new FieldValidationException("confirmPassword", PASSWORD_MISMATCH);
        }
        if (request.password().getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new FieldValidationException("password", LONG_PASSWORD);
        }
        checkDuplicates(request);
        Account account = new Account(request.email(), passwordEncoder.encode(request.password()), AccountRole.HOST);
        account = accounts.saveAndFlush(account);
        Host host = new Host(account, new BrandInfo(request.fullName(), null, request.phoneNumber(), request.email(), null));
        hosts.saveAndFlush(host);
        log.info("Host registration persisted: accountId={}, hostId={}", account.getId(), host.getId());
    }

    private void checkDuplicates(HostRegistrationRequest request) {
        Map<String, String> errors = new LinkedHashMap<>();
        if (hosts.existsByEmailIgnoreCase(request.email()) || accounts.existsByLoginNameNorm(request.email())) {
            errors.put("email", DUPLICATE_EMAIL);
        }
        if (hosts.existsByPhoneNumber(request.phoneNumber())) {
            errors.put("phoneNumber", DUPLICATE_PHONE);
        }
        if (!errors.isEmpty()) {
            throw new DuplicateResourceException(errors);
        }
    }
}
