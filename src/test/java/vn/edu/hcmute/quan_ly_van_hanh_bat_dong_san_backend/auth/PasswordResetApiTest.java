package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.auth;

import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.*;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import tools.jackson.databind.ObjectMapper;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AccountRole;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.BrandInfo;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.*;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.CopyOnWriteArrayList;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.PasswordResetMessages.*;
import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.auth.AuthApiTest.cookie;

@SpringBootTest(properties = "uc06.api-tests=true")
@AutoConfigureMockMvc
@Import(AuthTestConfiguration.class)
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class PasswordResetApiTest {
    static final String FORGOT = "/api/v1/auth/forgot-password";
    static final String VALIDATE = "/api/v1/auth/reset-password/validate";
    static final String RESET = "/api/v1/auth/reset-password";
    static final String OLD_PASSWORD = "oldPassword123";
    static final String NEW_PASSWORD = "  newPassword123  ";
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired AccountRepository accounts;
    @Autowired HostRepository hosts;
    @Autowired PasswordResetTokenRepository tokens;
    @Autowired JdbcTemplate jdbc;
    @Autowired PasswordEncoder encoder;
    @Autowired MutableClock clock;
    @Autowired RefreshTokens hashes;
    @MockitoBean PasswordResetEmailService email;
    final List<PasswordResetTransactionService.IssuedReset> sent = new CopyOnWriteArrayList<>();
    private String oldHash;

    @BeforeAll void passwordHash() { oldHash = encoder.encode(OLD_PASSWORD); }

    @BeforeEach void clean() {
        clock.reset();
        for (String table : List.of("password_reset_tokens", "admin_profiles", "refresh_token_history", "auth_sessions",
                "external_identities", "pending_external_logins", "vehicles", "customers", "service_price_revisions", "room_service_configs", "building_service_configs", "catalog_services", "hosts", "accounts"))
            jdbc.update("delete from " + table);
        sent.clear();
        reset(email);
        doAnswer(invocation -> {
            assertFalse(TransactionSynchronizationManager.isActualTransactionActive());
            String raw = invocation.getArgument(1);
            assertTrue(tokens.findByTokenHash(hashes.hash(raw)).isPresent(), "Token must commit before email");
            sent.add(new PasswordResetTransactionService.IssuedReset(invocation.getArgument(0), raw));
            return null;
        }).when(email).send(anyString(), anyString());
    }

    @ParameterizedTest @EnumSource(AccountRole.class)
    void recoversEveryRoleWithoutLoginAndPreservesAccountData(AccountRole role) throws Exception {
        Account account = fixture(role, "user@example.test");
        var before = jdbc.queryForMap("select login_name, login_name_norm, role, status, created_at from accounts where id=?", account.getId());
        String raw = issue("  USER@EXAMPLE.TEST  ");
        assertEquals("user@example.test", sent.getFirst().recipient());
        validate(raw).andExpect(status().isOk()).andExpect(jsonPath("$.message").value(LINK_VALID));
        var local = new MockHttpSession();
        var result = mvc.perform(CsrfTestClient.protect(mvc, post(RESET).session(local))
                        .contentType(MediaType.APPLICATION_JSON).content(resetBody(raw, NEW_PASSWORD, NEW_PASSWORD)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.message").value(SUCCESS))
                .andExpect(jsonPath("$.data").isEmpty()).andReturn();
        assertTrue(local.isInvalid());
        for (String name : List.of("crm_access", "crm_refresh")) {
            String header = result.getResponse().getHeaders("Set-Cookie").stream().filter(h -> h.startsWith(name + "=")).findFirst().orElseThrow();
            assertTrue(header.contains("Max-Age=0"));
            assertTrue(header.contains("HttpOnly"));
            assertTrue(header.contains("SameSite=Lax"));
            assertTrue(header.contains("Path=" + (name.equals("crm_access") ? "/api;" : "/api/v1/auth;")));
        }
        assertEquals(before, jdbc.queryForMap("select login_name, login_name_norm, role, status, created_at from accounts where id=?", account.getId()));
        assertEquals(0, count("auth_sessions"));
        login(account.getLoginName(), OLD_PASSWORD).andExpect(status().isUnauthorized());
        login(account.getLoginName(), NEW_PASSWORD.trim()).andExpect(status().isUnauthorized());
        login(account.getLoginName(), NEW_PASSWORD).andExpect(status().isOk());
        validate(raw).andExpect(status().isBadRequest()).andExpect(jsonPath("$.message").value(LINK_INVALID));
        complete(raw, NEW_PASSWORD, NEW_PASSWORD).andExpect(status().isBadRequest()).andExpect(jsonPath("$.message").value(REQUEST_INVALID));
    }

    @Test void issuancePreservesPreviousTokensAndValidationDoesNotConsumeOrExtendThem() throws Exception {
        fixture(AccountRole.ADMIN, "user@example.test");
        String first = issue("user@example.test");
        var token = tokens.findByTokenHash(hashes.hash(first)).orElseThrow();
        assertEquals(Duration.ofMinutes(30), Duration.between(token.getCreatedAt(), token.getExpiresAt()));
        assertNotEquals(first, token.getTokenHash());
        assertEquals(64, token.getTokenHash().length());
        clock.advance(Duration.ofMinutes(5));
        String second = issue("user@example.test");
        for (String raw : List.of(first, first, second)) validate(raw).andExpect(status().isOk());
        var unchanged = tokens.findByTokenHash(hashes.hash(first)).orElseThrow();
        assertNull(unchanged.getUsedAt()); assertNull(unchanged.getInvalidatedAt());
        assertEquals(token.getExpiresAt(), unchanged.getExpiresAt());
        complete(first, NEW_PASSWORD, NEW_PASSWORD).andExpect(status().isOk());
        assertNotNull(tokens.findByTokenHash(hashes.hash(first)).orElseThrow().getUsedAt());
        assertNotNull(tokens.findByTokenHash(hashes.hash(second)).orElseThrow().getInvalidatedAt());
        validate(second).andExpect(status().isBadRequest());
    }

    @Test void expiresExactlyAtThirtyMinutesAndRechecksAfterFormWasOpened() throws Exception {
        fixture(AccountRole.ADMIN, "user@example.test");
        String raw = issue("user@example.test");
        clock.advance(Duration.ofMinutes(30).minusMillis(1));
        validate(raw).andExpect(status().isOk());
        clock.advance(Duration.ofMillis(1));
        validate(raw).andExpect(status().isBadRequest()).andExpect(jsonPath("$.message").value(LINK_INVALID));
        complete(raw, NEW_PASSWORD, NEW_PASSWORD).andExpect(status().isBadRequest()).andExpect(jsonPath("$.message").value(REQUEST_INVALID));
        assertTrue(encoder.matches(OLD_PASSWORD, accounts.findAll().getFirst().getPasswordHash()));
    }

    @Test void locksAfterOpeningFormPreventReset() throws Exception {
        Account account = fixture(AccountRole.ADMIN, "user@example.test");
        String raw = issue("user@example.test");
        validate(raw).andExpect(status().isOk());
        jdbc.update("update accounts set status='LOCKED' where id=?", account.getId());
        validate(raw).andExpect(status().isBadRequest()).andExpect(jsonPath("$.message").value(LINK_INVALID));
        complete(raw, NEW_PASSWORD, NEW_PASSWORD).andExpect(status().isBadRequest()).andExpect(jsonPath("$.message").value(REQUEST_INVALID));
        assertEquals(oldHash, accounts.findById(account.getId()).orElseThrow().getPasswordHash());
        assertNull(tokens.findByTokenHash(hashes.hash(raw)).orElseThrow().getUsedAt());
    }

    @Test void unknownAndLockedAccountsHaveIdenticalAcknowledgementsWithoutEmailOrToken() throws Exception {
        Account account = fixture(AccountRole.ADMIN, "locked@example.test");
        jdbc.update("update accounts set status='LOCKED' where id=?", account.getId());
        for (String address : List.of("unknown@example.test", "locked@example.test"))
            call(FORGOT, Map.of("email", address)).andExpect(status().isOk()).andExpect(jsonPath("$.message").value(ACCEPTED))
                    .andExpect(jsonPath("$.data").isEmpty());
        assertEquals(0, count("password_reset_tokens")); verifyNoInteractions(email);
    }

    @Test void ignoresContactEmailAndClientAccountIdsAndLeavesOtherAccountUntouched() throws Exception {
        Account target = fixture(AccountRole.HOST, "target@example.test");
        Account other = fixture(AccountRole.ADMIN, "other@example.test");
        jdbc.update("update hosts set business_email='contact@example.test' where account_id=?", target.getId());
        call(FORGOT, Map.of("email", "contact@example.test")).andExpect(status().isOk());
        verifyNoInteractions(email);
        String otherToken = issue("other@example.test");
        String raw = issue("target@example.test");
        call(RESET, Map.of("token", raw, "newPassword", NEW_PASSWORD, "confirmPassword", NEW_PASSWORD,
                        "accountId", other.getId(), "role", "ADMIN"))
                .andExpect(status().isOk());
        assertTrue(encoder.matches(NEW_PASSWORD, accounts.findById(target.getId()).orElseThrow().getPasswordHash()));
        assertEquals(oldHash, accounts.findById(other.getId()).orElseThrow().getPasswordHash());
        validate(otherToken).andExpect(status().isOk());
    }

    @Test void revokesAllDevicesAndBothCurrentAndRotatedRefreshTokens() throws Exception {
        Account account = fixture(AccountRole.ADMIN, "user@example.test");
        var first = login(account.getLoginName(), OLD_PASSWORD).andReturn();
        var second = login(account.getLoginName(), OLD_PASSWORD).andReturn();
        var rotated = callWithCookie("/api/v1/auth/refresh", cookie(second, "crm_refresh")).andExpect(status().isOk()).andReturn();
        String raw = issue(account.getLoginName());
        complete(raw, NEW_PASSWORD, NEW_PASSWORD).andExpect(status().isOk());
        assertEquals(2, jdbc.queryForObject("select count(*) from auth_sessions where revoked_at is not null", Integer.class));
        for (var grant : List.of(first, second, rotated)) {
            mvc.perform(get("/api/v1/auth/me").cookie(cookie(grant, "crm_access"))).andExpect(status().isUnauthorized());
            callWithCookie("/api/v1/auth/refresh", cookie(grant, "crm_refresh")).andExpect(status().isUnauthorized());
        }
    }

    @ParameterizedTest @CsvSource({"'',Vui lòng nhập email", "bad-email,Email không đúng định dạng"})
    void validatesEmail(String address, String message) throws Exception {
        call(FORGOT, Map.of("email", address)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(message)).andExpect(jsonPath("$.fieldErrors.email").value(message));
        assertEquals(0, count("password_reset_tokens")); verifyNoInteractions(email);
    }

    @Test void requiredPasswordErrorsAreOrderedAndNeverOverlaid() throws Exception {
        call(RESET, Map.of("newPassword", " ", "confirmPassword", ""))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.message").value(NEW_PASSWORD_REQUIRED))
                .andExpect(jsonPath("$.fieldErrors.newPassword").value(NEW_PASSWORD_REQUIRED))
                .andExpect(jsonPath("$.fieldErrors.confirmPassword").value(CONFIRM_PASSWORD_REQUIRED));
        call(RESET, Map.of("newPassword", NEW_PASSWORD)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(CONFIRM_PASSWORD_REQUIRED));
    }

    @ParameterizedTest @ValueSource(strings = {"short77", "mismatch", "multibyte"})
    void rejectsPasswordBusinessErrorsWithoutChangingTokenOrPassword(String scenario) throws Exception {
        Account account = fixture(AccountRole.ADMIN, "user@example.test");
        String raw = issue(account.getLoginName());
        String password = scenario.equals("short77") ? "short77" : scenario.equals("multibyte") ? "ấ".repeat(24) + "a" : NEW_PASSWORD;
        String confirmation = scenario.equals("mismatch") ? "different123" : password;
        String field = scenario.equals("mismatch") ? "confirmPassword" : "newPassword";
        String message = scenario.equals("short77") ? MIN_LENGTH : scenario.equals("multibyte") ? MAX_BYTES : MISMATCH;
        complete(raw, password, confirmation).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(message)).andExpect(jsonPath("$.fieldErrors." + field).value(message));
        assertEquals(oldHash, accounts.findById(account.getId()).orElseThrow().getPasswordHash());
        validate(raw).andExpect(status().isOk());
    }

    @ParameterizedTest @ValueSource(strings = {"12345678", "ấấấấấấấấấấấấấấấấấấấấấấấấ"})
    void acceptsEightCharactersAndExactlySeventyTwoUtf8Bytes(String password) throws Exception {
        fixture(AccountRole.ADMIN, "user@example.test");
        complete(issue("user@example.test"), password, password).andExpect(status().isOk());
    }

    @Test void allowsNewPasswordEqualToOldPassword() throws Exception {
        fixture(AccountRole.ADMIN, "user@example.test");
        complete(issue("user@example.test"), OLD_PASSWORD, OLD_PASSWORD).andExpect(status().isOk());
    }

    @ParameterizedTest @NullAndEmptySource @ValueSource(strings = {"bad-token", "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA"})
    void missingMalformedAndUnknownTokensSharePublicErrors(String raw) throws Exception {
        Map<String, String> body = raw == null ? Map.of() : Map.of("token", raw);
        call(VALIDATE, body).andExpect(status().isBadRequest()).andExpect(jsonPath("$.message").value(LINK_INVALID))
                .andExpect(jsonPath("$.fieldErrors").isEmpty());
        Map<String, String> reset = new HashMap<>(body);
        reset.put("newPassword", NEW_PASSWORD); reset.put("confirmPassword", NEW_PASSWORD);
        call(RESET, reset).andExpect(status().isBadRequest()).andExpect(jsonPath("$.message").value(REQUEST_INVALID));
    }

    @Test void publicEndpointsIgnoreStaleJwtAndRequireRealCsrfHandshake() throws Exception {
        fixture(AccountRole.ADMIN, "user@example.test");
        String raw = issue("user@example.test");
        Map<String, Object> bodies = Map.of(FORGOT, Map.of("email", "user@example.test"), VALIDATE, Map.of("token", raw),
                RESET, Map.of("token", raw, "newPassword", NEW_PASSWORD, "confirmPassword", NEW_PASSWORD));
        for (String route : List.of(FORGOT, VALIDATE, RESET)) {
            mvc.perform(post(route).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(bodies.get(route))))
                    .andExpect(status().isForbidden()).andExpect(header().string("Cache-Control", "no-store"));
            var bootstrap = mvc.perform(get("/api/v1/auth/csrf")).andReturn();
            mvc.perform(post(route).cookie(cookie(bootstrap, "crm_csrf")).header("X-CSRF-TOKEN", "wrong")
                    .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(bodies.get(route))))
                    .andExpect(status().isForbidden());
            mvc.perform(CsrfTestClient.protect(mvc, post(route)).cookie(new Cookie("crm_access", "expired-or-revoked"))
                            .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(bodies.get(route))))
                    .andExpect(status().isOk()).andExpect(header().string("Cache-Control", "no-store"));
        }
    }

    @Test @ExtendWith(OutputCaptureExtension.class)
    void emailFailureKeepsCommittedTokenAndDoesNotLeakSensitiveDetails(CapturedOutput output) throws Exception {
        fixture(AccountRole.ADMIN, "user@example.test");
        doThrow(new IllegalStateException("private-api-key private-token private-email-body")).when(email).send(anyString(), anyString());
        call(FORGOT, Map.of("email", "user@example.test")).andExpect(status().isOk()).andExpect(jsonPath("$.message").value(ACCEPTED));
        assertEquals(1, count("password_reset_tokens"));
        for (String secret : List.of("private-api-key", "private-token", "private-email-body")) assertFalse(output.getAll().contains(secret));
    }

    @Test void malformedBodiesAndValidationErrorsAreNotCacheable() throws Exception {
        for (String route : List.of(FORGOT, VALIDATE, RESET)) {
            for (String payload : List.of("{", "null"))
                mvc.perform(CsrfTestClient.protect(mvc, post(route)).contentType(MediaType.APPLICATION_JSON).content(payload))
                        .andExpect(status().isBadRequest()).andExpect(jsonPath("$.message").value(INVALID_DATA))
                        .andExpect(header().string("Cache-Control", "no-store"));
        }
    }

    @Test void openApiDocumentsCsrfWithoutRequiringAccessCookie() throws Exception {
        var doc = json.readTree(mvc.perform(get("/v3/api-docs")).andReturn().getResponse().getContentAsString());
        for (String route : List.of(FORGOT, VALIDATE, RESET)) {
            var operation = doc.get("paths").get(route).get("post");
            assertTrue(operation.get("security").toString().contains("csrfHeader"));
            assertFalse(operation.get("security").toString().contains("accessCookie"));
            for (String code : route.equals(FORGOT) ? List.of("200", "400", "403") : List.of("200", "400", "403", "500"))
                assertTrue(operation.get("responses").has(code));
        }
    }

    @Test void sensitiveDtoToStringsAreRedacted() {
        for (Object dto : List.of(new ResetPasswordRequest("secret-token", "secret-password", "secret-confirm"),
                new ValidatePasswordResetTokenRequest("secret-token"), new PasswordResetTransactionService.IssuedReset("user@example.test", "secret-token")))
            assertFalse(dto.toString().contains("secret-"));
    }

    Account fixture(AccountRole role, String address) {
        Account account = accounts.saveAndFlush(new Account(address, oldHash, role));
        if (role == AccountRole.HOST) hosts.saveAndFlush(new Host(account,
                new BrandInfo(address, null, "+849" + Math.abs(address.hashCode()), address, null)));
        if (role == AccountRole.CUSTOMER) {
            Account owner = accounts.saveAndFlush(new Account("owner@example.test", oldHash, AccountRole.HOST));
            Host host = hosts.saveAndFlush(new Host(owner, new BrandInfo("Owner", null, "+84901234567", "owner@example.test", null)));
            jdbc.update("insert into customers(id, full_name, host_id, account_id) values(?,?,?,?)", UUID.randomUUID(), "Customer", host.getId(), account.getId());
        }
        return account;
    }

    String issue(String address) throws Exception {
        call(FORGOT, Map.of("email", address)).andExpect(status().isOk()).andExpect(jsonPath("$.message").value(ACCEPTED));
        return sent.getLast().token();
    }
    ResultActions call(String route, Object body) throws Exception {
        return mvc.perform(CsrfTestClient.protect(mvc, post(route)).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body)));
    }
    ResultActions validate(String raw) throws Exception { return call(VALIDATE, Map.of("token", raw)); }
    ResultActions complete(String raw, String password, String confirmation) throws Exception {
        return call(RESET, Map.of("token", raw, "newPassword", password, "confirmPassword", confirmation));
    }
    String resetBody(String raw, String password, String confirmation) {
        return json.writeValueAsString(Map.of("token", raw, "newPassword", password, "confirmPassword", confirmation));
    }
    ResultActions login(String address, String password) throws Exception { return call("/api/v1/auth/login", Map.of("loginName", address, "password", password)); }
    ResultActions callWithCookie(String route, Cookie cookie) throws Exception { return mvc.perform(CsrfTestClient.protect(mvc, post(route)).cookie(cookie)); }
    int count(String table) { return jdbc.queryForObject("select count(*) from " + table, Integer.class); }
}
