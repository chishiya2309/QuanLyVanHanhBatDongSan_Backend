package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.auth;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AccountRole;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.VerifiedGoogleIdentity;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.security.GoogleLoginHandlers;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.*;
import java.time.Duration;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class GoogleOnboardingApiTest extends AuthApiTest {
    @Autowired GoogleAuthenticationService google;
    @Autowired GoogleOnboardingTransactions transactions;
    @Autowired PasswordResetTokenRepository resetTokens;
    @MockitoSpyBean SessionService sessionService;
    @AfterEach void restoreSpy() { org.mockito.Mockito.reset(sessionService); }

    @ParameterizedTest @EnumSource(AccountRole.class)
    void unverifiedAccountsKeepRoleAndScopeAndRevokeOldCredentials(AccountRole role) throws Exception {
        var account = fixture(role, "user@gmail.com");
        var old = loginExisting("user@gmail.com", password).andExpect(status().isOk()).andReturn();
        resetTokens.saveAndFlush(new PasswordResetToken(account, hashes.hash(hashes.generate()), clock.instant()));
        var p = start("user@gmail.com", "subject");
        var result = complete(p, "new-password123").andExpect(status().isOk())
                .andExpect(jsonPath("$.data.accountId").value(account.getId().toString()))
                .andExpect(jsonPath("$.data.role").value(role.name())).andReturn();
        assertNotNull(accounts.findById(account.getId()).orElseThrow().getEmailVerifiedAt());
        loginExisting("user@gmail.com", password).andExpect(status().isUnauthorized());
        loginExisting("user@gmail.com", "new-password123").andExpect(status().isOk());
        mvc.perform(get("/api/v1/auth/me").cookie(cookie(old, "crm_access"))).andExpect(status().isUnauthorized());
        mvc.perform(CsrfTestClient.protect(mvc, post("/api/v1/auth/refresh")).cookie(cookie(old, "crm_refresh"))).andExpect(status().isUnauthorized());
        assertNotNull(jdbc.queryForObject("select invalidated_at from password_reset_tokens", Object.class));
        mvc.perform(get("/api/v1/auth/me").cookie(cookie(result, "crm_access"))).andExpect(status().isOk());
        assertEquals(account.getId(), google.google(identity("user@gmail.com", "subject")).grant().user().accountId());
    }

    @ParameterizedTest @EnumSource(AccountRole.class)
    void verifiedExistingEmailLinksImmediatelyForEveryRole(AccountRole role) {
        var account = fixture(role, "user@gmail.com"); account.verifyEmail(clock.instant()); accounts.saveAndFlush(account);
        var result = google.google(identity("user@gmail.com", "subject"));
        assertNull(result.pendingId()); assertEquals(account.getId(), result.grant().user().accountId());
        assertTrue(encoder.matches(password, accounts.findById(account.getId()).orElseThrow().getPasswordHash()));
    }

    @Test void blockedAccountAndCredentialChangesDuringOnboardingAreRechecked() throws Exception {
        var account = fixture(AccountRole.ADMIN, "user@gmail.com"); var p = start("user@gmail.com", "subject");
        jdbc.update("update accounts set status='LOCKED' where id=?", account.getId());
        complete(p, "new-password123").andExpect(status().isForbidden());
        assertEquals(0, jdbc.queryForObject("select count(*) from external_identities", Integer.class));
        jdbc.update("update accounts set status='ACTIVE' where id=?", account.getId());
        var prepared = transactions.prepare((UUID) p.getAttribute(GoogleLoginHandlers.PENDING_ID), vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.GoogleOnboardingPurpose.SET_PASSWORD);
        jdbc.update("update accounts set password_hash=? where id=?", encoder.encode("concurrent-password"), account.getId());
        assertThrows(vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.AuthFailure.class,
            () -> transactions.setPassword((UUID) p.getAttribute(GoogleLoginHandlers.PENDING_ID), encoder.encode("new-password123"), prepared));
        assertTrue(encoder.matches("concurrent-password", accounts.findById(account.getId()).orElseThrow().getPasswordHash()));
    }

    @Test void expiryCsrfAndPurposeCannotBeBypassed() throws Exception {
        var p = start("new@gmail.com", "subject"); UUID id = (UUID) p.getAttribute(GoogleLoginHandlers.PENDING_ID);
        mvc.perform(post("/api/v1/auth/google/register").session(p).contentType(MediaType.APPLICATION_JSON).content(registerBody(id, "0347983243")))
                .andExpect(status().isForbidden()).andExpect(header().string("Cache-Control", "no-store"));
        complete(p, "new-password123").andExpect(status().isConflict());
        clock.advance(Duration.ofMinutes(15));
        register(p, "0347983243").andExpect(status().isUnauthorized());
        assertEquals(0, accounts.count());
        mvc.perform(CsrfTestClient.protect(mvc, post("/api/v1/auth/google/link"))).andExpect(status().isGone());
    }

    @Test void duplicatePhoneAndEmailRaceNeverMergeOrOverwrite() throws Exception {
        var owner = fixture(AccountRole.HOST, "owner@gmail.com");
        var p = start("new@gmail.com", "subject");
        register(p, hosts.findByAccountId(owner.getId()).orElseThrow().getBusinessPhone()).andExpect(status().isConflict()).andExpect(jsonPath("$.fieldErrors.phoneNumber").exists());
        var competing = fixture(AccountRole.ADMIN, "new@gmail.com");
        register(p, "0347983243").andExpect(status().isConflict());
        assertTrue(encoder.matches(password, accounts.findById(competing.getId()).orElseThrow().getPasswordHash()));
        assertEquals(0, jdbc.queryForObject("select count(*) from external_identities", Integer.class));
    }

    @Test void sessionFailureRollsBackNewHostAndAllowsRetry() throws Exception {
        var p = start("new@gmail.com", "subject");
        doThrow(new IllegalStateException("injected failure")).when(sessionService).create(any(UUID.class));
        var result = register(p, "0347983243").andExpect(status().isInternalServerError()).andReturn();
        assertNoAuthCookieChanges(result); assertEquals(0, accounts.count()); assertEquals(0, hosts.count());
        assertEquals(0, jdbc.queryForObject("select count(*) from catalog_services", Integer.class));
        assertEquals(0, jdbc.queryForObject("select count(*) from external_identities", Integer.class));
        assertNull(jdbc.queryForObject("select consumed_at from pending_external_logins", Object.class));
        org.mockito.Mockito.reset(sessionService); register(p, "0347983243").andExpect(status().isOk());
        assertEquals(2, jdbc.queryForObject("select count(*) from catalog_services where pricing_status='UNCONFIGURED' and not active", Integer.class));
        assertEquals(0, jdbc.queryForObject("select count(*) from service_price_revisions", Integer.class));
    }

    @Test void sessionFailureRestoresOldPasswordSessionsAndResetTokens() throws Exception {
        var account = fixture(AccountRole.ADMIN, "user@gmail.com");
        var old = loginExisting("user@gmail.com", password).andReturn();
        resetTokens.saveAndFlush(new PasswordResetToken(account, hashes.hash(hashes.generate()), clock.instant()));
        var p = start("user@gmail.com", "subject");
        doThrow(new IllegalStateException("injected failure")).when(sessionService).create(any(UUID.class));
        complete(p, "new-password123").andExpect(status().isInternalServerError());
        assertTrue(encoder.matches(password, accounts.findById(account.getId()).orElseThrow().getPasswordHash()));
        assertNull(accounts.findById(account.getId()).orElseThrow().getEmailVerifiedAt());
        assertNull(jdbc.queryForObject("select invalidated_at from password_reset_tokens", Object.class));
        assertEquals(0, jdbc.queryForObject("select count(*) from external_identities", Integer.class));
        mvc.perform(get("/api/v1/auth/me").cookie(cookie(old, "crm_access"))).andExpect(status().isOk());
    }

    private VerifiedGoogleIdentity identity(String email, String subject) { return new VerifiedGoogleIdentity(subject, email, true, null, "Tên Google"); }
    private MockHttpSession start(String email, String subject) {
        var p = new MockHttpSession(); p.setAttribute(GoogleLoginHandlers.PENDING_ID, google.google(identity(email, subject)).pendingId()); return p;
    }
    private ResultActions complete(MockHttpSession p, String password) throws Exception {
        return mvc.perform(CsrfTestClient.protect(mvc, post("/api/v1/auth/google/set-password").session(p))
            .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(Map.of("flowId", p.getAttribute(GoogleLoginHandlers.PENDING_ID), "password", password, "confirmPassword", password))));
    }
    private ResultActions register(MockHttpSession p, String phone) throws Exception {
        return mvc.perform(CsrfTestClient.protect(mvc, post("/api/v1/auth/google/register").session(p))
            .contentType(MediaType.APPLICATION_JSON).content(registerBody((UUID) p.getAttribute(GoogleLoginHandlers.PENDING_ID), phone)));
    }
    private String registerBody(UUID id, String phone) { return json.writeValueAsString(Map.of("flowId", id, "fullName", "Nhà An", "phoneNumber", phone, "password", "new-password123", "confirmPassword", "new-password123")); }
    private ResultActions loginExisting(String email, String password) throws Exception {
        return mvc.perform(CsrfTestClient.protect(mvc, post("/api/v1/auth/login")).contentType(MediaType.APPLICATION_JSON)
            .content(json.writeValueAsString(Map.of("loginName", email, "password", password))));
    }
}
