# Mã nguồn UC01 Đăng ký tài khoản Host

Bản mã đầy đủ của các lớp liên quan đã tích hợp trong dự án hiện tại. Hợp đồng API và ví dụ JSON tại [UC01-register-host.md](UC01-register-host.md).

Account chỉ lưu dữ liệu xác thực. Hồ sơ đăng ký dùng các trường businessName, businessEmail, businessPhone hiện có trên Host. Mật khẩu giữ nguyên; số điện thoại theo cú pháp E.164. Service là interface, phần xử lý đặt trong service/impl.

## 1 Entity và Enum

### common/AccountRole.java

```java
package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common;

public enum AccountRole {
    ADMIN, HOST, CUSTOMER
}
```

### common/AccountStatus.java

```java
package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common;

public enum AccountStatus {
    ACTIVE, LOCKED
}
```

### model/Account.java

```java
package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.OneToOne;
import jakarta.persistence.PostLoad;
import jakarta.persistence.PostPersist;
import jakarta.persistence.Transient;
import org.springframework.data.domain.Persistable;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AccountRole;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AccountStatus;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.ProfileInfo;

import java.time.Instant;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;

@Entity
@Table(name = "accounts", uniqueConstraints =
        @UniqueConstraint(name = "uk_accounts_login_name_norm", columnNames = "login_name_norm"))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Account implements Persistable<UUID> {
    @Transient
    private boolean newEntity = true;

    @Override
    @JsonIgnore
    public boolean isNew() {
        return newEntity;
    }

    @PostLoad
    @PostPersist
    private void markPersisted() {
        newEntity = false;
    }

    @Id
    @Column(nullable = false, updatable = false)
    private UUID id = UUID.randomUUID();

    @NotBlank
    @Column(name = "login_name", nullable = false, updatable = false)
    private String loginName;

    @NotBlank
    @Column(name = "login_name_norm", nullable = false, updatable = false)
    private String loginNameNorm;

    @NotBlank
    @JsonIgnore
    @Column(name = "password_hash", nullable = false)
    private String passwordHash;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false)
    private AccountRole role;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private AccountStatus status = AccountStatus.ACTIVE;

    @NotNull
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    @JsonIgnore
    @OneToOne(mappedBy = "account")
    private Host hostProfile;

    @JsonIgnore
    @OneToOne(mappedBy = "account")
    private Customer customerProfile;

    public Account(String loginName, String passwordHash, AccountRole role) {
        this.loginName = ModelValues.requiredText(loginName, "loginName");
        this.loginNameNorm = this.loginName.toLowerCase(Locale.ROOT);
        this.passwordHash = ModelValues.requiredText(passwordHash, "passwordHash");
        this.role = Objects.requireNonNull(role, "role");
    }

    /** Compatibility constructor; profile data is owned by Host or Customer. */
    public Account(String loginName, String passwordHash, AccountRole role, ProfileInfo info) {
        this(loginName, passwordHash, role);
        updateProfile(info);
    }

    public boolean canLogin() {
        return status == AccountStatus.ACTIVE;
    }

    public void updateProfile(ProfileInfo info) {
        Objects.requireNonNull(info, "info");
        ModelValues.requiredText(info.fullName(), "fullName");
        ModelValues.requiredText(info.email(), "email");
    }

    public void changePassword(String hash) {
        passwordHash = ModelValues.requiredText(hash, "passwordHash");
    }

    public void lock() {
        status = AccountStatus.LOCKED;
    }

    public void unlock() {
        status = AccountStatus.ACTIVE;
    }

    void attachHost(Host host) {
        if (role != AccountRole.HOST || customerProfile != null) {
            throw new IllegalArgumentException("Only a HOST account can have a Host profile");
        }
        if (hostProfile != null && !hostProfile.getId().equals(host.getId())) {
            throw new IllegalStateException("Account already has a Host profile");
        }
        hostProfile = host;
    }

    void attachCustomer(Customer customer) {
        if (role != AccountRole.CUSTOMER || hostProfile != null) {
            throw new IllegalArgumentException("Only a CUSTOMER account can have a Customer profile");
        }
        if (customerProfile != null && !customerProfile.getId().equals(customer.getId())) {
            throw new IllegalStateException("Account already has a Customer profile");
        }
        customerProfile = customer;
    }
}
```

### model/Host.java

```java
package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OneToOne;
import jakarta.persistence.PostLoad;
import jakarta.persistence.PostPersist;
import jakarta.persistence.Transient;
import org.springframework.data.domain.Persistable;
import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.BrandInfo;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.Locale;
import java.util.UUID;

@Entity
@Table(name = "hosts", uniqueConstraints = {
        @UniqueConstraint(name = "uk_hosts_business_email", columnNames = "business_email"),
        @UniqueConstraint(name = "uk_hosts_business_phone", columnNames = "business_phone")})
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Host implements Persistable<UUID> {
    @Transient
    private boolean newEntity = true;

    @Override
    @JsonIgnore
    public boolean isNew() {
        return newEntity;
    }

    @PostLoad
    @PostPersist
    private void markPersisted() {
        newEntity = false;
    }

    @Id
    @Column(nullable = false, updatable = false)
    private UUID id = UUID.randomUUID();

    @NotBlank
    @Column(name = "business_name", nullable = false)
    private String businessName;

    @Column(name = "office_address", columnDefinition = "text")
    private String officeAddress;

    @NotBlank
    @Column(name = "business_phone", nullable = false, length = 16)
    private String businessPhone;

    @Email
    @NotBlank
    @Column(name = "business_email", nullable = false, length = 254)
    private String businessEmail;

    @Column(name = "logo_url", columnDefinition = "text")
    private String logoUrl;

    @NotNull
    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "account_id", nullable = false, unique = true, updatable = false)
    private Account account;

    @OneToMany(mappedBy = "host", fetch = FetchType.LAZY)
    private List<Customer> customers = new ArrayList<>();

    public Host(Account account, BrandInfo info) {
        Objects.requireNonNull(account, "account");
        updateBrand(info);
        account.attachHost(this);
        this.account = account;
    }

    public void updateBrand(BrandInfo info) {
        Objects.requireNonNull(info, "info");
        businessName = ModelValues.requiredText(info.businessName(), "businessName");
        officeAddress = ModelValues.optionalText(info.officeAddress());
        businessPhone = ModelValues.optionalText(info.phone());
        businessEmail = ModelValues.optionalText(info.email());
        if (businessEmail != null) {
            businessEmail = businessEmail.toLowerCase(Locale.ROOT);
        }
        logoUrl = ModelValues.optionalText(info.logoUrl());
    }

    public List<Customer> getCustomers() {
        return Collections.unmodifiableList(customers);
    }

    void addCustomer(Customer customer) {
        if (!customer.getHost().getId().equals(getId())) {
            throw new IllegalArgumentException("Customer belongs to another Host");
        }
        if (customers.stream().noneMatch(existing -> existing.getId().equals(customer.getId()))) {
            customers.add(customer);
        }
    }
}
```

