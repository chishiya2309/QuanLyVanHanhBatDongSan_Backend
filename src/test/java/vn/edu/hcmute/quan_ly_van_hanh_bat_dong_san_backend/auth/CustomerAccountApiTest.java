package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.auth;

import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AccountRole;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.Account;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.AccountRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.CustomerRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.HostRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.HostAccountCreator;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.ProfileImageStorageService;

import java.nio.charset.StandardCharsets;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.CustomerAccountMessages.*;
import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.CustomerRoutes.BASE;

@SpringBootTest(properties = "uc08.api-tests=true")
@AutoConfigureMockMvc
@Import(AuthTestConfiguration.class)
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class CustomerAccountApiTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate jdbc;
    @Autowired AccountRepository accounts;
    @Autowired HostRepository hosts;
    @Autowired CustomerRepository customers;
    @Autowired PasswordEncoder encoder;
    @Autowired MutableClock clock;
    @Autowired HostAccountCreator creator;
    @Autowired PlatformTransactionManager transactions;
    @MockitoBean ProfileImageStorageService images;

    String hash;
    int hostNumber;
    static final String PASSWORD = "password123";

    @BeforeAll
    void init() {
        hash = encoder.encode(PASSWORD);
    }

    @BeforeEach
    void clean() {
        clock.reset();
        hostNumber = 0;
        for (var table : List.of("service_price_revisions", "room_service_configs", "building_service_configs", "catalog_services",
                "asset_condition_records", "asset_placements", "assets", "room_state_records", "rooms", "floors",
                "property_activity_records", "buildings", "areas", "password_reset_tokens", "admin_profiles",
                "refresh_token_history", "auth_sessions", "external_identities", "pending_external_logins",
                "vehicles", "customers", "hosts", "accounts")) {
            jdbc.update("delete from " + table);
        }
    }

    @AfterEach
    void clearIdentity() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void getAccountWhenNotProvisionedReturns200AndFalse() throws Exception {
        Cookie cookie = login(host("owner"));
        UUID customerId = createCustomer(cookie, "Nguyễn Văn A");

        mvc.perform(get(BASE + "/" + customerId + "/account").cookie(cookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value(200))
                .andExpect(jsonPath("$.message").value(DETAIL_SUCCESS))
                .andExpect(jsonPath("$.data.customerId").value(customerId.toString()))
                .andExpect(jsonPath("$.data.hasAccount").value(false))
                .andExpect(jsonPath("$.data.accountId").doesNotExist())
                .andExpect(jsonPath("$.data.loginName").doesNotExist())
                .andExpect(jsonPath("$.data.customerVersion").value(0))
                .andExpect(header().string("Cache-Control", "no-store"));
    }

    @Test
    void provisionAccountSuccessReturns201AndPreservesProfileEmail() throws Exception {
        Cookie cookie = login(host("owner"));
        UUID customerId = createCustomerWithEmail(cookie, "Nguyễn Văn A", "contact@example.test");

        var body = Map.of(
                "email", "  login@customer.test  ",
                "password", "CustomerPassword123@",
                "confirmPassword", "CustomerPassword123@",
                "customerVersion", 0
        );

        var result = write(post(BASE + "/" + customerId + "/account"), cookie, body)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value(201))
                .andExpect(jsonPath("$.message").value(PROVISION_SUCCESS))
                .andExpect(jsonPath("$.data.customerId").value(customerId.toString()))
                .andExpect(jsonPath("$.data.hasAccount").value(true))
                .andExpect(jsonPath("$.data.loginName").value("login@customer.test"))
                .andExpect(jsonPath("$.data.role").value("CUSTOMER"))
                .andExpect(jsonPath("$.data.status").value("ACTIVE"))
                .andExpect(jsonPath("$.data.customerVersion").value(1))
                .andExpect(header().string("Cache-Control", "no-store"))
                .andReturn();

        assertTrue(result.getResponse().getHeader("Location").endsWith(BASE + "/" + customerId + "/account"));

        // Verify password is not leaked in body
        String content = result.getResponse().getContentAsString();
        assertFalse(content.contains("CustomerPassword123@"));
        assertFalse(content.contains("passwordHash"));

        // Verify profile contact email is preserved
        String profileEmail = jdbc.queryForObject("select email from customers where id=?", String.class, customerId);
        assertEquals("contact@example.test", profileEmail);

        // Verify DB Account
        UUID accountId = UUID.fromString(data(result).get("accountId").asText());
        String role = jdbc.queryForObject("select role from accounts where id=?", String.class, accountId);
        String status = jdbc.queryForObject("select status from accounts where id=?", String.class, accountId);
        String storedHash = jdbc.queryForObject("select password_hash from accounts where id=?", String.class, accountId);
        assertEquals("CUSTOMER", role);
        assertEquals("ACTIVE", status);
        assertTrue(encoder.matches("CustomerPassword123@", storedHash));

        // GET account now returns populated
        mvc.perform(get(BASE + "/" + customerId + "/account").cookie(cookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.hasAccount").value(true))
                .andExpect(jsonPath("$.data.accountId").value(accountId.toString()))
                .andExpect(jsonPath("$.data.loginName").value("login@customer.test"))
                .andExpect(jsonPath("$.data.role").value("CUSTOMER"))
                .andExpect(jsonPath("$.data.status").value("ACTIVE"));
    }

    @Test
    void provisionAccountDuplicateFailsWith409() throws Exception {
        Cookie cookie = login(host("owner"));
        UUID customerId = createCustomer(cookie, "Nguyễn Văn A");

        var body = Map.of(
                "email", "login@customer.test",
                "password", "CustomerPassword123@",
                "confirmPassword", "CustomerPassword123@",
                "customerVersion", 0
        );

        write(post(BASE + "/" + customerId + "/account"), cookie, body).andExpect(status().isCreated());

        // Second provision for same customer
        write(post(BASE + "/" + customerId + "/account"), cookie, body)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value(ALREADY_HAS_ACCOUNT));
    }

    @Test
    void provisionAccountDuplicateEmailAcrossSystemFailsWith409() throws Exception {
        Cookie cookie = login(host("owner"));
        UUID customerA = createCustomer(cookie, "Customer A");
        UUID customerB = createCustomer(cookie, "Customer B");

        var bodyA = Map.of(
                "email", "shared@customer.test",
                "password", "CustomerPassword123@",
                "confirmPassword", "CustomerPassword123@",
                "customerVersion", 0
        );
        write(post(BASE + "/" + customerA + "/account"), cookie, bodyA).andExpect(status().isCreated());

        var bodyB = Map.of(
                "email", "  SHARED@customer.test  ",
                "password", "AnotherPassword123@",
                "confirmPassword", "AnotherPassword123@",
                "customerVersion", 0
        );
        write(post(BASE + "/" + customerB + "/account"), cookie, bodyB)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value(EMAIL_DUPLICATE))
                .andExpect(jsonPath("$.fieldErrors.email").value(EMAIL_DUPLICATE));
    }

    @Test
    void provisionAccountWithVietnamesePhoneNormalizesAndRejectsCrossHostDuplicate() throws Exception {
        Cookie hostA = login(host("owner-a"));
        Cookie hostB = login(host("owner-b"));
        UUID customerA = createCustomer(hostA, "Khách thuê A");
        UUID customerB = createCustomer(hostB, "Khách thuê B");

        var bodyA = Map.of(
                "email", "+84 901 234 567",
                "password", "08051999",
                "confirmPassword", "08051999",
                "customerVersion", 0
        );
        write(post(BASE + "/" + customerA + "/account"), hostA, bodyA)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.loginName").value("0901234567"))
                .andExpect(jsonPath("$.data.role").value("CUSTOMER"))
                .andExpect(jsonPath("$.data.status").value("ACTIVE"));

        var bodyB = Map.of(
                "email", "090-123.4567",
                "password", "15081998",
                "confirmPassword", "15081998",
                "customerVersion", 0
        );
        write(post(BASE + "/" + customerB + "/account"), hostB, bodyB)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value(PHONE_DUPLICATE))
                .andExpect(jsonPath("$.fieldErrors.email").value(PHONE_DUPLICATE));
    }

    @Test
    void provisionAccountStaleVersionFailsWith409() throws Exception {
        Cookie cookie = login(host("owner"));
        UUID customerId = createCustomer(cookie, "Customer A");

        // Update customer profile to increment version
        write(put(BASE + "/" + customerId), cookie, Map.of("fullName", "Customer A Updated", "version", 0))
                .andExpect(status().isOk());

        // Attempt provision with old version 0
        var body = Map.of(
                "email", "login@customer.test",
                "password", "CustomerPassword123@",
                "confirmPassword", "CustomerPassword123@",
                "customerVersion", 0
        );
        write(post(BASE + "/" + customerId + "/account"), cookie, body)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value(CUSTOMER_STALE))
                .andExpect(jsonPath("$.fieldErrors.customerVersion").exists());
    }

    @ParameterizedTest
    @CsvSource({
            "'{}',email",
            "'{\"email\":\" \",\"password\":\"12345678\",\"confirmPassword\":\"12345678\",\"customerVersion\":0}',email",
            "'{\"email\":\"invalid\",\"password\":\"12345678\",\"confirmPassword\":\"12345678\",\"customerVersion\":0}',email",
            "'{\"email\":\"test@domain.com\",\"password\":\"short\",\"confirmPassword\":\"short\",\"customerVersion\":0}',password",
            "'{\"email\":\"test@domain.com\",\"password\":\"12345678\",\"confirmPassword\":\"different\",\"customerVersion\":0}',confirmPassword"
    })
    void provisionValidationErrors(String requestJson, String errorField) throws Exception {
        Cookie cookie = login(host("owner"));
        UUID customerId = createCustomer(cookie, "Customer A");

        writeRaw(post(BASE + "/" + customerId + "/account"), cookie, requestJson)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors." + errorField).exists());
    }

    @Test
    void passwordUtf8ByteLimitEnforced() throws Exception {
        Cookie cookie = login(host("owner"));
        UUID customerId = createCustomer(cookie, "Customer A");

        // 73 ASCII characters = 73 bytes in UTF-8 > 72 bytes
        String longUtf8Password = "a".repeat(73);
        assertTrue(longUtf8Password.getBytes(StandardCharsets.UTF_8).length > 72);

        var body = Map.of(
                "email", "utf8@customer.test",
                "password", longUtf8Password,
                "confirmPassword", longUtf8Password,
                "customerVersion", 0
        );

        write(post(BASE + "/" + customerId + "/account"), cookie, body)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.password").value(PASSWORD_TOO_LONG));
    }

    @Test
    void lockAndUnlockLifecycleAndRevocation() throws Exception {
        Cookie cookie = login(host("owner"));
        UUID customerId = createCustomer(cookie, "Customer A");

        // 1. Lock before provision -> 409
        write(patch(BASE + "/" + customerId + "/account/lock"), cookie, Map.of())
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value(NO_ACCOUNT));

        // 2. Provision account
        write(post(BASE + "/" + customerId + "/account"), cookie, Map.of(
                "email", "tenant@customer.test",
                "password", "TenantPassword123@",
                "confirmPassword", "TenantPassword123@",
                "customerVersion", 0
        )).andExpect(status().isCreated());

        // 3. Customer logs in to get a session
        Cookie customerCookie = loginCustomer("tenant@customer.test", "TenantPassword123@");
        assertNotNull(customerCookie);

        // Verify customer can access profile
        mvc.perform(get("/api/v1/profile").cookie(customerCookie))
                .andExpect(status().isOk());

        // 4. Host locks customer account
        write(patch(BASE + "/" + customerId + "/account/lock"), cookie, Map.of())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value(LOCK_SUCCESS))
                .andExpect(jsonPath("$.data.status").value("LOCKED"));

        // 5. Subsequent request with old customer session cookie is rejected with 401 (session revoked)
        mvc.perform(get("/api/v1/profile").cookie(customerCookie))
                .andExpect(status().isUnauthorized());

        // Customer login is rejected with 403 Forbidden (account locked)
        write(post("/api/v1/auth/login"), null, Map.of("loginName", "tenant@customer.test", "password", "TenantPassword123@"))
                .andExpect(status().isForbidden());

        // 6. Lock already locked account -> 409
        write(patch(BASE + "/" + customerId + "/account/lock"), cookie, Map.of())
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value(ALREADY_LOCKED));

        // 7. Host unlocks customer account
        write(patch(BASE + "/" + customerId + "/account/unlock"), cookie, Map.of())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value(UNLOCK_SUCCESS))
                .andExpect(jsonPath("$.data.status").value("ACTIVE"));

        // Old session remains revoked (cannot be used)
        mvc.perform(get("/api/v1/profile").cookie(customerCookie))
                .andExpect(status().isUnauthorized());

        // Customer can log in anew
        Cookie newCustomerCookie = loginCustomer("tenant@customer.test", "TenantPassword123@");
        assertNotNull(newCustomerCookie);
        mvc.perform(get("/api/v1/profile").cookie(newCustomerCookie))
                .andExpect(status().isOk());

        // 8. Unlock already active account -> 409
        write(patch(BASE + "/" + customerId + "/account/unlock"), cookie, Map.of())
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value(ALREADY_ACTIVE));
    }

    @Test
    void crossHostAccessReturns404() throws Exception {
        Cookie hostA = login(host("hostA"));
        Cookie hostB = login(host("hostB"));
        UUID customerOfA = createCustomer(hostA, "Customer A");

        // Host B cannot view account of Customer A
        mvc.perform(get(BASE + "/" + customerOfA + "/account").cookie(hostB))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value(NOT_FOUND));

        // Host B cannot provision account of Customer A
        write(post(BASE + "/" + customerOfA + "/account"), hostB, Map.of(
                "email", "hack@customer.test",
                "password", "Password123@",
                "confirmPassword", "Password123@",
                "customerVersion", 0
        )).andExpect(status().isNotFound());

        // Host B cannot lock Customer A
        write(patch(BASE + "/" + customerOfA + "/account/lock"), hostB, Map.of())
                .andExpect(status().isNotFound());

        // Host B cannot unlock Customer A
        write(patch(BASE + "/" + customerOfA + "/account/unlock"), hostB, Map.of())
                .andExpect(status().isNotFound());

        // Host B cannot reset password of Customer A
        write(patch(BASE + "/" + customerOfA + "/account/reset-password"), hostB, Map.of(
                "password", "NewPassword123@",
                "confirmPassword", "NewPassword123@"
        )).andExpect(status().isNotFound());
    }

    @Test
    void nonHostRolesForbidden() throws Exception {
        Cookie hostCookie = login(host("owner"));
        UUID customerId = createCustomer(hostCookie, "Customer A");

        // Admin account
        Account admin = accounts.saveAndFlush(new Account("admin@example.test", hash, AccountRole.ADMIN));
        Cookie adminCookie = login(admin);

        mvc.perform(get(BASE + "/" + customerId + "/account").cookie(adminCookie))
                .andExpect(status().isForbidden());
        write(post(BASE + "/" + customerId + "/account"), adminCookie, Map.of())
                .andExpect(status().isForbidden());
        write(patch(BASE + "/" + customerId + "/account/lock"), adminCookie, Map.of())
                .andExpect(status().isForbidden());
        write(patch(BASE + "/" + customerId + "/account/unlock"), adminCookie, Map.of())
                .andExpect(status().isForbidden());
        write(patch(BASE + "/" + customerId + "/account/reset-password"), adminCookie, Map.of(
                "password", "NewPassword123@",
                "confirmPassword", "NewPassword123@"
        )).andExpect(status().isForbidden());
    }

    @Test
    void resetPasswordForPhoneAccountRevokesSessionsAndInvalidatesResetTokens() throws Exception {
        Cookie hostCookie = login(host("owner"));
        UUID customerId = createCustomer(hostCookie, "Khách thuê SĐT");

        write(post(BASE + "/" + customerId + "/account"), hostCookie, Map.of(
                "email", "0901234567",
                "password", "OldPass123@",
                "confirmPassword", "OldPass123@",
                "customerVersion", 0
        )).andExpect(status().isCreated());

        // Customer logs in with phone + old password
        Cookie customerCookie = loginCustomer("0901234567", "OldPass123@");
        mvc.perform(get("/api/v1/auth/me").cookie(customerCookie)).andExpect(status().isOk());

        // Seed an unused password reset token for this account
        UUID accountId = customers.findById(customerId).orElseThrow().getAccount().getId();
        jdbc.update("insert into password_reset_tokens (id, account_id, token_hash, expires_at, created_at) values (?, ?, ?, ?, ?)",
                UUID.randomUUID(), accountId, "a".repeat(64),
                java.sql.Timestamp.from(clock.instant().plusSeconds(3600)),
                java.sql.Timestamp.from(clock.instant()));

        // Host resets password
        write(patch(BASE + "/" + customerId + "/account/reset-password"), hostCookie, Map.of(
                "password", "NewPass456@",
                "confirmPassword", "NewPass456@"
        ))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value(200))
                .andExpect(jsonPath("$.message").value(RESET_PASSWORD_SUCCESS))
                .andExpect(jsonPath("$.data.hasAccount").value(true))
                .andExpect(jsonPath("$.data.loginName").value("0901234567"))
                .andExpect(jsonPath("$.data.status").value("ACTIVE"));

        // Existing session is immediately revoked
        mvc.perform(get("/api/v1/auth/me").cookie(customerCookie)).andExpect(status().isUnauthorized());

        // Pending password reset tokens are invalidated
        Integer unusedTokens = jdbc.queryForObject(
                "select count(*) from password_reset_tokens where account_id = ? and invalidated_at is null",
                Integer.class, accountId);
        assertEquals(0, unusedTokens);

        // Old password fails, new password succeeds
        write(post("/api/v1/auth/login"), null, Map.of("loginName", "0901234567", "password", "OldPass123@"))
                .andExpect(status().isUnauthorized());
        loginCustomer("0901234567", "NewPass456@");
    }

    @Test
    void resetPasswordWhenLockedPreservesLockedStatusAndAllowsLoginAfterUnlock() throws Exception {
        Cookie hostCookie = login(host("owner"));
        UUID customerId = createCustomer(hostCookie, "Khách bị khóa");

        write(post(BASE + "/" + customerId + "/account"), hostCookie, Map.of(
                "email", "0909876543",
                "password", "OldPass123@",
                "confirmPassword", "OldPass123@",
                "customerVersion", 0
        )).andExpect(status().isCreated());
        write(patch(BASE + "/" + customerId + "/account/lock"), hostCookie, Map.of()).andExpect(status().isOk());

        // Reset password while locked keeps status LOCKED
        write(patch(BASE + "/" + customerId + "/account/reset-password"), hostCookie, Map.of(
                "password", "FreshPass789@",
                "confirmPassword", "FreshPass789@"
        ))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("LOCKED"));

        // Still cannot login while locked
        write(post("/api/v1/auth/login"), null, Map.of("loginName", "0909876543", "password", "FreshPass789@"))
                .andExpect(status().isForbidden());

        // Unlock then login with new password works
        write(patch(BASE + "/" + customerId + "/account/unlock"), hostCookie, Map.of()).andExpect(status().isOk());
        loginCustomer("0909876543", "FreshPass789@");
    }

    @Test
    void resetPasswordRejectsNoAccountAndInvalidPasswords() throws Exception {
        Cookie hostCookie = login(host("owner"));
        UUID customerId = createCustomer(hostCookie, "Khách chưa có TK");

        // No account -> 409
        write(patch(BASE + "/" + customerId + "/account/reset-password"), hostCookie, Map.of(
                "password", "ValidPass123@",
                "confirmPassword", "ValidPass123@"
        ))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value(NO_ACCOUNT));

        // Short + mismatch -> 400
        write(patch(BASE + "/" + customerId + "/account/reset-password"), hostCookie, Map.of(
                "password", "short",
                "confirmPassword", "mismatch"
        ))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.password").value(PASSWORD_TOO_SHORT))
                .andExpect(jsonPath("$.fieldErrors.confirmPassword").value(PASSWORD_CONFIRMATION_MISMATCH));
    }

    @Test
    void missingCsrfTokenRejectedWith403() throws Exception {
        Cookie cookie = login(host("owner"));
        UUID customerId = createCustomer(cookie, "Customer A");

        mvc.perform(post(BASE + "/" + customerId + "/account")
                        .cookie(cookie)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"a@test.com\",\"password\":\"12345678\",\"confirmPassword\":\"12345678\",\"customerVersion\":0}"))
                .andExpect(status().isForbidden());
    }

    // Helper methods
    Account host(String name) {
        int number = ++hostNumber;
        return new TransactionTemplate(transactions).execute(s -> creator.create(
                name + "@example.test", name, "+8490000" + String.format("%05d", number), hash
        ));
    }

    Cookie login(Account actor) throws Exception {
        return AuthApiTest.cookie(write(post("/api/v1/auth/login"), null,
                Map.of("loginName", actor.getLoginName(), "password", PASSWORD))
                .andExpect(status().isOk()).andReturn(), "crm_access");
    }

    Cookie loginCustomer(String loginName, String rawPassword) throws Exception {
        return AuthApiTest.cookie(write(post("/api/v1/auth/login"), null,
                Map.of("loginName", loginName, "password", rawPassword))
                .andExpect(status().isOk()).andReturn(), "crm_access");
    }

    ResultActions writeRaw(MockHttpServletRequestBuilder route, Cookie cookie, String body) throws Exception {
        var request = CsrfTestClient.protect(mvc, route).contentType(MediaType.APPLICATION_JSON).content(body);
        return mvc.perform(cookie == null ? request : request.cookie(cookie));
    }

    ResultActions write(MockHttpServletRequestBuilder route, Cookie cookie, Object body) throws Exception {
        return writeRaw(route, cookie, json.writeValueAsString(body));
    }

    UUID createCustomer(Cookie cookie, String name) throws Exception {
        var result = write(post(BASE), cookie, Map.of("fullName", name)).andExpect(status().isCreated()).andReturn();
        return id(result);
    }

    UUID createCustomerWithEmail(Cookie cookie, String name, String email) throws Exception {
        var result = write(post(BASE), cookie, Map.of("fullName", name, "email", email))
                .andExpect(status().isCreated()).andReturn();
        return id(result);
    }

    JsonNode data(MvcResult result) throws Exception {
        return json.readTree(result.getResponse().getContentAsString()).get("data");
    }

    UUID id(MvcResult result) throws Exception {
        return UUID.fromString(data(result).get("id").asText());
    }
}
