package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.auth;

import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.*;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.*;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.client.registration.*;
import org.springframework.security.oauth2.core.*;
import org.springframework.test.web.servlet.*;
import tools.jackson.databind.ObjectMapper;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AccountRole;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.security.GoogleLoginHandlers;
import java.time.Duration;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {"app.auth.google-enabled=true", "GOOGLE_CLIENT_ID=test-client", "GOOGLE_CLIENT_SECRET=test-secret",
        "AUTH_GOOGLE_REDIRECT_URI=http://localhost/api/v1/auth/google/callback"})
@AutoConfigureMockMvc
@Import({AuthTestConfiguration.class, GoogleOidcFlowTest.ProviderConfiguration.class})
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class GoogleOidcFlowTest {
    private static final FakeOidcProvider provider = new FakeOidcProvider();
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired AccountRepository accounts;
    @Autowired ExternalIdentityRepository identities;
    @Autowired JdbcTemplate jdbc;
    @Autowired PasswordEncoder encoder;
    @Autowired MutableClock clock;
    private Account account;
    private String hash;

    @BeforeAll void prepareHash() { hash = encoder.encode("crm-password"); }
    @AfterAll static void stopProvider() { provider.stop(); }
    @BeforeEach void reset() {
        provider.reset(); clock.reset();
        for (String table : List.of("password_reset_tokens", "admin_profiles", "refresh_token_history", "auth_sessions", "external_identities", "pending_external_logins", "vehicles", "customers", "service_price_revisions", "room_service_configs", "building_service_configs", "catalog_services", "hosts", "accounts"))
            jdbc.update("delete from " + table);
        account = accounts.saveAndFlush(new Account("admin@gmail.com", hash, AccountRole.ADMIN));
    }

    @Test void linkedGoogleLogsInThroughRealCodeTokenAndJwksFlow() throws Exception {
        identities.saveAndFlush(new ExternalIdentity(account, "google-subject-123", clock.instant()));
        var result = callback(begin()).andExpect(redirectedUrl("http://localhost:3000/auth/callback?status=success")).andReturn();
        assertNotNull(AuthApiTest.cookie(result, "crm_access"));
        assertTrue(provider.pkceVerified);
        assertEquals(1, provider.tokenRequests.get());
        assertEquals(1, accounts.count());
        mvc.perform(get("/api/v1/auth/me").cookie(AuthApiTest.cookie(result, "crm_access")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.role").value("ADMIN"));
    }

    @Test void googleLogoutKeepsIdentityAndOtherDevicesAndAllowsAnotherGoogleLogin() throws Exception {
        identities.saveAndFlush(new ExternalIdentity(account, "google-subject-123", clock.instant()));
        var first = callback(begin()).andReturn();
        var other = callback(begin()).andReturn();
        mvc.perform(CsrfTestClient.protect(mvc, post("/api/v1/auth/logout"))
                        .cookie(AuthApiTest.cookie(first, "crm_refresh"), AuthApiTest.cookie(first, "crm_access")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.message").value("Đăng xuất thành công"));
        mvc.perform(get("/api/v1/auth/me").cookie(AuthApiTest.cookie(first, "crm_access"))).andExpect(status().isUnauthorized());
        mvc.perform(CsrfTestClient.protect(mvc, post("/api/v1/auth/refresh"))
                        .cookie(AuthApiTest.cookie(first, "crm_refresh"))).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/auth/me").cookie(AuthApiTest.cookie(other, "crm_access"))).andExpect(status().isOk());
        assertEquals(1, identities.count());
        assertEquals(1, accounts.count());
        var next = callback(begin()).andExpect(redirectedUrl("http://localhost:3000/auth/callback?status=success")).andReturn();
        mvc.perform(get("/api/v1/auth/me").cookie(AuthApiTest.cookie(next, "crm_access"))).andExpect(status().isOk());
    }

    @Test void firstGoogleLoginSetsANewPasswordWithoutOldCredentials() throws Exception {
        Flow flow = begin();
        callback(flow).andExpect(redirectedUrl("http://localhost:3000/auth/callback?status=onboarding_required"));
        assertEquals(900, flow.session().getMaxInactiveInterval());
        mvc.perform(get("/api/v1/auth/me").session(flow.session())).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/auth/google/onboarding").session(flow.session()))
                .andExpect(jsonPath("$.data.purpose").value("SET_PASSWORD"))
                .andExpect(jsonPath("$.data.email").value("admin@gmail.com"));
        complete(flow.session(), "crm-password").andExpect(status().isBadRequest());
        var result = complete(flow.session(), "new-password").andExpect(status().isOk()).andReturn();
        assertEquals(1, identities.count()); assertEquals(1, accounts.count());
        var updated = accounts.findById(account.getId()).orElseThrow();
        assertEquals(AccountRole.ADMIN, updated.getRole());
        assertTrue(encoder.matches("new-password", updated.getPasswordHash()));
        assertNotNull(updated.getEmailVerifiedAt());
        assertFalse(result.getResponse().getContentAsString().contains("subject"));
    }

    @Test void newGoogleUserCreatesAHostOnlyAfterValidCompletion() throws Exception {
        provider.email = "new@gmail.com";
        Flow flow = begin(); callback(flow).andExpect(redirectedUrl("http://localhost:3000/auth/callback?status=onboarding_required"));
        assertEquals(1, accounts.count()); assertEquals(0, identities.count());
        UUID id = pending(flow.session());
        mvc.perform(CsrfTestClient.protect(mvc, post("/api/v1/auth/google/register").session(flow.session()))
                .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(Map.of(
                    "flowId", id, "fullName", "Nhà An", "phoneNumber", "0347983243", "password", " password123 ",
                    "confirmPassword", " password123 ", "email", "forged@gmail.com", "role", "ADMIN"))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.role").value("HOST"))
                .andExpect(jsonPath("$.data.loginName").value("new@gmail.com"));
        var created = accounts.findByLoginNameNorm("new@gmail.com").orElseThrow();
        assertNotNull(created.getEmailVerifiedAt());
        mvc.perform(CsrfTestClient.protect(mvc, post("/api/v1/auth/login"))
                .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(Map.of("loginName", "NEW@GMAIL.COM", "password", " password123 "))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.accountId").value(created.getId().toString()));
        callback(begin()).andExpect(redirectedUrl("http://localhost:3000/auth/callback?status=success"));
        assertEquals(2, accounts.count()); assertEquals(1, identities.count());
    }

    @Test void verifiedEmailLinksWithoutChangingThePassword() throws Exception {
        account.verifyEmail(clock.instant()); accounts.saveAndFlush(account);
        callback(begin()).andExpect(redirectedUrl("http://localhost:3000/auth/callback?status=success"));
        assertEquals(hash, accounts.findById(account.getId()).orElseThrow().getPasswordHash());
        assertEquals(0, count("pending_external_logins"));
    }

    @Test void unverifiedAndThirdPartyEmailsCannotStartOnboarding() throws Exception {
        provider.emailVerified = false;
        callback(begin()).andExpect(redirectedUrl("http://localhost:3000/auth/callback?status=email_not_supported"));
        provider.emailVerified = true; provider.email = "person@example.com";
        callback(begin()).andExpect(redirectedUrl("http://localhost:3000/auth/callback?status=email_not_supported"));
        assertEquals(0, count("pending_external_logins")); assertEquals(0, count("auth_sessions"));
        provider.hostedDomain = "example.com";
        callback(begin()).andExpect(redirectedUrl("http://localhost:3000/auth/callback?status=onboarding_required"));
    }

    @Test void lockedOrConflictingAccountDoesNotStartALink() throws Exception {
        jdbc.update("update accounts set status='LOCKED' where id=?", account.getId());
        callback(begin()).andExpect(redirectedUrl("http://localhost:3000/auth/callback?status=account_locked"));
        jdbc.update("update accounts set status='ACTIVE' where id=?", account.getId());
        identities.saveAndFlush(new ExternalIdentity(account, "another-subject", clock.instant()));
        callback(begin()).andExpect(redirectedUrl("http://localhost:3000/auth/callback?status=conflict"));
        assertEquals(0, count("auth_sessions"));
    }

    @Test void pendingIsBoundToBrowserExpiresAndCanOnlyBeConsumedOnce() throws Exception {
        Flow flow = begin(); callback(flow);
        UUID id = pending(flow.session());
        mvc.perform(CsrfTestClient.protect(mvc, post("/api/v1/auth/google/set-password"))
                .contentType(MediaType.APPLICATION_JSON).content(payload(id, "new-password"))).andExpect(status().isUnauthorized());
        var copied = new MockHttpSession(); copied.setAttribute(GoogleLoginHandlers.PENDING_ID, id);
        complete(flow.session(), "new-password").andExpect(status().isOk());
        complete(copied, "new-password").andExpect(status().isUnauthorized());
        assertEquals(1, count("auth_sessions"));
        identities.deleteAll();
        jdbc.update("update accounts set email_verified_at=null where id=?", account.getId());
        Flow expired = begin(); callback(expired); clock.advance(Duration.ofMinutes(15));
        complete(expired.session(), "another-password").andExpect(status().isUnauthorized());
    }

    @Test void cancelledAndReplacedOnboardingCannotBeSubmittedFromAnOldTab() throws Exception {
        Flow first = begin(); callback(first); UUID old = pending(first.session());
        mvc.perform(CsrfTestClient.protect(mvc, post("/api/v1/auth/google/cancel").session(first.session()))
                .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(Map.of("flowId", old)))).andExpect(status().isOk());
        assertNotNull(jdbc.queryForObject("select consumed_at from pending_external_logins where id=?", Object.class, old));
        Flow next = begin(); callback(next);
        mvc.perform(CsrfTestClient.protect(mvc, post("/api/v1/auth/google/set-password").session(next.session()))
                .contentType(MediaType.APPLICATION_JSON).content(payload(old, "new-password"))).andExpect(status().isConflict());
        assertEquals(0, identities.count());
    }

    @Test void cancellationAndInvalidStateDoNotExchangeCodeOrReturn500() throws Exception {
        Flow cancelled = begin();
        mvc.perform(get("/api/v1/auth/google/callback").session(cancelled.session()).param("state", cancelled.state())
                .param("error", "access_denied"))
                .andExpect(redirectedUrl("http://localhost:3000/auth/callback?status=cancelled"));
        Flow wrong = begin();
        mvc.perform(get("/api/v1/auth/google/callback").session(wrong.session()).param("state", "wrong").param("code", "code"))
                .andExpect(redirectedUrl("http://localhost:3000/auth/callback?status=error"));
        assertEquals(0, provider.tokenRequests.get()); assertEquals(0, count("auth_sessions"));
    }

    @ParameterizedTest @EnumSource(value = FakeOidcProvider.Scenario.class, names = "VALID", mode = EnumSource.Mode.EXCLUDE)
    void invalidGoogleSignatureClaimsOrNonceCannotCreatePendingIdentity(FakeOidcProvider.Scenario scenario) throws Exception {
        provider.scenario = scenario;
        var result = callback(begin()).andExpect(redirectedUrl("http://localhost:3000/auth/callback?status=error")).andReturn();
        assertTrue(result.getResponse().getHeaders("Set-Cookie").stream().noneMatch(v -> v.startsWith("crm_access=")));
        assertEquals(0, count("auth_sessions")); assertEquals(0, count("pending_external_logins"));
    }

    @Test void staleAuthorizationRequestCannotExchangeCode() throws Exception {
        Flow flow = begin(); clock.advance(Duration.ofMinutes(5));
        callback(flow).andExpect(redirectedUrl("http://localhost:3000/auth/callback?status=error"));
        assertEquals(0, provider.tokenRequests.get());
    }

    @Test void linkedLockedAccountReturnsExplicitFrontendOutcome() throws Exception {
        identities.saveAndFlush(new ExternalIdentity(account, "google-subject-123", clock.instant()));
        jdbc.update("update accounts set status='LOCKED' where id=?", account.getId());
        callback(begin()).andExpect(redirectedUrl("http://localhost:3000/auth/callback?status=account_locked"));
        assertEquals(0, count("auth_sessions"));
    }

    private Flow begin() throws Exception {
        var result = mvc.perform(get("/oauth2/authorization/google")).andExpect(status().is3xxRedirection()).andReturn();
        var query = provider.authorize(result.getResponse().getRedirectedUrl());
        assertEquals("S256", query.get("code_challenge_method"));
        assertNotNull(query.get("nonce"));
        return new Flow((MockHttpSession) result.getRequest().getSession(false), query.get("state"));
    }
    private ResultActions callback(Flow flow) throws Exception {
        return mvc.perform(get("/api/v1/auth/google/callback").session(flow.session()).param("state", flow.state()).param("code", "code"));
    }
    private UUID pending(MockHttpSession session) { return (UUID) session.getAttribute(GoogleLoginHandlers.PENDING_ID); }
    private ResultActions complete(MockHttpSession session, String password) throws Exception {
        return mvc.perform(CsrfTestClient.protect(mvc, post("/api/v1/auth/google/set-password").session(session))
                .contentType(MediaType.APPLICATION_JSON).content(payload(pending(session), password)));
    }
    private String payload(UUID id, String password) {
        return json.writeValueAsString(Map.of("flowId", id, "password", password, "confirmPassword", password));
    }
    private int count(String table) { return jdbc.queryForObject("select count(*) from " + table, Integer.class); }
    record Flow(MockHttpSession session, String state) {}

    @TestConfiguration(proxyBeanMethods = false)
    static class ProviderConfiguration {
        @Bean @Primary ClientRegistrationRepository fakeRegistration() {
            return new InMemoryClientRegistrationRepository(ClientRegistration.withRegistrationId("google")
                    .clientId("test-client").clientSecret("test-secret").clientAuthenticationMethod(ClientAuthenticationMethod.CLIENT_SECRET_BASIC)
                    .authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE).scope("openid", "email", "profile")
                    .redirectUri("http://localhost/api/v1/auth/google/callback").authorizationUri(provider.issuer() + "/authorize")
                    .tokenUri(provider.issuer() + "/token").jwkSetUri(provider.issuer() + "/jwks")
                    .issuerUri(provider.issuer()).userNameAttributeName("sub").clientName("Test Google").build());
        }
    }
}