## 2 DTO và Validation

### common/RegistrationMessages.java

```java
package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common;

public final class RegistrationMessages {
    public static final String SUCCESS = "Đăng ký tài khoản Host thành công";
    public static final String FAILURE = "Đăng ký không thành công. Vui lòng thử lại sau";
    public static final String INVALID = "Thông tin đăng ký không hợp lệ";
    public static final String DUPLICATE = "Thông tin đăng ký đã tồn tại";
    public static final String FULL_NAME_REQUIRED = "Vui lòng nhập họ và tên";
    public static final String EMAIL_REQUIRED = "Vui lòng nhập email";
    public static final String PHONE_REQUIRED = "Vui lòng nhập số điện thoại";
    public static final String PASSWORD_REQUIRED = "Vui lòng nhập mật khẩu";
    public static final String CONFIRM_PASSWORD_REQUIRED = "Vui lòng nhập xác nhận mật khẩu";
    public static final String INVALID_EMAIL = "Email không đúng định dạng";
    public static final String INVALID_PHONE = "Số điện thoại không hợp lệ";
    public static final String SHORT_PASSWORD = "Mật khẩu phải có tối thiểu 8 ký tự";
    public static final String PASSWORD_MISMATCH = "Xác nhận mật khẩu không trùng khớp";
    public static final String DUPLICATE_EMAIL = "Email đã được đăng ký";
    public static final String DUPLICATE_PHONE = "Số điện thoại đã được đăng ký";
    public static final String LONG_PASSWORD = "Mật khẩu không được vượt quá 72 byte UTF-8";

    private RegistrationMessages() {
    }
}
```

### controller/request/HostRegistrationRequest.java

```java
package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.Locale;
import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.RegistrationMessages.*;

public record HostRegistrationRequest(
        @NotBlank(message = FULL_NAME_REQUIRED)
        @Size(max = 255, message = "Họ và tên không được vượt quá 255 ký tự")
        @Schema(example = "Nguyễn Văn An") String fullName,
        @NotBlank(message = EMAIL_REQUIRED)
        @Email(message = INVALID_EMAIL)
        @Size(max = 254, message = INVALID_EMAIL)
        @Schema(example = "host@example.com") String email,
        @NotBlank(message = PHONE_REQUIRED)
        @Pattern(regexp = "^\\+[1-9][0-9]{1,14}$", message = INVALID_PHONE)
        @Schema(description = "E.164: dấu + và tối đa 15 chữ số, bao gồm mã quốc gia", example = "+84901234567")
        String phoneNumber,
        @NotBlank(message = PASSWORD_REQUIRED)
        @Size(min = 8, message = SHORT_PASSWORD)
        @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
        @Schema(accessMode = Schema.AccessMode.WRITE_ONLY, minLength = 8, format = "password") String password,
        @NotBlank(message = CONFIRM_PASSWORD_REQUIRED)
        @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
        @Schema(accessMode = Schema.AccessMode.WRITE_ONLY, format = "password") String confirmPassword) {

    public HostRegistrationRequest {
        fullName = fullName == null ? null : fullName.trim();
        email = email == null ? null : email.trim().toLowerCase(Locale.ROOT);
        phoneNumber = phoneNumber == null ? null : phoneNumber.trim();
    }

    @Override
    public String toString() {
        return "HostRegistrationRequest[redacted]";
    }
}
```

### controller/response/ApiResponse.java

```java
package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
@JsonInclude(JsonInclude.Include.ALWAYS)
public class ApiResponse<T> {
    private final int status;
    private final String message;
    private final T data;
}
```

### controller/response/HostRegistrationResponse.java

```java
package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response;

import io.swagger.v3.oas.annotations.media.Schema;
import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.RegistrationMessages.SUCCESS;

@Schema(description = "Kết quả đăng ký Host, không chứa dữ liệu tài khoản hoặc mật khẩu")
public final class HostRegistrationResponse extends ApiResponse<Void> {
    public HostRegistrationResponse() {
        super(201, SUCCESS, null);
    }
}
```

### exception/ErrorResponse.java

```java
package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception;

import lombok.Getter;
import lombok.Setter;
import com.fasterxml.jackson.annotation.JsonFormat;

import java.util.Date;
import java.util.Map;

@Getter
@Setter
public class ErrorResponse {
    @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "yyyy-MM-dd'T'HH:mm:ss.SSSXXX", timezone = "UTC")
    private Date timestamp;
    private int status;
    private String path;
    private String error;
    private String message;
    private Map<String, String> fieldErrors = Map.of();
}
```

## 3 Repository

### repository/AccountRepository.java

```java
package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.Account;
import java.util.UUID;

public interface AccountRepository extends JpaRepository<Account, UUID> {
    boolean existsByLoginNameNorm(String loginNameNorm);
}
```

### repository/HostRepository.java

```java
package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.Host;
import java.util.UUID;

public interface HostRepository extends JpaRepository<Host, UUID> {
    @Query("select (count(h) > 0) from Host h where lower(h.businessEmail) = lower(:email)")
    boolean existsByEmailIgnoreCase(@Param("email") String email);

    @Query("select (count(h) > 0) from Host h where h.businessPhone = :phoneNumber")
    boolean existsByPhoneNumber(@Param("phoneNumber") String phoneNumber);
}
```

## 4 Service interface và implementation

### service/HostRegistrationService.java

```java
package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service;

import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.HostRegistrationRequest;

public interface HostRegistrationService {
    void register(HostRegistrationRequest request);
}
```

### service/impl/HostRegistrationServiceImpl.java

```java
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
```

## 5 Controller Security và Exception Handling

### controller/AuthController.java

```java
package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.HostRegistrationRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.HostRegistrationResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.ErrorResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.HostRegistrationService;

@RestController
@RequestMapping("/api/v1/auth")
@RequiredArgsConstructor
@Tag(name = "Authentication", description = "Đăng ký và xác thực tài khoản")
public class AuthController {
    private final HostRegistrationService registration;

    @PostMapping("/register-host")
    @SecurityRequirements
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Đăng ký tài khoản Host", description = "UC01 / FC-01-01. Tạo Account HOST ACTIVE và hồ sơ Host trong cùng transaction. Không yêu cầu OTP.")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Đăng ký tài khoản Host thành công",
                    content = @Content(schema = @Schema(implementation = HostRegistrationResponse.class))),
            @ApiResponse(responseCode = "400", description = "Dữ liệu không hợp lệ",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "409", description = "Email hoặc số điện thoại đã được đăng ký",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "500", description = "Đăng ký không thành công. Vui lòng thử lại sau",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))})
    public HostRegistrationResponse registerHost(@Valid @RequestBody HostRegistrationRequest request) {
        registration.register(request);
        return new HostRegistrationResponse();
    }
}
```

