package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl;

import jakarta.validation.Validator;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AccountRole;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AccountStatus;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.CustomerAccountMessages;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.LoginIdentifierNormalizer;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.ProvisionCustomerAccountRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.ResetCustomerAccountPasswordRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.CustomerAccountResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.CustomerFailure;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.Account;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.Customer;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.Host;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.AccountRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.AuthSessionRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.CustomerRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.PasswordResetTokenRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.security.CustomerHostAccess;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.CustomerAccountService;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class CustomerAccountServiceImpl implements CustomerAccountService {
    private final CustomerRepository customerRepository;
    private final AccountRepository accountRepository;
    private final AuthSessionRepository authSessionRepository;
    private final PasswordResetTokenRepository passwordResetTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final Clock clock;
    private final Validator validator;

    @Override
    public CustomerAccountResponse getAccount(UUID customerId) {
        Host host = CustomerHostAccess.requireHost(authSessionRepository, clock);
        Customer customer = customerRepository.findByIdAndHostId(customerId, host.getId())
                .orElseThrow(() -> new CustomerFailure(HttpStatus.NOT_FOUND, CustomerAccountMessages.NOT_FOUND));
        return CustomerAccountResponse.from(customer);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public CustomerAccountResponse provisionAccount(UUID customerId, ProvisionCustomerAccountRequest request) {
        Host host = CustomerHostAccess.requireHost(authSessionRepository, clock);
        validateProvisionRequest(request);

        Customer customer = customerRepository.lockByIdAndHostId(customerId, host.getId())
                .orElseThrow(() -> new CustomerFailure(HttpStatus.NOT_FOUND, CustomerAccountMessages.NOT_FOUND));

        if (customer.getAccount() != null) {
            throw new CustomerFailure(HttpStatus.CONFLICT, CustomerAccountMessages.ALREADY_HAS_ACCOUNT);
        }

        if (!Objects.equals(customer.getVersion(), request.customerVersion())) {
            throw new CustomerFailure(HttpStatus.CONFLICT, CustomerAccountMessages.CUSTOMER_STALE,
                    Map.of("customerVersion", CustomerAccountMessages.CUSTOMER_STALE));
        }

        String normalizedPhone = LoginIdentifierNormalizer.tryNormalizeVietnamesePhone(request.email());
        boolean isPhone = normalizedPhone != null;
        String loginName = isPhone ? normalizedPhone : request.email().trim();
        String loginNameNorm = loginName.toLowerCase(Locale.ROOT);
        String duplicateMessage = isPhone ? CustomerAccountMessages.PHONE_DUPLICATE : CustomerAccountMessages.EMAIL_DUPLICATE;

        if (accountRepository.existsByLoginNameNorm(loginNameNorm)) {
            throw new CustomerFailure(HttpStatus.CONFLICT, duplicateMessage,
                    Map.of("email", duplicateMessage));
        }

        String hash = passwordEncoder.encode(request.password());
        Account account = new Account(loginName, hash, AccountRole.CUSTOMER);
        account = accountRepository.save(account);

        customer.linkAccount(account);
        try {
            customerRepository.saveAndFlush(customer);
        } catch (DataIntegrityViolationException ex) {
            if (ex.getMessage() != null && ex.getMessage().contains("uk_accounts_login_name_norm")) {
                throw new CustomerFailure(HttpStatus.CONFLICT, duplicateMessage,
                        Map.of("email", duplicateMessage));
            }
            throw ex;
        }

        return CustomerAccountResponse.from(customer);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public CustomerAccountResponse lockAccount(UUID customerId) {
        Host host = CustomerHostAccess.requireHost(authSessionRepository, clock);
        Customer customer = customerRepository.lockByIdAndHostId(customerId, host.getId())
                .orElseThrow(() -> new CustomerFailure(HttpStatus.NOT_FOUND, CustomerAccountMessages.NOT_FOUND));

        Account account = customer.getAccount();
        if (account == null) {
            throw new CustomerFailure(HttpStatus.CONFLICT, CustomerAccountMessages.NO_ACCOUNT);
        }

        Account lockedAccount = accountRepository.lockById(account.getId())
                .orElseThrow(() -> new CustomerFailure(HttpStatus.INTERNAL_SERVER_ERROR, CustomerAccountMessages.WRONG_ROLE));

        if (lockedAccount.getRole() != AccountRole.CUSTOMER) {
            throw new CustomerFailure(HttpStatus.INTERNAL_SERVER_ERROR, CustomerAccountMessages.WRONG_ROLE);
        }

        if (lockedAccount.getStatus() == AccountStatus.LOCKED) {
            throw new CustomerFailure(HttpStatus.CONFLICT, CustomerAccountMessages.ALREADY_LOCKED);
        }

        lockedAccount.lock();
        accountRepository.saveAndFlush(lockedAccount);

        Instant now = clock.instant();
        authSessionRepository.lockActiveByAccountId(lockedAccount.getId()).forEach(session -> session.revoke(now));
        authSessionRepository.flush();

        return CustomerAccountResponse.from(customer);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public CustomerAccountResponse unlockAccount(UUID customerId) {
        Host host = CustomerHostAccess.requireHost(authSessionRepository, clock);
        Customer customer = customerRepository.lockByIdAndHostId(customerId, host.getId())
                .orElseThrow(() -> new CustomerFailure(HttpStatus.NOT_FOUND, CustomerAccountMessages.NOT_FOUND));

        Account account = customer.getAccount();
        if (account == null) {
            throw new CustomerFailure(HttpStatus.CONFLICT, CustomerAccountMessages.NO_ACCOUNT);
        }

        Account lockedAccount = accountRepository.lockById(account.getId())
                .orElseThrow(() -> new CustomerFailure(HttpStatus.INTERNAL_SERVER_ERROR, CustomerAccountMessages.WRONG_ROLE));

        if (lockedAccount.getRole() != AccountRole.CUSTOMER) {
            throw new CustomerFailure(HttpStatus.INTERNAL_SERVER_ERROR, CustomerAccountMessages.WRONG_ROLE);
        }

        if (lockedAccount.getStatus() == AccountStatus.ACTIVE) {
            throw new CustomerFailure(HttpStatus.CONFLICT, CustomerAccountMessages.ALREADY_ACTIVE);
        }

        lockedAccount.unlock();
        accountRepository.saveAndFlush(lockedAccount);

        return CustomerAccountResponse.from(customer);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public CustomerAccountResponse resetPassword(UUID customerId, ResetCustomerAccountPasswordRequest request) {
        Host host = CustomerHostAccess.requireHost(authSessionRepository, clock);
        validateResetPasswordRequest(request);

        Customer customer = customerRepository.lockByIdAndHostId(customerId, host.getId())
                .orElseThrow(() -> new CustomerFailure(HttpStatus.NOT_FOUND, CustomerAccountMessages.NOT_FOUND));

        Account account = customer.getAccount();
        if (account == null) {
            throw new CustomerFailure(HttpStatus.CONFLICT, CustomerAccountMessages.NO_ACCOUNT);
        }

        Account lockedAccount = accountRepository.lockById(account.getId())
                .orElseThrow(() -> new CustomerFailure(HttpStatus.INTERNAL_SERVER_ERROR, CustomerAccountMessages.WRONG_ROLE));

        if (lockedAccount.getRole() != AccountRole.CUSTOMER) {
            throw new CustomerFailure(HttpStatus.INTERNAL_SERVER_ERROR, CustomerAccountMessages.WRONG_ROLE);
        }

        lockedAccount.changePassword(passwordEncoder.encode(request.password()));
        accountRepository.saveAndFlush(lockedAccount);

        Instant now = clock.instant();
        authSessionRepository.lockActiveByAccountId(lockedAccount.getId()).forEach(session -> session.revoke(now));
        authSessionRepository.flush();
        passwordResetTokenRepository.invalidateAllUnused(lockedAccount.getId(), now);

        return CustomerAccountResponse.from(customer);
    }

    private void validateResetPasswordRequest(ResetCustomerAccountPasswordRequest request) {
        if (request == null) {
            throw CustomerFailure.validation(Map.of());
        }
        var errors = new LinkedHashMap<String, String>();
        validatePasswordFields(request.password(), request.confirmPassword(), errors);
        if (!errors.isEmpty()) {
            throw CustomerFailure.validation(errors);
        }
    }

    private void validateProvisionRequest(ProvisionCustomerAccountRequest request) {
        if (request == null) {
            throw CustomerFailure.validation(Map.of());
        }
        var errors = new LinkedHashMap<String, String>();

        String email = request.email();
        if (email == null || email.isBlank()) {
            errors.put("email", CustomerAccountMessages.EMAIL_REQUIRED);
        } else {
            String trimmed = email.trim();
            boolean validPhone = LoginIdentifierNormalizer.isValidVietnamesePhone(trimmed);
            if (!validPhone && (trimmed.length() > 255 || !isValidEmail(trimmed))) {
                errors.put("email", CustomerAccountMessages.EMAIL_INVALID_FORMAT);
            }
        }

        validatePasswordFields(request.password(), request.confirmPassword(), errors);

        if (request.customerVersion() == null || request.customerVersion() < 0) {
            errors.put("customerVersion", "Version hồ sơ Customer phải là số nguyên không âm");
        }

        if (!errors.isEmpty()) {
            throw CustomerFailure.validation(errors);
        }
    }

    private void validatePasswordFields(String password, String confirmPassword, Map<String, String> errors) {
        if (password == null || password.isEmpty()) {
            errors.put("password", CustomerAccountMessages.PASSWORD_REQUIRED);
        } else {
            int codePoints = password.codePointCount(0, password.length());
            if (codePoints < 8) {
                errors.put("password", CustomerAccountMessages.PASSWORD_TOO_SHORT);
            } else if (password.getBytes(StandardCharsets.UTF_8).length > 72) {
                errors.put("password", CustomerAccountMessages.PASSWORD_TOO_LONG);
            }
        }

        if (confirmPassword == null || confirmPassword.isEmpty()) {
            errors.put("confirmPassword", CustomerAccountMessages.CONFIRM_PASSWORD_REQUIRED);
        } else if (password != null && !password.equals(confirmPassword)) {
            errors.put("confirmPassword", CustomerAccountMessages.PASSWORD_CONFIRMATION_MISMATCH);
        }
    }

    private boolean isValidEmail(String email) {
        if (email == null || email.isBlank() || email.contains(" ") || email.length() > 255) return false;
        return validator.validateValue(Customer.class, "email", email).isEmpty()
                && email.matches("^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$");
    }
}
