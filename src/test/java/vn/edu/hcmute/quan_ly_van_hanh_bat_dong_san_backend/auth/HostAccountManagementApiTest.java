package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.auth;

import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.*;
import tools.jackson.databind.ObjectMapper;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.BrandInfo;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.ProfileImageStorageService;
import java.time.Duration;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.HostAccountMessages.*;
import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.HostAccountRoutes.BASE;

@SpringBootTest(properties = "uc07.api-tests=true")
@AutoConfigureMockMvc
@Import(AuthTestConfiguration.class)
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class HostAccountManagementApiTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate jdbc;
    @Autowired AccountRepository accounts;
    @Autowired HostRepository hosts;
    @Autowired ExternalIdentityRepository identities;
    @Autowired PasswordEncoder encoder;
    @Autowired MutableClock clock;
    @MockitoBean ProfileImageStorageService images;
    private String passwordHash;
    private int hostNumber;
    static final String PASSWORD = "password123";

    @BeforeAll void hashPassword() { passwordHash = encoder.encode(PASSWORD); }

    @BeforeEach void clean() {
        clock.reset();
        reset(images);
        hostNumber = 0;
        for (String table : List.of("password_reset_tokens", "admin_profiles", "refresh_token_history", "auth_sessions",
                "external_identities", "pending_external_logins", "vehicles", "customers", "service_price_revisions", "room_service_configs", "building_service_configs", "catalog_services", "hosts", "accounts"))
            jdbc.update("delete from " + table);
    }

    @Test void emptyListReturns200AndNoDataChanges() throws Exception {
        var admin = account(AccountRole.ADMIN, "admin@example.test");
        var access = access(login(admin));
        var before = jdbc.queryForList("select * from accounts");
        list(access).andExpect(status().isOk()).andExpect(jsonPath("$.message").value(EMPTY_LIST))
                .andExpect(jsonPath("$.data").isArray()).andExpect(jsonPath("$.data").isEmpty())
                .andExpect(header().string("Cache-Control", "no-store"));
        assertEquals(before, jdbc.queryForList("select * from accounts"));
    }

    @Test void listIncludesLockedAndOrphanHostsInStableOrderWithoutOtherRoles() throws Exception {
        var admin = account(AccountRole.ADMIN, "admin@example.test");
        var older = account(AccountRole.HOST, "older@example.test");
        var newer = account(AccountRole.HOST, "newer@example.test");
        var orphan = accounts.saveAndFlush(new Account("orphan@example.test", passwordHash, AccountRole.HOST));
        jdbc.update("update accounts set status='LOCKED' where id=?", older.getId());
        jdbc.update("update accounts set created_at=? where id=?", java.sql.Timestamp.from(clock.instant().minusSeconds(10)), older.getId());
        jdbc.update("update accounts set created_at=? where id=?", java.sql.Timestamp.from(clock.instant()), newer.getId());
        jdbc.update("update accounts set created_at=? where id=?", java.sql.Timestamp.from(clock.instant()), orphan.getId());
        var result = list(access(login(admin))).andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value(LIST_SUCCESS)).andReturn();
        var data = json.readTree(result.getResponse().getContentAsString()).get("data");
        assertEquals(3, data.size());
        assertEquals("LOCKED", data.get(2).get("status").asText());
        assertEquals(older.getId().toString(), data.get(2).get("accountId").asText());
        var firstTwo = List.of(data.get(0).get("accountId").asText(), data.get(1).get("accountId").asText());
        assertEquals(firstTwo.stream().sorted().toList(), firstTwo);
        assertTrue(firstTwo.contains(newer.getId().toString()));
        assertTrue(firstTwo.contains(orphan.getId().toString()));
        var orphanData = data.get(0).get("accountId").asText().equals(orphan.getId().toString()) ? data.get(0) : data.get(1);
        assertTrue(orphanData.get("businessName").isNull());
        assertEquals(Set.of("accountId", "loginEmail", "businessName", "status", "createdAt"), orphanData.propertyNames());
        assertFalse(result.getResponse().getContentAsString().contains(admin.getLoginName()));
    }

    @Test void detailSeparatesEmailsAndSignsPrivateLogoWithoutExposingObjectKey() throws Exception {
        var admin = account(AccountRole.ADMIN, "admin@example.test");
        var host = account(AccountRole.HOST, "login@example.test");
        jdbc.update("update hosts set business_email=?, logo_object_key=? where account_id=?",
                "business@example.test", "profiles/private-logo.png", host.getId());
        when(images.presign("profiles/private-logo.png")).thenReturn("https://images.example.test/signed-logo");
        var before = jdbc.queryForList("select * from hosts");
        var result = detail(host.getId(), access(login(admin))).andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value(DETAIL_SUCCESS))
                .andExpect(jsonPath("$.data.loginEmail").value("login@example.test"))
                .andExpect(jsonPath("$.data.businessEmail").value("business@example.test"))
                .andExpect(jsonPath("$.data.logoUrl").value("https://images.example.test/signed-logo"))
                .andExpect(jsonPath("$.data.officeAddress").value(org.hamcrest.Matchers.nullValue()))
                .andExpect(header().string("Cache-Control", "no-store")).andReturn();
        assertEquals(Set.of("accountId", "loginEmail", "businessName", "status", "createdAt", "officeAddress",
                "businessPhone", "businessEmail", "logoUrl"),
                json.readTree(result.getResponse().getContentAsString()).get("data").propertyNames());
        assertFalse(result.getResponse().getContentAsString().contains("profiles/private-logo.png"));
        assertFalse(result.getResponse().getContentAsString().contains("passwordHash"));
        assertEquals(before, jdbc.queryForList("select * from hosts"));
        verify(images).presign("profiles/private-logo.png");
    }

    @Test void legacyLogoIsReturnedWithoutSigning() throws Exception {
        var admin = account(AccountRole.ADMIN, "admin@example.test");
        var host = account(AccountRole.HOST, "host@example.test");
        jdbc.update("update hosts set logo_url=? where account_id=?", "https://legacy.example.test/logo.png", host.getId());
        detail(host.getId(), access(login(admin))).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.logoUrl").value("https://legacy.example.test/logo.png"));
        verifyNoInteractions(images);
    }

    @Test void signingFailureUsesUc07DetailError() throws Exception {
        var admin = account(AccountRole.ADMIN, "admin@example.test");
        var host = account(AccountRole.HOST, "host@example.test");
        jdbc.update("update hosts set logo_object_key=? where account_id=?", "profiles/private-logo.png", host.getId());
        when(images.presign("profiles/private-logo.png")).thenThrow(new IllegalStateException("private-storage-detail"));
        var result = detail(host.getId(), access(login(admin))).andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.message").value(DETAIL_FAILURE)).andReturn();
        assertFalse(result.getResponse().getContentAsString().contains("private-storage-detail"));
    }

    @ParameterizedTest @EnumSource(value = AccountRole.class, names = {"HOST", "CUSTOMER"})
    void nonAdminsCannotUseAnyEndpointOrProbeMalformedIds(AccountRole role) throws Exception {
        var host = account(AccountRole.HOST, "target@example.test");
        var actor = account(role, "actor@example.test");
        if (role == AccountRole.CUSTOMER) jdbc.update("insert into customers(id, full_name, host_id, account_id) values(?,?,?,?)",
                UUID.randomUUID(), "Customer", hosts.findByAccountId(host.getId()).orElseThrow().getId(), actor.getId());
        var cookie = access(login(actor));
        list(cookie).andExpect(status().isForbidden()).andExpect(jsonPath("$.message").value(FORBIDDEN));
        detail(host.getId(), cookie).andExpect(status().isForbidden()).andExpect(jsonPath("$.message").value(FORBIDDEN));
        mvc.perform(get(BASE + "/not-a-uuid").cookie(cookie)).andExpect(status().isForbidden());
        for (String action : List.of("lock", "unlock"))
            change(host.getId(), action, cookie).andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.message").value(FORBIDDEN));
        assertEquals("ACTIVE", statusOf(host.getId()));
    }

    @Test void missingRevokedAndExpiredAdminSessionsAreRejectedWithoutLeakingTargets() throws Exception {
        var admin = account(AccountRole.ADMIN, "admin@example.test");
        var host = account(AccountRole.HOST, "host@example.test");
        list(null).andExpect(status().isUnauthorized()).andExpect(jsonPath("$.message").value(SESSION_INVALID));
        var grant = login(admin);
        var cookie = access(grant);
        jdbc.update("update auth_sessions set revoked_at=? where account_id=?", java.sql.Timestamp.from(clock.instant()), admin.getId());
        detail(host.getId(), cookie).andExpect(status().isUnauthorized()).andExpect(jsonPath("$.message").value(SESSION_INVALID));
        clock.advance(Duration.ofSeconds(1)); // Expire the session without violating last_activity_at < expires_at.
        jdbc.update("update auth_sessions set revoked_at=null, expires_at=? where account_id=?",
                java.sql.Timestamp.from(clock.instant()), admin.getId());
        list(cookie).andExpect(status().isUnauthorized()).andExpect(jsonPath("$.message").value(SESSION_INVALID));
        assertEquals("ACTIVE", statusOf(host.getId()));
    }

    @Test void malformedMissingWrongRoleAndOrphanTargetsKeepState() throws Exception {
        var admin = account(AccountRole.ADMIN, "admin@example.test");
        var host = account(AccountRole.HOST, "host@example.test");
        var orphan = accounts.saveAndFlush(new Account("orphan@example.test", passwordHash, AccountRole.HOST));
        var cookie = access(login(admin));
        mvc.perform(get(BASE + "/not-a-uuid").cookie(cookie)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(INVALID_DATA));
        for (String action : List.of("lock", "unlock")) {
            mvc.perform(CsrfTestClient.protect(mvc, patch(BASE + "/not-a-uuid/" + action)).cookie(cookie))
                    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.message").value(INVALID_DATA));
        }
        for (UUID id : List.of(UUID.randomUUID(), admin.getId(), orphan.getId())) {
            int expected = id.equals(admin.getId()) ? 400 : id.equals(orphan.getId()) ? 409 : 404;
            String message = id.equals(admin.getId()) ? WRONG_ROLE : id.equals(orphan.getId()) ? PROFILE_MISSING : NOT_FOUND;
            detail(id, cookie).andExpect(status().is(expected)).andExpect(jsonPath("$.message").value(message));
            for (String action : List.of("lock", "unlock"))
                change(id, action, cookie).andExpect(status().is(expected)).andExpect(jsonPath("$.message").value(message));
        }
        assertEquals("ACTIVE", statusOf(host.getId()));
        assertEquals("ACTIVE", statusOf(orphan.getId()));
    }

    @Test void csrfIsRequiredForBothMutations() throws Exception {
        var admin = account(AccountRole.ADMIN, "admin@example.test");
        var host = account(AccountRole.HOST, "host@example.test");
        var cookie = access(login(admin));
        for (String action : List.of("lock", "unlock")) {
            mvc.perform(patch(BASE + "/" + host.getId() + "/" + action).cookie(cookie))
                    .andExpect(status().isForbidden()).andExpect(jsonPath("$.message").value(AuthMessages.CSRF_INVALID))
                    .andExpect(header().string("Cache-Control", "no-store"));
            mvc.perform(patch(BASE + "/" + host.getId() + "/" + action).cookie(cookie)
                            .header("X-CSRF-TOKEN", "invalid"))
                    .andExpect(status().isForbidden()).andExpect(jsonPath("$.message").value(AuthMessages.CSRF_INVALID));
        }
        assertEquals("ACTIVE", statusOf(host.getId()));
    }

    @Test void lockRevokesEveryHostSessionAndUnlockRequiresNewLogin() throws Exception {
        var admin = account(AccountRole.ADMIN, "admin@example.test");
        var host = account(AccountRole.HOST, "host@example.test");
        var other = account(AccountRole.HOST, "other@example.test");
        var adminCookie = access(login(admin));
        var first = login(host);
        var second = login(host);
        var rotated = mvc.perform(CsrfTestClient.protect(mvc, post("/api/v1/auth/refresh"))
                .cookie(AuthApiTest.cookie(first, "crm_refresh"))).andExpect(status().isOk()).andReturn();
        var otherCookie = access(login(other));
        var adminBefore = jdbc.queryForList("select * from auth_sessions where account_id=?", admin.getId());
        var hostBefore = jdbc.queryForList("select * from hosts where account_id=?", host.getId());
        var originalHash = accounts.findById(host.getId()).orElseThrow().getPasswordHash();
        change(host.getId(), "lock", adminCookie).andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value(LOCK_SUCCESS)).andExpect(jsonPath("$.data").value(org.hamcrest.Matchers.nullValue()))
                .andExpect(header().string("Cache-Control", "no-store"));
        assertEquals("LOCKED", statusOf(host.getId()));
        assertEquals(2, jdbc.queryForObject("select count(*) from auth_sessions where account_id=? and revoked_at=?", Integer.class,
                host.getId(), java.sql.Timestamp.from(clock.instant())));
        assertEquals(adminBefore, jdbc.queryForList("select * from auth_sessions where account_id=?", admin.getId()));
        assertEquals(hostBefore, jdbc.queryForList("select * from hosts where account_id=?", host.getId()));
        assertEquals(originalHash, accounts.findById(host.getId()).orElseThrow().getPasswordHash());
        mvc.perform(get("/api/v1/auth/me").cookie(access(first))).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/auth/me").cookie(access(second))).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/auth/me").cookie(otherCookie)).andExpect(status().isOk());
        signIn(host.getLoginName()).andExpect(status().isForbidden());
        for (var grant : List.of(first, second))
            mvc.perform(CsrfTestClient.protect(mvc, post("/api/v1/auth/refresh")).cookie(AuthApiTest.cookie(grant, "crm_refresh")))
                    .andExpect(status().isUnauthorized());
        mvc.perform(CsrfTestClient.protect(mvc, post("/api/v1/auth/refresh"))
                .cookie(AuthApiTest.cookie(rotated, "crm_refresh"))).andExpect(status().isUnauthorized());
        assertEquals(1, jdbc.queryForObject("select count(*) from refresh_token_history", Integer.class));
        change(host.getId(), "unlock", adminCookie).andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value(UNLOCK_SUCCESS));
        assertEquals("ACTIVE", statusOf(host.getId()));
        mvc.perform(get("/api/v1/auth/me").cookie(access(first))).andExpect(status().isUnauthorized());
        signIn(host.getLoginName()).andExpect(status().isOk());
        assertEquals(0, jdbc.queryForObject("select count(*) from auth_sessions where account_id=? and revoked_at is null and created_at<?",
                Integer.class, host.getId(), java.sql.Timestamp.from(clock.instant())));
    }

    @Test void redundantChangesAndEmptySessionLockDoNotWriteAgain() throws Exception {
        var admin = account(AccountRole.ADMIN, "admin@example.test");
        var host = account(AccountRole.HOST, "host@example.test");
        var cookie = access(login(admin));
        change(host.getId(), "unlock", cookie).andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value(ALREADY_ACTIVE));
        change(host.getId(), "lock", cookie).andExpect(status().isOk());
        assertEquals(0, jdbc.queryForObject("select count(*) from auth_sessions where account_id=?", Integer.class, host.getId()));
        clock.advance(Duration.ofMinutes(1));
        change(host.getId(), "lock", cookie).andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value(ALREADY_LOCKED));
        change(host.getId(), "unlock", cookie).andExpect(status().isOk());
        assertEquals("ACTIVE", statusOf(host.getId()));
    }

    @Test void lockingHostLeavesLinkedCustomerAndAdminSessionsUsable() throws Exception {
        var admin = account(AccountRole.ADMIN, "admin@example.test");
        var host = account(AccountRole.HOST, "host@example.test");
        var customer = account(AccountRole.CUSTOMER, "customer@example.test");
        jdbc.update("insert into customers(id, full_name, host_id, account_id) values(?,?,?,?)", UUID.randomUUID(),
                "Customer", hosts.findByAccountId(host.getId()).orElseThrow().getId(), customer.getId());
        var adminCookie = access(login(admin));
        var customerCookie = access(login(customer));
        var customerBefore = jdbc.queryForList("select * from auth_sessions where account_id=?", customer.getId());
        change(host.getId(), "lock", adminCookie).andExpect(status().isOk());
        mvc.perform(get("/api/v1/auth/me").cookie(customerCookie)).andExpect(status().isOk());
        list(adminCookie).andExpect(status().isOk());
        assertEquals("ACTIVE", statusOf(customer.getId()));
        assertEquals(customerBefore, jdbc.queryForList("select * from auth_sessions where account_id=?", customer.getId()));
    }

    Account account(AccountRole role, String loginName) {
        Account account = accounts.saveAndFlush(new Account(loginName, passwordHash, role));
        if (role == AccountRole.HOST) {
            hostNumber++;
            hosts.saveAndFlush(new Host(account, new BrandInfo("Business " + hostNumber, null,
                    "+8490000" + String.format("%05d", hostNumber), "business" + hostNumber + "@example.test", null)));
        }
        return account;
    }

    MvcResult login(Account account) throws Exception { return signIn(account.getLoginName()).andExpect(status().isOk()).andReturn(); }

    ResultActions signIn(String email) throws Exception {
        return mvc.perform(CsrfTestClient.protect(mvc, post("/api/v1/auth/login"))
                .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(Map.of("loginName", email, "password", PASSWORD))));
    }

    Cookie access(MvcResult grant) { return AuthApiTest.cookie(grant, "crm_access"); }
    String statusOf(UUID accountId) { return jdbc.queryForObject("select status from accounts where id=?", String.class, accountId); }
    ResultActions list(Cookie cookie) throws Exception {
        var request = get(BASE);
        return mvc.perform(cookie == null ? request : request.cookie(cookie));
    }
    ResultActions detail(UUID id, Cookie cookie) throws Exception { return mvc.perform(get(BASE + "/" + id).cookie(cookie)); }
    ResultActions change(UUID id, String action, Cookie cookie) throws Exception {
        return mvc.perform(CsrfTestClient.protect(mvc, patch(BASE + "/" + id + "/" + action)).cookie(cookie));
    }
}