### config/SecurityConfig.java

```java
package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.http.HttpMethod;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

@Configuration
public class SecurityConfig {

    private static final String[] SWAGGER_WHITELIST = {
            "/swagger-ui/**",
            "/v3/api-docs/**",
            "/swagger-resources/**",
            "/swagger-ui.html",
            "/webjars/**"
    };

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder(12);
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
                .csrf(AbstractHttpConfigurer::disable)
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(SWAGGER_WHITELIST).permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/v1/auth/register-host").permitAll()
                        .requestMatchers("/user/add").permitAll()
                        .anyRequest().authenticated()
                );
        return http.build();
    }
}
```

### exception/FieldValidationException.java

```java
package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception;

import java.util.Map;
import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.RegistrationMessages.INVALID;

public class FieldValidationException extends RuntimeException {
    private final Map<String, String> fieldErrors;

    public FieldValidationException(String field, String message) {
        super(INVALID);
        this.fieldErrors = Map.of(field, message);
    }

    public Map<String, String> getFieldErrors() {
        return fieldErrors;
    }
}
```

### exception/DuplicateResourceException.java

```java
package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception;

import java.util.Map;
import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.RegistrationMessages.DUPLICATE;

public class DuplicateResourceException extends RuntimeException {
    private final Map<String, String> fieldErrors;

    public DuplicateResourceException(Map<String, String> fieldErrors) {
        super(fieldErrors.size() == 1 ? fieldErrors.values().iterator().next() : DUPLICATE);
        this.fieldErrors = Map.copyOf(fieldErrors);
    }

    public Map<String, String> getFieldErrors() {
        return fieldErrors;
    }
}
```

### exception/GlobalExceptionHandling.java

