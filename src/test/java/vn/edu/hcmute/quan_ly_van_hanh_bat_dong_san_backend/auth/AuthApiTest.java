package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.auth;

import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.test.web.servlet.*;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.ObjectMapper;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.BrandInfo;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.RefreshTokens;
import java.time.Duration;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AuthMessages.*;

@SpringBootTest(properties = "uc02.api-tests=true")
@AutoConfigureMockMvc
@Import(AuthTestConfiguration.class)
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class AuthApiTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired AccountRepository accounts;
    @Autowired HostRepository hosts;
    @Autowired JdbcTemplate jdbc;
    @Autowired PasswordEncoder encoder;
    @Autowired MutableClock clock;
    @Autowired JwtEncoder jwt;
    @Autowired JwtDecoder decoder;
    @Autowired RefreshTokens hashes;
    private String passwordHash;
    protected final String password = "  password123  ";

    @BeforeAll void hashPassword() { passwordHash = encoder.encode(password); }
    @BeforeEach void reset() {
        MeterTestCleanup.clear(jdbc);
        clock.reset();
        for (String table : List.of("password_reset_tokens", "admin_profiles", "refresh_token_history", "auth_sessions", "external_identities", "pending_external_logins", "vehicles", "customers", "service_price_revisions", "room_service_configs", "building_service_configs", "catalog_services", "hosts", "accounts"))
            jdbc.update("delete from " + table);
    }

    @ParameterizedTest @EnumSource(AccountRole.class)
    void allRolesLoginWithTrustedScopeAndCookieTokens(AccountRole role) throws Exception {
        Account account = fixture(role, "user");
        var result = login("  USER  ", password).andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value(LOGIN_SUCCESS))
                .andExpect(jsonPath("$.data.role").value(role.name()))
                .andExpect(jsonPath("$.data.accountId").value(account.getId().toString())).andReturn();
        String body = result.getResponse().getContentAsString();
        assertFalse(body.contains("Token"));
        assertFalse(body.contains(password));
        assertFalse(body.contains("passwordHash"));
        for (String header : result.getResponse().getHeaders("Set-Cookie")) {
            if (!header.startsWith("crm_access=") && !header.startsWith("crm_refresh=")) continue;
            assertTrue(header.contains("HttpOnly"));
            assertTrue(header.contains("SameSite=Lax"));
        }
        var token = decoder.decode(cookie(result, "crm_access").getValue());
        assertEquals(Duration.ofMinutes(15), Duration.between(token.getIssuedAt(), token.getExpiresAt()));
        mvc.perform(get("/api/v1/auth/me").cookie(cookie(result, "crm_access")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.role").value(role.name()));
    }

    @Test void customerCanLoginWithNormalizedVietnamesePhoneFormats() throws Exception {
        Account account = fixture(AccountRole.CUSTOMER, "0901234567");
        for (String variant : List.of("0901234567", "+84 901 234 567", "84901234567", "090-123.4567")) {
            login(variant, password).andExpect(status().isOk())
                    .andExpect(jsonPath("$.message").value(LOGIN_SUCCESS))
                    .andExpect(jsonPath("$.data.role").value("CUSTOMER"))
                    .andExpect(jsonPath("$.data.accountId").value(account.getId().toString()));
        }
    }

    @Test void blankFieldsReturnBothErrorsAndMalformedJsonDoesNotLeakInput() throws Exception {
        login(" ", " ").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.loginName").value(LOGIN_REQUIRED))
                .andExpect(jsonPath("$.fieldErrors.password").value(PASSWORD_REQUIRED));
        login("", "valid").andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors.loginName").value(LOGIN_REQUIRED));
        login("valid", "").andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors.password").value(PASSWORD_REQUIRED));
        var bad = mvc.perform(CsrfTestClient.protect(mvc, post("/api/v1/auth/login")).contentType(MediaType.APPLICATION_JSON)
                .content("{\"password\":\"do-not-expose\"")).andExpect(status().isBadRequest()).andReturn();
        assertFalse(bad.getResponse().getContentAsString().contains("do-not-expose"));
    }

    @Test void unknownAndWrongPasswordsUseSameMessageAndPreserveWhitespace() throws Exception {
        fixture(AccountRole.ADMIN, "user");
        login("missing", password).andExpect(status().isUnauthorized()).andExpect(jsonPath("$.message").value(INVALID_CREDENTIALS));
        login("user", password.trim()).andExpect(status().isUnauthorized()).andExpect(jsonPath("$.message").value(INVALID_CREDENTIALS));
        assertEquals(0, count("auth_sessions"));
    }

    @Test void lockedStatusIsDisclosedOnlyAfterCorrectPassword() throws Exception {
        Account account = fixture(AccountRole.ADMIN, "user");
        jdbc.update("update accounts set status='LOCKED' where id=?", account.getId());
        login("user", "wrong").andExpect(status().isUnauthorized()).andExpect(jsonPath("$.message").value(INVALID_CREDENTIALS));
        login("user", password).andExpect(status().isForbidden()).andExpect(jsonPath("$.message").value(LOCKED));
        assertEquals(0, count("auth_sessions"));
    }

    @Test void missingBusinessProfileDoesNotCreateSession() throws Exception {
        accounts.saveAndFlush(new Account("user", passwordHash, AccountRole.HOST));
        login("user", password).andExpect(status().isForbidden()).andExpect(jsonPath("$.message").value(PROFILE_MISSING));
        assertEquals(0, count("auth_sessions"));
    }

    @Test void requestRoleAndScopeCannotEscalatePrivileges() throws Exception {
        fixture(AccountRole.HOST, "user");
        mvc.perform(CsrfTestClient.protect(mvc, post("/api/v1/auth/login")).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("loginName", "user", "password", password,
                        "role", "ADMIN", "hostId", UUID.randomUUID().toString()))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.role").value("HOST"));
    }

    @Test void rotationHashesTokensAndReplayRevokesCommittedSession() throws Exception {
        fixture(AccountRole.ADMIN, "user");
        var first = login("user", password).andReturn();
        String raw = cookie(first, "crm_refresh").getValue();
        var next = refresh(cookie(first, "crm_refresh")).andExpect(status().isOk()).andReturn();
        assertNotEquals(raw, cookie(next, "crm_refresh").getValue());
        assertEquals(hashes.hash(raw), jdbc.queryForObject("select token_hash from refresh_token_history", String.class));
        assertNotEquals(raw, jdbc.queryForObject("select token_hash from auth_sessions", String.class));
        refresh(cookie(first, "crm_refresh")).andExpect(status().isUnauthorized());
        assertNotNull(jdbc.queryForObject("select revoked_at from auth_sessions", Object.class));
        refresh(cookie(next, "crm_refresh")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/auth/me").cookie(cookie(next, "crm_access"))).andExpect(status().isUnauthorized());
    }

    @Test void expiredAccessDoesNotBlockRefreshAndBackgroundRefreshDoesNotExtendIdleExpiry() throws Exception {
        fixture(AccountRole.ADMIN, "user");
        var first = login("user", password).andReturn();
        Object expiry = jdbc.queryForObject("select expires_at from auth_sessions", Object.class);
        clock.advance(Duration.ofMinutes(15));
        mvc.perform(get("/api/v1/auth/me").cookie(cookie(first, "crm_access"))).andExpect(status().isUnauthorized());
        var next = mvc.perform(CsrfTestClient.protect(mvc, post("/api/v1/auth/refresh")).cookie(cookie(first, "crm_access"), cookie(first, "crm_refresh")))
                .andExpect(status().isOk()).andReturn();
        mvc.perform(get("/api/v1/auth/me").cookie(cookie(next, "crm_access"))).andExpect(status().isOk());
        assertEquals(expiry, jdbc.queryForObject("select expires_at from auth_sessions", Object.class));
    }

    @Test void sessionIdleAndAbsoluteExpiryRejectRefresh() throws Exception {
        fixture(AccountRole.ADMIN, "user");
        var first = login("user", password).andReturn();
        clock.advance(Duration.ofDays(7));
        refresh(cookie(first, "crm_refresh")).andExpect(status().isUnauthorized());
        clock.reset();
        var second = login("user", password).andReturn();
        jdbc.update("update auth_sessions set last_activity_at=?, expires_at=absolute_expires_at where token_hash=?",
                java.sql.Timestamp.from(clock.instant().plus(Duration.ofDays(29))), hashes.hash(cookie(second, "crm_refresh").getValue()));
        clock.advance(Duration.ofDays(30));
        refresh(cookie(second, "crm_refresh")).andExpect(status().isUnauthorized());
        refresh(new Cookie("crm_refresh", "invalid")).andExpect(status().isUnauthorized());
    }

    @Test void logoutImmediatelyRevokesAccessAndWorksWithExpiredAccess() throws Exception {
        fixture(AccountRole.ADMIN, "user");
        var first = login("user", password).andReturn();
        mvc.perform(CsrfTestClient.protect(mvc, post("/api/v1/auth/logout")).cookie(cookie(first, "crm_refresh"), cookie(first, "crm_access")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.message").value(LOGOUT_SUCCESS));
        mvc.perform(get("/api/v1/auth/me").cookie(cookie(first, "crm_access"))).andExpect(status().isUnauthorized());
        var second = login("user", password).andReturn();
        clock.advance(Duration.ofMinutes(16));
        mvc.perform(CsrfTestClient.protect(mvc, post("/api/v1/auth/logout")).cookie(cookie(second, "crm_refresh"), cookie(second, "crm_access")))
                .andExpect(status().isOk());
        refresh(cookie(second, "crm_refresh")).andExpect(status().isUnauthorized());
        mvc.perform(CsrfTestClient.protect(mvc, post("/api/v1/auth/logout"))).andExpect(status().isOk());
    }

    @ParameterizedTest @EnumSource(AccountRole.class)
    void logoutRevokesOnlyCurrentDeviceForEveryRole(AccountRole role) throws Exception {
        Account account = fixture(role, "user");
        var current = login("user", password).andReturn();
        var other = login("user", password).andReturn();
        UUID otherId = sessionId(other);
        var otherState = sessionState(otherId);
        var result = logout(cookie(current, "crm_refresh"), cookie(current, "crm_access"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value(200))
                .andExpect(jsonPath("$.message").value(LOGOUT_SUCCESS))
                .andExpect(content().json("{\"status\":200,\"message\":\"Đăng xuất thành công\",\"data\":null}"))
                .andExpect(header().string("Cache-Control", "no-store")).andReturn();
        assertDeletedCookie(result, "crm_access", "/api");
        assertDeletedCookie(result, "crm_refresh", "/api/v1/auth");
        assertDeletedCookie(result, "crm_csrf", "/api");
        mvc.perform(get("/api/v1/auth/me").cookie(cookie(current, "crm_access"))).andExpect(status().isUnauthorized());
        refresh(cookie(current, "crm_refresh")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/auth/me").cookie(cookie(other, "crm_access"))).andExpect(status().isOk());
        assertEquals(otherState, sessionState(otherId));
        refresh(cookie(other, "crm_refresh")).andExpect(status().isOk());
        assertEquals(2, count("auth_sessions"));
        assertTrue(accounts.findById(account.getId()).isPresent());
    }

    @ParameterizedTest @ValueSource(booleans = {true, false})
    void refreshCookieTakesPrecedenceOverAnotherSessionsAccessCookie(boolean sameAccount) throws Exception {
        fixture(AccountRole.ADMIN, "user");
        var accessSession = login("user", password).andReturn();
        if (!sameAccount) fixture(AccountRole.ADMIN, "other");
        var refreshSession = login(sameAccount ? "user" : "other", password).andReturn();
        UUID accessId = sessionId(accessSession);
        var before = sessionState(accessId);
        logout(cookie(refreshSession, "crm_refresh"), cookie(accessSession, "crm_access")).andExpect(status().isOk());
        assertEquals(before, sessionState(accessId));
        mvc.perform(get("/api/v1/auth/me").cookie(cookie(accessSession, "crm_access"))).andExpect(status().isOk());
        mvc.perform(get("/api/v1/auth/me").cookie(cookie(refreshSession, "crm_access"))).andExpect(status().isUnauthorized());
        assertEquals(1, jdbc.queryForObject("select count(*) from auth_sessions where revoked_at is not null", Integer.class));
    }

    @Test void historicalRefreshTokenSelectsItsSessionAndAllRotatedTokensStopWorking() throws Exception {
        fixture(AccountRole.ADMIN, "user");
        var first = login("user", password).andReturn();
        var rotated = refresh(cookie(first, "crm_refresh")).andExpect(status().isOk()).andReturn();
        logout(cookie(first, "crm_refresh")).andExpect(status().isOk());
        for (var grant : List.of(first, rotated)) {
            mvc.perform(get("/api/v1/auth/me").cookie(cookie(grant, "crm_access"))).andExpect(status().isUnauthorized());
            refresh(cookie(grant, "crm_refresh")).andExpect(status().isUnauthorized());
        }
        assertEquals(1, count("refresh_token_history"));
    }

    @Test void validAccessCookieIsUsedWhenRefreshIsAbsentMalformedOrUnknown() throws Exception {
        fixture(AccountRole.ADMIN, "user");
        for (String raw : List.of("", "invalid", hashes.generate())) {
            var grant = login("user", password).andReturn();
            var request = CsrfTestClient.protect(mvc, post("/api/v1/auth/logout"))
                    .cookie(cookie(grant, "crm_access"));
            if (!raw.isEmpty()) request.cookie(new Cookie("crm_refresh", raw));
            mvc.perform(request).andExpect(status().isOk());
            mvc.perform(get("/api/v1/auth/me").cookie(cookie(grant, "crm_access"))).andExpect(status().isUnauthorized());
            refresh(cookie(grant, "crm_refresh")).andExpect(status().isUnauthorized());
        }
    }

    @Test void untrustedAccessClaimsAndClientIdsCannotSelectAVictimSession() throws Exception {
        Account account = fixture(AccountRole.ADMIN, "user");
        var grant = login("user", password).andReturn();
        UUID id = sessionId(grant);
        var before = sessionState(id);
        var invalid = List.of(cookie(grant, "crm_access").getValue() + "tampered",
                logoutToken(null, id.toString(), "ADMIN"), logoutToken(account.getId().toString(), null, "ADMIN"),
                logoutToken(account.getId().toString(), id.toString(), null),
                logoutToken(account.getId().toString(), id.toString(), "HOST"),
                logoutToken(UUID.randomUUID().toString(), id.toString(), "ADMIN"),
                logoutToken("invalid-uuid", id.toString(), "ADMIN"),
                logoutToken(account.getId().toString(), "invalid-uuid", "ADMIN"),
                signed(account.getId(), id, "wrong", "crm-web", true),
                signed(account.getId(), id, "crm-backend", "wrong", true),
                signed(account.getId(), id, "crm-backend", "crm-web", false));
        for (String token : invalid) {
            mvc.perform(CsrfTestClient.protect(mvc, post("/api/v1/auth/logout"))
                            .cookie(new Cookie("crm_access", token))
                            .param("sessionId", id.toString()).param("accountId", account.getId().toString())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(json.writeValueAsString(Map.of("sessionId", id, "accountId", account.getId(), "role", "ADMIN"))))
                    .andExpect(status().isOk());
            assertEquals(before, sessionState(id));
        }
        clock.advance(Duration.ofMinutes(16));
        logout(cookie(grant, "crm_access")).andExpect(status().isOk());
        assertEquals(before, sessionState(id));
        refresh(cookie(grant, "crm_refresh")).andExpect(status().isOk());
    }

    @ParameterizedTest @ValueSource(longs = {7, 30})
    void expiredSessionLogoutDoesNotChangeAnySessionMetadata(long days) throws Exception {
        fixture(AccountRole.ADMIN, "user");
        var grant = login("user", password).andReturn();
        UUID id = sessionId(grant);
        if (days == 30) jdbc.update("update auth_sessions set expires_at=absolute_expires_at where id=?", id);
        var before = sessionState(id);
        clock.advance(Duration.ofDays(days));
        logout(cookie(grant, "crm_refresh"), cookie(grant, "crm_access")).andExpect(status().isOk());
        assertEquals(before, sessionState(id));
    }

    @Test void retryAfterLostResponseIsIdempotentWithOldCookiesOrNoCookies() throws Exception {
        fixture(AccountRole.ADMIN, "user");
        var grant = login("user", password).andReturn();
        UUID id = sessionId(grant);
        logout(cookie(grant, "crm_refresh"), cookie(grant, "crm_access")).andExpect(status().isOk());
        var revoked = sessionState(id);
        assertNotNull(revoked.get("revoked_at"));
        clock.advance(Duration.ofMinutes(1));
        logout(cookie(grant, "crm_refresh"), cookie(grant, "crm_access")).andExpect(status().isOk());
        logout().andExpect(status().isOk()).andExpect(jsonPath("$.message").value(LOGOUT_SUCCESS));
        assertEquals(revoked, sessionState(id));
    }

    @Test void logoutRequiresValidCsrfBeforeTouchingTheSession() throws Exception {
        fixture(AccountRole.ADMIN, "user");
        var grant = login("user", password).andReturn();
        UUID id = sessionId(grant);
        var before = sessionState(id);
        var missing = mvc.perform(post("/api/v1/auth/logout").cookie(cookie(grant, "crm_refresh")))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.message").value(CSRF_INVALID)).andReturn();
        var bootstrap = mvc.perform(get("/api/v1/auth/csrf")).andReturn();
        var invalid = mvc.perform(post("/api/v1/auth/logout").cookie(cookie(grant, "crm_refresh"), cookie(bootstrap, "crm_csrf"))
                        .header("X-CSRF-TOKEN", "invalid"))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.message").value(CSRF_INVALID)).andReturn();
        for (var result : List.of(missing, invalid)) assertNoAuthCookieChanges(result);
        assertEquals(before, sessionState(id));
    }

    @Test void successfulLogoutInvalidatesTheLocalHttpSession() throws Exception {
        fixture(AccountRole.ADMIN, "user");
        var grant = login("user", password).andReturn();
        var local = new MockHttpSession();
        local.setAttribute("pendingLogin", "local-state");
        mvc.perform(CsrfTestClient.protect(mvc, post("/api/v1/auth/logout").session(local))
                        .cookie(cookie(grant, "crm_refresh")))
                .andExpect(status().isOk());
        assertTrue(local.isInvalid());
    }

    @Test void lockingAccountAfterLoginImmediatelyDeniesAccessAndRevokesRefresh() throws Exception {
        Account account = fixture(AccountRole.ADMIN, "user");
        var login = login("user", password).andReturn();
        jdbc.update("update accounts set status='LOCKED' where id=?", account.getId());
        mvc.perform(get("/api/v1/auth/me").cookie(cookie(login, "crm_access"))).andExpect(status().isForbidden());
        refresh(cookie(login, "crm_refresh")).andExpect(status().isForbidden());
        assertNotNull(jdbc.queryForObject("select revoked_at from auth_sessions", Object.class));
    }

    @Test void tamperedClaimsWrongIssuerAudienceSignatureAndMissingExpiryAreRejected() throws Exception {
        Account account = fixture(AccountRole.ADMIN, "user");
        var result = login("user", password).andReturn();
        UUID sid = UUID.fromString(decoder.decode(cookie(result, "crm_access").getValue()).getClaimAsString("sid"));
        for (String invalid : List.of(signed(account.getId(), sid, "wrong", "crm-web", true),
                signed(account.getId(), sid, "crm-backend", "wrong", true),
                signed(UUID.randomUUID(), sid, "crm-backend", "crm-web", true),
                signed(account.getId(), sid, "crm-backend", "crm-web", false)))
            mvc.perform(get("/api/v1/auth/me").cookie(new Cookie("crm_access", invalid))).andExpect(status().isUnauthorized());
        String[] pieces = cookie(result, "crm_access").getValue().split("\\.");
        pieces[1] = Base64.getUrlEncoder().withoutPadding().encodeToString("{\"role\":\"HOST\"}".getBytes());
        mvc.perform(get("/api/v1/auth/me").cookie(new Cookie("crm_access", String.join(".", pieces)))).andExpect(status().isUnauthorized());
    }

    @Test void realCsrfCookieHeaderHandshakeAndCorsAreEnforced() throws Exception {
        fixture(AccountRole.ADMIN, "user");
        mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON).content(payload("user", password)))
                .andExpect(status().isForbidden());
        var bootstrap = mvc.perform(get("/api/v1/auth/csrf")).andExpect(status().isOk()).andReturn();
        String csrfToken = json.readTree(bootstrap.getResponse().getContentAsString()).at("/data/token").asText();
        mvc.perform(post("/api/v1/auth/login").cookie(cookie(bootstrap, "crm_csrf")).header("X-CSRF-TOKEN", csrfToken)
                .contentType(MediaType.APPLICATION_JSON).content(payload("user", password))).andExpect(status().isOk());
        mvc.perform(post("/api/v1/auth/refresh").cookie(cookie(bootstrap, "crm_csrf")).header("X-CSRF-TOKEN", "bad"))
                .andExpect(status().isForbidden());
        mvc.perform(options("/api/v1/auth/login").header("Origin", "http://localhost:3000")
                .header("Access-Control-Request-Method", "POST").header("Access-Control-Request-Headers", "X-CSRF-TOKEN"))
                .andExpect(status().isOk()).andExpect(header().string("Access-Control-Allow-Credentials", "true"));
        mvc.perform(options("/api/v1/auth/login").header("Origin", "https://evil.example")
                .header("Access-Control-Request-Method", "POST")).andExpect(status().isForbidden());
    }

    @Test @ExtendWith(OutputCaptureExtension.class)
    void csrfFailuresExplainTheCauseAndLogWithoutCredentials(CapturedOutput output) throws Exception {
        mvc.perform(post("/api/v1/auth/login").queryParam("sensitive", "private-query-value")
                        .contentType(MediaType.APPLICATION_JSON).content(payload("user", "private-password-value")))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.message").value(CSRF_INVALID));
        var bootstrap = mvc.perform(get("/api/v1/auth/csrf")).andReturn();
        mvc.perform(post("/api/v1/auth/login").cookie(cookie(bootstrap, "crm_csrf"))
                        .header("X-CSRF-TOKEN", "private-invalid-token")
                        .contentType(MediaType.APPLICATION_JSON).content(payload("user", "private-password-value")))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.message").value(CSRF_INVALID));
        assertTrue(output.getAll().contains("Security rejected POST /api/v1/auth/login: status=403 reason=MissingCsrfTokenException"));
        assertTrue(output.getAll().contains("reason=InvalidCsrfTokenException"));
        for (String secret : List.of("private-password-value", "private-query-value", "private-invalid-token",
                cookie(bootstrap, "crm_csrf").getValue())) assertFalse(output.getAll().contains(secret));
        assertEquals(0, count("auth_sessions"));
    }

    @Test void hostAndCustomerCannotReadOtherScopesAndOnlyBusinessSuccessExtendsActivity() throws Exception {
        fixture(AccountRole.HOST, "hostA");
        UUID hostA = jdbc.queryForObject("select id from hosts", UUID.class);
        fixture(AccountRole.HOST, "hostB");
        UUID hostB = jdbc.queryForObject("select id from hosts where id<>?", UUID.class, hostA);
        Account customer = accounts.saveAndFlush(new Account("customer", passwordHash, AccountRole.CUSTOMER));
        UUID own = customer(hostA, customer.getId()), sibling = customer(hostA, null), foreign = customer(hostB, null);
        var hostLogin = login("hostA", password).andReturn();
        mvc.perform(get("/api/test/customers/" + foreign).cookie(cookie(hostLogin, "crm_access"))).andExpect(status().isForbidden());
        var userLogin = login("customer", password).andReturn();
        Object before = jdbc.queryForObject("select last_activity_at from auth_sessions where account_id=?", Object.class, customer.getId());
        clock.advance(Duration.ofMinutes(1));
        mvc.perform(get("/api/test/customers/" + sibling).cookie(cookie(userLogin, "crm_access"))).andExpect(status().isForbidden());
        mvc.perform(get("/api/test/customers/" + foreign).cookie(cookie(userLogin, "crm_access"))).andExpect(status().isForbidden());
        mvc.perform(get("/api/test/poll").cookie(cookie(userLogin, "crm_access"))).andExpect(status().isOk());
        assertEquals(before, jdbc.queryForObject("select last_activity_at from auth_sessions where account_id=?", Object.class, customer.getId()));
        mvc.perform(get("/api/test/customers/" + own).cookie(cookie(userLogin, "crm_access"))).andExpect(status().isOk());
        assertNotEquals(before, jdbc.queryForObject("select last_activity_at from auth_sessions where account_id=?", Object.class, customer.getId()));
    }

    protected Account fixture(AccountRole role, String name) {
        Account account = accounts.saveAndFlush(new Account(name, passwordHash, role));
        if (role == AccountRole.HOST) hosts.saveAndFlush(new Host(account,
                new BrandInfo(name, null, "+849" + Math.abs(name.hashCode()), (name.contains("@") ? name.toLowerCase() : name.toLowerCase() + "@example.com"), null)));
        if (role == AccountRole.CUSTOMER) {
            Account owner = accounts.saveAndFlush(new Account("owner", passwordHash, AccountRole.HOST));
            Host host = hosts.saveAndFlush(new Host(owner, new BrandInfo("Owner", null, "+84901234567", "owner@example.com", null)));
            customer(host.getId(), account.getId());
        }
        return account;
    }

    private UUID customer(UUID host, UUID account) {
        UUID id = UUID.randomUUID();
        jdbc.update("insert into customers(id, full_name, host_id, account_id) values(?,?,?,?)", id, "Customer", host, account);
        return id;
    }

    private ResultActions login(String name, String password) throws Exception {
        return mvc.perform(CsrfTestClient.protect(mvc, post("/api/v1/auth/login")).contentType(MediaType.APPLICATION_JSON).content(payload(name, password)));
    }
    private String payload(String name, String password) { return json.writeValueAsString(Map.of("loginName", name, "password", password)); }
    private ResultActions refresh(Cookie refresh) throws Exception { return mvc.perform(CsrfTestClient.protect(mvc, post("/api/v1/auth/refresh")).cookie(refresh)); }
    private ResultActions logout(Cookie... cookies) throws Exception {
        var request = CsrfTestClient.protect(mvc, post("/api/v1/auth/logout"));
        if (cookies.length > 0) request.cookie(cookies);
        return mvc.perform(request);
    }
    private UUID sessionId(MvcResult grant) {
        return UUID.fromString(decoder.decode(cookie(grant, "crm_access").getValue()).getClaimAsString("sid"));
    }
    private Map<String, Object> sessionState(UUID id) {
        return jdbc.queryForMap("select revoked_at, created_at, last_activity_at, expires_at, absolute_expires_at from auth_sessions where id=?", id);
    }
    private String logoutToken(String subject, String sid, String role) {
        var claims = JwtClaimsSet.builder().issuer("crm-backend").audience(List.of("crm-web"))
                .issuedAt(clock.instant()).expiresAt(clock.instant().plusSeconds(900));
        if (subject != null) claims.subject(subject);
        if (sid != null) claims.claim("sid", sid);
        if (role != null) claims.claim("role", role);
        return jwt.encode(JwtEncoderParameters.from(JwsHeader.with(SignatureAlgorithm.RS256).build(), claims.build())).getTokenValue();
    }
    private void assertDeletedCookie(MvcResult result, String name, String path) {
        var headers = result.getResponse().getHeaders("Set-Cookie").stream().filter(h -> h.startsWith(name + "=")).toList();
        assertEquals(1, headers.size());
        String header = headers.getFirst();
        assertTrue(header.contains("Path=" + path + ";"));
        assertTrue(header.contains("Max-Age=0"));
        assertTrue(header.contains("HttpOnly"));
        if (!name.equals("crm_csrf")) assertTrue(header.contains("SameSite=Lax"));
        assertFalse(header.contains("Domain="));
    }
    static void assertNoAuthCookieChanges(MvcResult result) {
        assertTrue(result.getResponse().getHeaders("Set-Cookie").stream()
                .noneMatch(h -> h.startsWith("crm_access=") || h.startsWith("crm_refresh=")));
    }
    static Cookie cookie(MvcResult result, String name) {
        return result.getResponse().getHeaders("Set-Cookie").stream().filter(h -> h.startsWith(name + "="))
                .map(h -> new Cookie(name, h.substring(name.length() + 1, h.indexOf(';')))).findFirst().orElseThrow();
    }
    private int count(String table) { return jdbc.queryForObject("select count(*) from " + table, Integer.class); }
    private String signed(UUID account, UUID sid, String issuer, String audience, boolean exp) {
        var claims = JwtClaimsSet.builder().issuer(issuer).audience(List.of(audience)).subject(account.toString())
                .claim("sid", sid.toString()).claim("role", "ADMIN").issuedAt(clock.instant());
        if (exp) claims.expiresAt(clock.instant().plusSeconds(900));
        return jwt.encode(JwtEncoderParameters.from(JwsHeader.with(SignatureAlgorithm.RS256).build(), claims.build())).getTokenValue();
    }
}