```java
package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception;

import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import jakarta.validation.ConstraintViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.InternalAuthenticationServiceException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.context.request.WebRequest;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;
import org.springframework.web.servlet.NoHandlerFoundException;

import java.util.Date;
import java.util.Map;
import java.util.LinkedHashMap;
import java.util.Comparator;
import java.util.Locale;
import org.springframework.validation.FieldError;
import lombok.extern.slf4j.Slf4j;
import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.RegistrationMessages.*;

import static org.springframework.http.HttpStatus.BAD_REQUEST;
import static org.springframework.http.HttpStatus.CONFLICT;
import static org.springframework.http.HttpStatus.FORBIDDEN;
import static org.springframework.http.HttpStatus.INTERNAL_SERVER_ERROR;
import static org.springframework.http.HttpStatus.NOT_FOUND;
import static org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE;
import static org.springframework.http.HttpStatus.UNAUTHORIZED;
import static org.springframework.http.MediaType.APPLICATION_JSON_VALUE;

@RestControllerAdvice
@Slf4j
public class GlobalExceptionHandling {

    @ExceptionHandler(MethodArgumentNotValidException.class)
    @org.springframework.web.bind.annotation.ResponseStatus(HttpStatus.BAD_REQUEST)
    public ErrorResponse handleInvalidBody(MethodArgumentNotValidException exception, WebRequest request) {
        Map<String, String> errors = new LinkedHashMap<>();
        exception.getBindingResult().getFieldErrors().stream()
                .sorted(Comparator.comparingInt((FieldError error) -> "NotBlank".equals(error.getCode()) ? 0 : 1)
                        .thenComparing(FieldError::getField)
                        .thenComparing(error -> String.valueOf(error.getDefaultMessage())))
                .forEach(error -> errors.putIfAbsent(error.getField(), error.getDefaultMessage()));
        return fieldError(BAD_REQUEST, INVALID, errors, request);
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    @org.springframework.web.bind.annotation.ResponseStatus(HttpStatus.BAD_REQUEST)
    public ErrorResponse handleUnreadableBody(HttpMessageNotReadableException exception, WebRequest request) {
        return fieldError(BAD_REQUEST, INVALID, Map.of(), request);
    }

    @ExceptionHandler(FieldValidationException.class)
    @org.springframework.web.bind.annotation.ResponseStatus(HttpStatus.BAD_REQUEST)
    public ErrorResponse handleFieldValidation(FieldValidationException exception, WebRequest request) {
        return fieldError(BAD_REQUEST, exception.getMessage(), exception.getFieldErrors(), request);
    }

    @ExceptionHandler(DuplicateResourceException.class)
    @org.springframework.web.bind.annotation.ResponseStatus(HttpStatus.CONFLICT)
    public ErrorResponse handleDuplicateResource(DuplicateResourceException exception, WebRequest request) {
        return fieldError(CONFLICT, exception.getMessage(), exception.getFieldErrors(), request);
    }

    private ErrorResponse fieldError(HttpStatus status, String message, Map<String, String> fields, WebRequest request) {
        ErrorResponse response = baseErrorResponse(status, request);
        response.setError(status == BAD_REQUEST ? "Invalid payload" : status.getReasonPhrase());
        response.setMessage(message);
        response.setFieldErrors(fields);
        return response;
    }

    @ExceptionHandler({ ConstraintViolationException.class, MissingServletRequestParameterException.class,
            IllegalArgumentException.class, MethodArgumentTypeMismatchException.class })
    @ApiResponses(value = {
            @ApiResponse(responseCode = "400", description = "Bad Request", content = {
                    @Content(mediaType = APPLICATION_JSON_VALUE, examples = @ExampleObject(name = "Handle exception when the data invalid. (@RequestBody, @RequestParam)", summary = "Handle Bad Request", value = """
                            {
                                "timestamp": "2023-10-19T06:07:35.321+00:00",
                                "status": 400,
                                "path": "/api/v1/...",
                                "error": "Invalid payload",
                                "message": "{data} must not be blank"
                            }
                            """)) })
    })

    @org.springframework.web.bind.annotation.ResponseStatus(HttpStatus.BAD_REQUEST)
    public ResponseEntity<ErrorResponse> handleValidationException(Exception e, WebRequest request) {
        if (isRegistration(request)) {
            log.error("Host registration failed: exceptionType={}", e.getClass().getSimpleName());
            ErrorResponse response = baseErrorResponse(INTERNAL_SERVER_ERROR, request);
            response.setMessage(FAILURE);
            return ResponseEntity.status(INTERNAL_SERVER_ERROR).body(response);
        }
        ErrorResponse errorResponse = new ErrorResponse();
        errorResponse.setTimestamp(new Date());
        errorResponse.setStatus(BAD_REQUEST.value());
        errorResponse.setPath(request.getDescription(false).replace("uri=", ""));

        String message = e.getMessage();
        switch (e) {
            case MissingServletRequestParameterException missingServletRequestParameterException -> {
                errorResponse.setError("Invalid Parameter");
                errorResponse.setMessage(message);
            }
            case ConstraintViolationException constraintViolationException -> {
                errorResponse.setError("Invalid Parameter");
                errorResponse.setMessage(message.substring(message.indexOf(" ") + 1));
            }
            default -> {
                errorResponse.setError("Invalid Data");
                errorResponse.setMessage(message);
            }
        }

        return ResponseEntity.badRequest().body(errorResponse);
    }

    @ExceptionHandler({ResourceNotFoundException.class, NoResourceFoundException.class, NoHandlerFoundException.class})
    @ApiResponses(value = {
            @ApiResponse(responseCode = "404", description = "Not Found", content = {
                    @Content(mediaType = APPLICATION_JSON_VALUE, examples = @ExampleObject(name = "404 Response", summary = "Handle exception when resource not found", value = """
                            {
                                "timestamp": "2023-10-19T06:07:35.321+00:00",
                                "status": 404,
                                "path": "/api/v1/...",
                                "error": "Not Found",
                                "message": "{data} not found"
                            }
                            """)) })
    })

    @org.springframework.web.bind.annotation.ResponseStatus(HttpStatus.NOT_FOUND)
    public ErrorResponse handleResourceNotFoundException(Exception e, WebRequest request) {
        ErrorResponse errorResponse = new ErrorResponse();
        errorResponse.setTimestamp(new Date());
        errorResponse.setPath(request.getDescription(false).replace("uri=", ""));
        errorResponse.setStatus(NOT_FOUND.value());
        errorResponse.setError(NOT_FOUND.getReasonPhrase());
        errorResponse.setMessage(e.getMessage());

        return errorResponse;
    }

    @ExceptionHandler(HttpServerErrorException.InternalServerError.class)
    @ApiResponses(value = {
            @ApiResponse(responseCode = "500", description = "Internal Server Error", content = {
                    @Content(mediaType = APPLICATION_JSON_VALUE, examples = @ExampleObject(name = "500 Response", summary = "Handle exception when server error", value = """
                            {
                                "timestamp": "2023-10-19T06:07:35.321+00:00",
                                "status": 500,
                                "path": "/api/v1/...",
                                "error": "Internal Server Error",
                                "message": "Connection timeout, please try again"
                            }
                            """)) })
    })
    @org.springframework.web.bind.annotation.ResponseStatus(HttpStatus.INTERNAL_SERVER_ERROR)
    public ErrorResponse handleInternalServerErrorException(HttpServerErrorException.InternalServerError e,
            WebRequest request) {
        ErrorResponse errorResponse = new ErrorResponse();
        errorResponse.setTimestamp(new Date());
        errorResponse.setPath(request.getDescription(false).replace("uri=", ""));
        errorResponse.setStatus(INTERNAL_SERVER_ERROR.value());
        errorResponse.setError(INTERNAL_SERVER_ERROR.getReasonPhrase());
        errorResponse.setMessage(isRegistration(request) ? FAILURE : e.getMessage());

        return errorResponse;
    }

    @ExceptionHandler(InvalidDataException.class)
    @ApiResponses(value = {
            @ApiResponse(responseCode = "409", description = "Conflict", content = {
                    @Content(mediaType = APPLICATION_JSON_VALUE, examples = @ExampleObject(name = "409 Response", summary = "Handle exception when input data is conflicted", value = """
                            {
                                "timestamp": "2023-10-19T06:07:35.321+00:00",
                                "status": 409,
                                "path": "/api/v1/...",
                                "error": "Conflict",
                                "message": "{data} exists. Please try again"
                            }
                            """)) })
    })
    @org.springframework.web.bind.annotation.ResponseStatus(HttpStatus.CONFLICT)
    public ErrorResponse handleDuplicateKeyException(InvalidDataException e, WebRequest request) {
        ErrorResponse errorResponse = new ErrorResponse();
        errorResponse.setTimestamp(new Date());
        errorResponse.setPath(request.getDescription(false).replace("uri=", ""));
        errorResponse.setStatus(CONFLICT.value());
        errorResponse.setError(CONFLICT.getReasonPhrase());
        errorResponse.setMessage(e.getMessage());

        return errorResponse;
    }


    @ExceptionHandler({ AccessDeniedException.class })
    @ApiResponses(value = {
            @ApiResponse(responseCode = "403", description = "Forbidden", content = {
                    @Content(mediaType = APPLICATION_JSON_VALUE, examples = @ExampleObject(name = "403 Response", summary = "Handle exception when access forbidden", value = """
                            {
                                "timestamp": "2023-10-19T06:07:35.321+00:00",
                                "status": 403,
                                "path": "/api/v1/...",
                                "error": "Forbidden",
                                "message": "Access denied! {reason}"
                            }
                            """)) })
    })
    @org.springframework.web.bind.annotation.ResponseStatus(HttpStatus.FORBIDDEN)
    public ErrorResponse handleAccessDeniedException(AccessDeniedException e, WebRequest req) {
        ErrorResponse errorResponse = new ErrorResponse();
        errorResponse.setTimestamp(new Date());
        errorResponse.setPath(req.getDescription(false).replace("uri=", ""));
        errorResponse.setStatus(FORBIDDEN.value());
        errorResponse.setError(FORBIDDEN.getReasonPhrase());
        errorResponse.setMessage(e.getMessage());

        return errorResponse;
    }

    @ExceptionHandler({ InternalAuthenticationServiceException.class,
            org.springframework.security.authentication.BadCredentialsException.class })
    @ApiResponses(value = {
            @ApiResponse(responseCode = "401", description = "Unauthorized", content = {
                    @Content(mediaType = APPLICATION_JSON_VALUE, examples = @ExampleObject(name = "401 Response", summary = "Handle exception when user not authenticated", value = """
                            {
                                "timestamp": "2023-10-19T06:07:35.321+00:00",
                                "status": 401,
                                "path": "/api/v1/...",
                                "error": "Unauthorized",
                                "message": "Username or password is incorrect"
                            }
                            """)) })
    })
    @org.springframework.web.bind.annotation.ResponseStatus(HttpStatus.UNAUTHORIZED)
    public ErrorResponse handleAuthenticationException(Exception e, WebRequest req) {
        ErrorResponse errorResponse = new ErrorResponse();
        errorResponse.setTimestamp(new Date());
        errorResponse.setPath(req.getDescription(false).replace("uri=", ""));
        errorResponse.setStatus(UNAUTHORIZED.value());
        errorResponse.setError(UNAUTHORIZED.getReasonPhrase());
        errorResponse.setMessage("Username or password is incorrect");

        return errorResponse;
    }

    @ExceptionHandler(org.springframework.dao.DataIntegrityViolationException.class)
    public ResponseEntity<ErrorResponse> handleDataIntegrityViolationException(org.springframework.dao.DataIntegrityViolationException e, WebRequest request) {
        if (isRegistration(request)) {
            Map<String, String> errors = duplicateFields(e);
            if (!errors.isEmpty()) {
                return ResponseEntity.status(CONFLICT).body(fieldError(CONFLICT, errors.values().iterator().next(), errors, request));
            }
            log.error("Host registration persistence failed: exceptionType={}", e.getClass().getSimpleName());
            ErrorResponse response = baseErrorResponse(INTERNAL_SERVER_ERROR, request);
            response.setMessage(FAILURE);
            return ResponseEntity.status(INTERNAL_SERVER_ERROR).body(response);
        }
        ErrorResponse errorResponse = baseErrorResponse(HttpStatus.BAD_REQUEST, request);
        errorResponse.setMessage("Dữ liệu không hợp lệ hoặc đã tồn tại. Vui lòng kiểm tra lại.");
        return ResponseEntity.badRequest().body(errorResponse);
    }

    @ExceptionHandler(Exception.class)
    @org.springframework.web.bind.annotation.ResponseStatus(HttpStatus.INTERNAL_SERVER_ERROR)
    public ErrorResponse handleGenericException(Exception e, WebRequest request) {
        ErrorResponse errorResponse = baseErrorResponse(HttpStatus.INTERNAL_SERVER_ERROR, request);
        log.error("Request failed: exceptionType={}", e.getClass().getSimpleName());
        errorResponse.setMessage(isRegistration(request) ? FAILURE : "Có lỗi hệ thống xảy ra. Vui lòng thử lại sau.");
        return errorResponse;
    }

    private boolean isRegistration(WebRequest request) {
        return request.getDescription(false).equals("uri=/api/v1/auth/register-host");
    }

    private Map<String, String> duplicateFields(Throwable exception) {
        for (Throwable cause = exception; cause != null; cause = cause.getCause()) {
            if (cause instanceof org.hibernate.exception.ConstraintViolationException violation
                    && "23505".equals(violation.getSQLState()) && violation.getConstraintName() != null) {
                String name = violation.getConstraintName().toLowerCase(Locale.ROOT);
                if (name.contains("uk_hosts_business_email") || name.contains("uk_accounts_login_name_norm")) {
                    return Map.of("email", DUPLICATE_EMAIL);
                }
                if (name.contains("uk_hosts_business_phone")) {
                    return Map.of("phoneNumber", DUPLICATE_PHONE);
                }
            }
        }
        return Map.of();
    }

    private ErrorResponse baseErrorResponse(HttpStatus status, WebRequest request) {
        ErrorResponse errorResponse = new ErrorResponse();
        errorResponse.setTimestamp(new Date());
        errorResponse.setPath(request.getDescription(false).replace("uri=", ""));
        errorResponse.setStatus(status.value());
        errorResponse.setError(status.getReasonPhrase());
        return errorResponse;
    }
}
```

## Các lớp giá trị được tái sử dụng

### model/ModelValues.java

```java
package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model;

final class ModelValues {
    private ModelValues() {
    }

    static String requiredText(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(field + " must not be blank");
        }
        return value.trim();
    }

    static String optionalText(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
```

### model/dto/ProfileInfo.java

```java
package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

/** A complete profile replacement; null clears an optional field. */
public record ProfileInfo(
        @NotBlank String fullName,
        String phone,
        @NotBlank @Email String email,
        String address,
        String avatarUrl
) {
}
```

### model/dto/BrandInfo.java

```java
package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

/** Optional contact fields follow the Host entity's cardinalities. */
public record BrandInfo(
        @NotBlank String businessName,
        String officeAddress,
        String phone,
        @Email String email,
        String logoUrl
) {
}
```

## Cấu hình Maven

Nguồn: `pom.xml`

```xml
<?xml version="1.0" encoding="UTF-8"?>
<project xmlns="http://maven.apache.org/POM/4.0.0" xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
         xsi:schemaLocation="http://maven.apache.org/POM/4.0.0 https://maven.apache.org/xsd/maven-4.0.0.xsd">
    <modelVersion>4.0.0</modelVersion>
    <parent>
        <groupId>org.springframework.boot</groupId>
        <artifactId>spring-boot-starter-parent</artifactId>
        <version>4.1.1</version>
        <relativePath/> <!-- lookup parent from repository -->
    </parent>
    <groupId>vn.edu.hcmute.SV_23110110.SV_23110078</groupId>
    <artifactId>quan_ly_van_hanh_bat_dong_san_backend</artifactId>
    <version>0.0.1-SNAPSHOT</version>
    <name>quan_ly_van_hanh_bat_dong_san_backend</name>
    <description>quan_ly_van_hanh_bat_dong_san_backend</description>
    <url/>
    <licenses>
        <license/>
    </licenses>
    <developers>
        <developer/>
    </developers>
    <scm>
        <connection/>
        <developerConnection/>
        <tag/>
        <url/>
    </scm>
    <properties>
        <java.version>25</java.version>
    </properties>
    <dependencies>
        <dependency>
            <groupId>com.h2database</groupId>
            <artifactId>h2</artifactId>
            <scope>test</scope>
        </dependency>
        <dependency>
            <groupId>org.springframework.boot</groupId>
            <artifactId>spring-boot-starter-actuator</artifactId>
        </dependency>
        <dependency>
            <groupId>org.springframework.boot</groupId>
            <artifactId>spring-boot-starter-data-jpa</artifactId>
        </dependency>
        <dependency>
            <groupId>org.springframework.boot</groupId>
            <artifactId>spring-boot-starter-flyway</artifactId>
        </dependency>
        <dependency>
            <groupId>org.springframework.boot</groupId>
            <artifactId>spring-boot-starter-security</artifactId>
        </dependency>
        <dependency>
            <groupId>org.springframework.boot</groupId>
            <artifactId>spring-boot-starter-validation</artifactId>
        </dependency>
        <dependency>
            <groupId>org.springframework.boot</groupId>
            <artifactId>spring-boot-starter-webmvc</artifactId>
        </dependency>
        <dependency>
            <groupId>org.flywaydb</groupId>
            <artifactId>flyway-database-postgresql</artifactId>
        </dependency>

        <dependency>
            <groupId>org.springframework.boot</groupId>
            <artifactId>spring-boot-devtools</artifactId>
            <scope>runtime</scope>
            <optional>true</optional>
        </dependency>
        <dependency>
            <groupId>org.postgresql</groupId>
            <artifactId>postgresql</artifactId>
            <scope>runtime</scope>
        </dependency>
        <dependency>
            <groupId>org.projectlombok</groupId>
            <artifactId>lombok</artifactId>
            <optional>true</optional>
        </dependency>
        <dependency>
            <groupId>org.springframework.boot</groupId>
            <artifactId>spring-boot-starter-actuator-test</artifactId>
            <scope>test</scope>
        </dependency>
        <dependency>
            <groupId>org.springframework.boot</groupId>
            <artifactId>spring-boot-starter-data-jpa-test</artifactId>
            <scope>test</scope>
        </dependency>
        <dependency>
            <groupId>org.springframework.boot</groupId>
            <artifactId>spring-boot-starter-flyway-test</artifactId>
            <scope>test</scope>
        </dependency>
        <dependency>
            <groupId>org.springframework.boot</groupId>
            <artifactId>spring-boot-starter-security-test</artifactId>
            <scope>test</scope>
        </dependency>
        <dependency>
            <groupId>org.springframework.boot</groupId>
            <artifactId>spring-boot-starter-validation-test</artifactId>
            <scope>test</scope>
        </dependency>
        <dependency>
            <groupId>org.springframework.boot</groupId>
            <artifactId>spring-boot-starter-webmvc-test</artifactId>
            <scope>test</scope>
        </dependency>
        <dependency>
            <groupId>org.springdoc</groupId>
            <artifactId>springdoc-openapi-starter-webmvc-ui</artifactId>
            <version>3.1.0</version>
        </dependency>
    </dependencies>

    <profiles>
        <profile>
            <id>dev</id>
            <activation>
                <activeByDefault>true</activeByDefault>
            </activation>
            <properties>
                <spring.profiles.active>dev</spring.profiles.active>
            </properties>
        </profile>
        <profile>
            <id>test</id>
            <properties>
                <spring.profiles.active>test</spring.profiles.active>
            </properties>
        </profile>
        <profile>
            <id>prod</id>
            <properties>
                <spring.profiles.active>prod</spring.profiles.active>
            </properties>
        </profile>
    </profiles>

    <build>
        <plugins>
            <plugin>
                <groupId>org.apache.maven.plugins</groupId>
                <artifactId>maven-surefire-plugin</artifactId>
                <configuration>
                    <argLine>-Duser.timezone=Asia/Ho_Chi_Minh</argLine>
                </configuration>
            </plugin>
            <plugin>
                <groupId>org.springframework.boot</groupId>
                <artifactId>spring-boot-maven-plugin</artifactId>
            </plugin>
            <plugin>
                <groupId>org.apache.maven.plugins</groupId>
                <artifactId>maven-compiler-plugin</artifactId>
                <executions>
                    <execution>
                        <id>default-compile</id>
                        <phase>compile</phase>
                        <goals>
                            <goal>compile</goal>
                        </goals>
                        <configuration>
                            <annotationProcessorPaths>
                                <path>
                                    <groupId>org.projectlombok</groupId>
                                    <artifactId>lombok</artifactId>
                                </path>
                            </annotationProcessorPaths>
                        </configuration>
                    </execution>
                    <execution>
                        <id>default-testCompile</id>
                        <phase>test-compile</phase>
                        <goals>
                            <goal>testCompile</goal>
                        </goals>
                        <configuration>
                            <annotationProcessorPaths>
                                <path>
                                    <groupId>org.projectlombok</groupId>
                                    <artifactId>lombok</artifactId>
                                </path>
                            </annotationProcessorPaths>
                        </configuration>
                    </execution>
                </executions>
            </plugin>
        </plugins>
        <finalName>backend-service</finalName>
    </build>

</project>
```

## Migration PostgreSQL

Nguồn: `src/main/resources/db/migration/V1__host_registration.sql`

```sql
CREATE TABLE IF NOT EXISTS accounts (
    id UUID PRIMARY KEY,
    login_name VARCHAR(255) NOT NULL,
    login_name_norm VARCHAR(255) NOT NULL,
    password_hash VARCHAR(255) NOT NULL,
    role VARCHAR(255) NOT NULL,
    status VARCHAR(255) NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL
);
CREATE UNIQUE INDEX IF NOT EXISTS uk_accounts_login_name_norm ON accounts(login_name_norm);

CREATE TABLE IF NOT EXISTS hosts (
    id UUID PRIMARY KEY,
    business_name VARCHAR(255) NOT NULL,
    office_address TEXT,
    business_phone VARCHAR(16) NOT NULL,
    business_email VARCHAR(254) NOT NULL,
    logo_url TEXT,
    account_id UUID NOT NULL UNIQUE REFERENCES accounts(id)
);

-- Legacy profiles must be backfilled from real data before these constraints.
-- PostgreSQL rolls back the migration if existing identities are incomplete.
ALTER TABLE hosts ALTER COLUMN business_phone SET NOT NULL;
ALTER TABLE hosts ALTER COLUMN business_email SET NOT NULL;
CREATE UNIQUE INDEX IF NOT EXISTS uk_hosts_business_email ON hosts(business_email);
CREATE UNIQUE INDEX IF NOT EXISTS uk_hosts_business_phone ON hosts(business_phone);

DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conrelid = 'hosts'::regclass AND conname = 'ck_hosts_email_normalized') THEN
        ALTER TABLE hosts ADD CONSTRAINT ck_hosts_email_normalized
            CHECK (business_email = lower(btrim(business_email)) AND length(business_email) > 0);
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conrelid = 'hosts'::regclass AND conname = 'ck_hosts_phone_e164') THEN
        ALTER TABLE hosts ADD CONSTRAINT ck_hosts_phone_e164
            CHECK (business_phone ~ '^\+[1-9][0-9]{1,14}$');
    END IF;
END $$;

CREATE TABLE IF NOT EXISTS customers (
    id UUID PRIMARY KEY,
    full_name VARCHAR(255) NOT NULL,
    phone VARCHAR(255),
    email VARCHAR(255),
    identity_type VARCHAR(255),
    identity_no VARCHAR(255),
    birth_date DATE,
    address TEXT,
    note TEXT,
    host_id UUID NOT NULL REFERENCES hosts(id),
    account_id UUID UNIQUE REFERENCES accounts(id),
    CONSTRAINT uk_customers_host_identity UNIQUE(host_id, identity_type, identity_no)
);
CREATE TABLE IF NOT EXISTS vehicles (
    id UUID PRIMARY KEY,
    type VARCHAR(255) NOT NULL,
    plate_number VARCHAR(255) NOT NULL,
    note TEXT,
    customer_id UUID NOT NULL REFERENCES customers(id)
);
CREATE INDEX IF NOT EXISTS ix_customers_host ON customers(host_id);
CREATE INDEX IF NOT EXISTS ix_vehicles_customer ON vehicles(customer_id);
```

## Kiểm thử API

Nguồn: `src/test/java/vn/edu/hcmute/quan_ly_van_hanh_bat_dong_san_backend/controller/HostRegistrationApiTest.java`

```java
package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.ObjectMapper;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AccountRole;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AccountStatus;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.AccountRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.HostRepository;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.RegistrationMessages.*;

@SpringBootTest
@AutoConfigureMockMvc
@ExtendWith(OutputCaptureExtension.class)
class HostRegistrationApiTest {
    private static final String PATH = "/api/v1/auth/register-host";
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired AccountRepository accounts;
    @Autowired HostRepository hosts;
    @Autowired JdbcTemplate jdbc;
    @Autowired PasswordEncoder encoder;

    @BeforeEach
    void cleanDatabase() {
        hosts.deleteAll();
        accounts.deleteAll();
    }

    @Test
    void registersAnonymouslyWithNormalizedContactsAndUnmodifiedPassword(CapturedOutput output) throws Exception {
        Map<String, Object> request = valid();
        String password = "  password  ";
        request.put("fullName", "  Nguyễn Văn An  ");
        request.put("email", "  HOST@Example.com  ");
        request.put("phoneNumber", "  +14155552671  ");
        request.put("password", password);
        request.put("confirmPassword", password);

        String response = submit(request).andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value(201))
                .andExpect(jsonPath("$.message").value(SUCCESS))
                .andReturn().getResponse().getContentAsString();
        assertTrue(json.readTree(response).has("data"));
        assertTrue(json.readTree(response).get("data").isNull());
        assertEquals(3, json.readTree(response).size());

        var account = accounts.findAll().getFirst();
        assertEquals(1, accounts.count());
        assertEquals(1, hosts.count());
        var host = hosts.findAll().getFirst();
        assertEquals("Nguyễn Văn An", host.getBusinessName());
        assertEquals("host@example.com", host.getBusinessEmail());
        assertEquals("host@example.com", account.getLoginName());
        assertEquals("+14155552671", host.getBusinessPhone());
        assertEquals(AccountRole.HOST, account.getRole());
        assertEquals(AccountStatus.ACTIVE, account.getStatus());
        assertTrue(account.getPasswordHash().startsWith("$2a$12$"));
        assertTrue(encoder.matches(password, account.getPasswordHash()));
        assertFalse(encoder.matches(password.trim(), account.getPasswordHash()));
        assertEquals(account.getId(), hosts.findAll().getFirst().getAccount().getId());
        assertFalse(response.contains(password));
        assertFalse(output.getAll().contains(password));
        assertFalse(output.getAll().contains(account.getPasswordHash()));
        assertFalse(json.writeValueAsString(account).contains("passwordHash"));
        assertEquals(0, jdbc.queryForObject("select count(*) from information_schema.columns where lower(table_name)='accounts' and lower(column_name)='confirm_password'", Integer.class));
        assertEquals(0, jdbc.queryForObject("select count(*) from information_schema.columns where lower(table_name)='accounts' and lower(column_name) in ('email','phone_number','full_name')", Integer.class));
    }

    @Test
    void returnsOnlyRequiredErrorsForAllBlankFields() throws Exception {
        Map<String, Object> request = valid();
        request.replaceAll((key, value) -> "   ");
        submit(request).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.fullName").value(FULL_NAME_REQUIRED))
                .andExpect(jsonPath("$.fieldErrors.email").value(EMAIL_REQUIRED))
                .andExpect(jsonPath("$.fieldErrors.phoneNumber").value(PHONE_REQUIRED))
                .andExpect(jsonPath("$.fieldErrors.password").value(PASSWORD_REQUIRED))
                .andExpect(jsonPath("$.fieldErrors.confirmPassword").value(CONFIRM_PASSWORD_REQUIRED));
        assertEquals(0, accounts.count());
        assertEquals(0, hosts.count());
    }

    @Test
    void reportsMissingNullFields() throws Exception {
        submit(Map.of()).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.password").value(PASSWORD_REQUIRED))
                .andExpect(jsonPath("$.fieldErrors.phoneNumber").value(PHONE_REQUIRED));
        assertEquals(0, accounts.count());
    }

    @ParameterizedTest
    @CsvSource({
            "email,not-an-email,Email không đúng định dạng",
            "phoneNumber,0901234567,Số điện thoại không hợp lệ",
            "phoneNumber,+0123456789,Số điện thoại không hợp lệ",
            "phoneNumber,+1234567890123456,Số điện thoại không hợp lệ",
            "phoneNumber,+84 901234567,Số điện thoại không hợp lệ",
            "password,short,Mật khẩu phải có tối thiểu 8 ký tự",
            "confirmPassword,different-password,Xác nhận mật khẩu không trùng khớp"
    })
    void rejectsInvalidFields(String field, String value, String expected) throws Exception {
        Map<String, Object> request = valid();
        request.put(field, value);
        submit(request).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors." + field).value(expected));
        assertEquals(0, accounts.count());
    }

    @Test
    void doesNotTrimPasswordForConfirmationComparison() throws Exception {
        Map<String, Object> request = valid();
        request.put("confirmPassword", " Password123 ");
        submit(request).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.confirmPassword").value(PASSWORD_MISMATCH));
    }

    @Test
    void rejectsBcryptByteLimitWithoutTruncation() throws Exception {
        Map<String, Object> request = valid();
        request.put("password", "é".repeat(37));
        request.put("confirmPassword", "é".repeat(37));
        submit(request).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.password").value(LONG_PASSWORD));
    }

    @Test
    void detectsCaseInsensitiveEmailAndPhoneConflicts() throws Exception {
        submit(valid()).andExpect(status().isCreated());
        Map<String, Object> request = valid();
        request.put("email", "  HOST@EXAMPLE.COM  ");
        submit(request).andExpect(status().isConflict())
                .andExpect(jsonPath("$.fieldErrors.email").value(DUPLICATE_EMAIL))
                .andExpect(jsonPath("$.fieldErrors.phoneNumber").value(DUPLICATE_PHONE));
        assertEquals(1, accounts.count());
        assertEquals(1, hosts.count());
    }

    @ParameterizedTest
    @ValueSource(strings = {"email", "phoneNumber"})
    void mapsUniqueConstraintRaceToConflict(String duplicateField) throws Exception {
        CountDownLatch start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var tasks = List.of(1, 2).stream().map(number ->
                    executor.submit(() -> {
                        assertTrue(start.await(5, TimeUnit.SECONDS));
                        Map<String, Object> request = valid();
                        if (duplicateField.equals("email")) {
                            request.put("phoneNumber", number == 1 ? "+14155552671" : "+442079460958");
                        } else {
                            request.put("email", "host" + number + "@example.com");
                        }
                        return submit(request).andReturn();
                    })).toList();
            start.countDown();
            var results = List.of(tasks.get(0).get(30, TimeUnit.SECONDS), tasks.get(1).get(30, TimeUnit.SECONDS));
            assertEquals(List.of(201, 409), results.stream().map(r -> r.getResponse().getStatus()).sorted().toList());
            MvcResult conflict = results.stream().filter(r -> r.getResponse().getStatus() == 409).findFirst().orElseThrow();
            String expected = duplicateField.equals("email") ? DUPLICATE_EMAIL : DUPLICATE_PHONE;
            assertEquals(expected, json.readTree(conflict.getResponse().getContentAsString()).path("fieldErrors").path(duplicateField).asText());
        }
        assertEquals(1, accounts.count());
        assertEquals(1, hosts.count());
    }

    @Test
    void rollsBackAccountWhenHostInsertFails() throws Exception {
        jdbc.execute("alter table hosts add constraint test_fail_host check (business_name <> '__FAIL_HOST__')");
        try {
            Map<String, Object> request = valid();
            request.put("fullName", "__FAIL_HOST__");
            submit(request).andExpect(status().isInternalServerError())
                    .andExpect(jsonPath("$.message").value(FAILURE))
                    .andExpect(jsonPath("$.path").value(PATH))
                    .andExpect(jsonPath("$.error").value("Internal Server Error"));
            assertEquals(0, accounts.count());
            assertEquals(0, hosts.count());
        } finally {
            jdbc.execute("alter table hosts drop constraint test_fail_host");
        }
    }

    @Test
    void malformedJsonDoesNotExposePayload(CapturedOutput output) throws Exception {
        String secret = "super-secret-password";
        String response = mvc.perform(post(PATH).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"password\":\"" + secret + "\",broken}"))
                .andExpect(status().isBadRequest()).andReturn().getResponse().getContentAsString();
        assertFalse(response.contains(secret));
        assertFalse(output.getAll().contains(secret));
        assertEquals(0, accounts.count());
    }

    @Test
    void keepsOtherRoutesProtectedAndDocumentsEndpoint() throws Exception {
        mvc.perform(get("/user/1")).andExpect(status().isForbidden());
        mvc.perform(get("/v3/api-docs")).andExpect(status().isOk())
                .andExpect(jsonPath("$.paths['" + PATH + "'].post.responses['201']").exists())
                .andExpect(jsonPath("$.paths['" + PATH + "'].post.responses['409']").exists());
    }

    private org.springframework.test.web.servlet.ResultActions submit(Map<String, Object> request) throws Exception {
        return mvc.perform(post(PATH).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(request)));
    }

    private Map<String, Object> valid() {
        Map<String, Object> request = new LinkedHashMap<>();
        request.put("fullName", "Nguyễn Văn An");
        request.put("email", "host@example.com");
        request.put("phoneNumber", "+84901234567");
        request.put("password", "Password123");
        request.put("confirmPassword", "Password123");
        return request;
    }
}
```

## Kiểm thử exception

Nguồn: `src/test/java/vn/edu/hcmute/quan_ly_van_hanh_bat_dong_san_backend/exception/RegistrationExceptionHandlingTest.java`

```java
package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.ServletWebRequest;
import java.sql.SQLException;
import static org.junit.jupiter.api.Assertions.*;
import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.RegistrationMessages.*;

class RegistrationExceptionHandlingTest {
    private final GlobalExceptionHandling handler = new GlobalExceptionHandling();
    private final ServletWebRequest request = new ServletWebRequest(
            new MockHttpServletRequest("POST", "/api/v1/auth/register-host"));

    @ParameterizedTest
    @CsvSource({
            "uk_hosts_business_email,email,Email đã được đăng ký",
            "uk_hosts_business_phone,phoneNumber,Số điện thoại đã được đăng ký",
            "uk_accounts_login_name_norm,email,Email đã được đăng ký"
    })
    void translatesKnownUniqueConstraintsWithoutExposingDatabaseDetails(String name, String field, String message) {
        var response = handler.handleDataIntegrityViolationException(databaseError("23505", name), request);
        assertEquals(409, response.getStatusCode().value());
        assertEquals(message, response.getBody().getFieldErrors().get(field));
        assertFalse(response.getBody().getMessage().contains("sensitive-detail"));
    }

    @Test
    void doesNotMisclassifyForeignKeyFailuresAsDuplicates() {
        var response = handler.handleDataIntegrityViolationException(databaseError("23503", "fk_host_account"), request);
        assertEquals(500, response.getStatusCode().value());
        assertEquals(FAILURE, response.getBody().getMessage());
        assertTrue(response.getBody().getFieldErrors().isEmpty());
    }

    @Test
    void hidesUnexpectedServerExceptionDetails() {
        assertEquals(FAILURE, handler.handleGenericException(new RuntimeException("sensitive-detail"), request).getMessage());
        var response = handler.handleValidationException(new IllegalArgumentException("sensitive-detail"), request);
        assertEquals(500, response.getStatusCode().value());
        assertEquals(FAILURE, response.getBody().getMessage());
    }

    private DataIntegrityViolationException databaseError(String state, String constraint) {
        return new DataIntegrityViolationException("sensitive-detail",
                new org.hibernate.exception.ConstraintViolationException("sensitive-detail",
                        new SQLException("sensitive-detail", state), constraint));
    }
}
```

## Cấu hình database kiểm thử

Nguồn: `src/test/resources/application.properties`

```properties
spring.profiles.active=isolated-test
spring.datasource.url=jdbc:h2:mem:${random.uuid};MODE=PostgreSQL;DB_CLOSE_DELAY=-1
spring.datasource.driver-class-name=org.h2.Driver
spring.datasource.username=sa
spring.datasource.password=
spring.jpa.hibernate.ddl-auto=create-drop
spring.jpa.show-sql=false
spring.jpa.open-in-view=false
spring.flyway.enabled=false
```
