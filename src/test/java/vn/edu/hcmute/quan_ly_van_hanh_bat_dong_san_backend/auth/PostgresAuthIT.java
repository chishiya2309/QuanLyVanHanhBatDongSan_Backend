package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.auth;

import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.postgresql.PostgreSQLContainer;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AccountRole;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.ExternalIdentity;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.ExternalIdentityRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.security.GoogleLoginHandlers;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.AuthenticationService;
import java.util.*;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AuthMessages.LOGOUT_FAILURE;

@SpringBootTest(properties = {"spring.flyway.enabled=true", "spring.jpa.hibernate.ddl-auto=validate",
        "spring.datasource.driver-class-name=org.postgresql.Driver", "uc02.postgres-tests=true"})
class PostgresAuthIT extends AuthApiTest {
    private static PostgreSQLContainer postgres;
    @Autowired vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.GoogleAuthenticationService authentication;
    @Autowired ExternalIdentityRepository identities;
    @Autowired vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.SessionMaintenance maintenance;

    @DynamicPropertySource static void database(DynamicPropertyRegistry registry) {
        String external = System.getenv("UC02_TEST_JDBC_URL");
        if (external != null && !external.isBlank()) {
            if (!external.matches("jdbc:postgresql://[^/]+/uc02_test(?:_[A-Za-z0-9]+)?"))
                throw new IllegalArgumentException("External integration database must be named uc02_test or uc02_test_<suffix>");
            registry.add("spring.datasource.url", () -> external);
            registry.add("spring.datasource.username", () -> System.getenv().getOrDefault("UC02_TEST_DB_USER", "uc02_test"));
            registry.add("spring.datasource.password", () -> System.getenv().getOrDefault("UC02_TEST_DB_PASSWORD", ""));
        } else {
            postgres = new PostgreSQLContainer("postgres:18-alpine");
            postgres.start();
            registry.add("spring.datasource.url", postgres::getJdbcUrl);
            registry.add("spring.datasource.username", postgres::getUsername);
            registry.add("spring.datasource.password", postgres::getPassword);
        }
    }

    @AfterAll static void stopContainer() { if (postgres != null) postgres.stop(); }
    @AfterEach void removeFaults() {
        jdbc.execute("DROP TRIGGER IF EXISTS uc02_test_failure ON auth_sessions");
        jdbc.execute("DROP TRIGGER IF EXISTS uc02_test_failure ON external_identities");
        jdbc.execute("DROP FUNCTION IF EXISTS uc02_test_failure()");
    }

    @Test void migrationsAndMappingsWorkOnPostgres() {
        assertEquals(List.of("1", "2", "3", "4", "5", "6", "7", "8", "9", "10", "11", "11.1", "12", "13", "14", "15", "16"), jdbc.queryForList(
                "select version from flyway_schema_history where success order by installed_rank", String.class));
    }

    @Test void concurrentRefreshHasOneWinnerThenCommitsRevocation() throws Exception {
        fixture(AccountRole.ADMIN, "user");
        var login = mvc.perform(CsrfTestClient.protect(mvc, post("/api/v1/auth/login"))
                .contentType(MediaType.APPLICATION_JSON).content(payload())).andExpect(status().isOk()).andReturn();
        var refresh = cookie(login, "crm_refresh");
        List<MvcResult> results = race(() -> mvc.perform(CsrfTestClient.protect(mvc, post("/api/v1/auth/refresh"))
                .cookie(refresh)).andReturn());
        assertEquals(List.of(200, 401), results.stream().map(r -> r.getResponse().getStatus()).sorted().toList());
        assertEquals(1, jdbc.queryForObject("select count(*) from refresh_token_history", Integer.class));
        assertNotNull(jdbc.queryForObject("select revoked_at from auth_sessions", Object.class));
        var winner = results.stream().filter(r -> r.getResponse().getStatus() == 200).findFirst().orElseThrow();
        mvc.perform(get("/api/v1/auth/me").cookie(cookie(winner, "crm_access"))).andExpect(status().isUnauthorized());
    }

    @Test void concurrentLinkConsumesOnePendingRequestExactlyOnce() throws Exception {
        fixture(AccountRole.ADMIN, "user");
        UUID pending = authentication.google(new vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.VerifiedGoogleIdentity("subject", "new@gmail.com", true, null, null)).pendingId();
        List<MvcResult> results = race(() -> link(pending));
        assertEquals(List.of(200, 401), results.stream().map(r -> r.getResponse().getStatus()).sorted().toList());
        assertEquals(1, identities.count());
        assertEquals(1, jdbc.queryForObject("select count(*) from auth_sessions", Integer.class));
        assertNotNull(jdbc.queryForObject("select consumed_at from pending_external_logins", Object.class));
    }

    @Test void independentPendingRequestsCannotBindTheSameIdentityTwice() throws Exception {
        fixture(AccountRole.ADMIN, "user");
        UUID first = authentication.google(new vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.VerifiedGoogleIdentity("subject", "new@gmail.com", true, null, null)).pendingId(), second = authentication.google(new vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.VerifiedGoogleIdentity("subject", "new@gmail.com", true, null, null)).pendingId();
        var counter = new java.util.concurrent.atomic.AtomicInteger();
        List<MvcResult> results = race(() -> link(counter.getAndIncrement() == 0 ? first : second));
        assertEquals(List.of(200, 409), results.stream().map(r -> r.getResponse().getStatus()).sorted().toList());
        assertEquals(1, identities.count());
        assertEquals(1, jdbc.queryForObject("select count(*) from auth_sessions", Integer.class));
        assertEquals(1, jdbc.queryForObject("select count(*) from pending_external_logins where consumed_at is not null", Integer.class));
    }

    @Test void sessionInsertFailureReturns500WithoutCookiesOrPartialLink() throws Exception {
        fixture(AccountRole.ADMIN, "user");
        UUID pending = authentication.google(new vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.VerifiedGoogleIdentity("subject", "new@gmail.com", true, null, null)).pendingId();
        failInserts("auth_sessions");
        var result = link(pending);
        assertEquals(500, result.getResponse().getStatus());
        assertTrue(result.getResponse().getHeaders("Set-Cookie").stream().noneMatch(h -> h.startsWith("crm_access=") || h.startsWith("crm_refresh=")));
        assertEquals(0, identities.count());
        assertEquals(0, jdbc.queryForObject("select count(*) from auth_sessions", Integer.class));
        assertNull(jdbc.queryForObject("select consumed_at from pending_external_logins", Object.class));
        var passwordLogin = mvc.perform(CsrfTestClient.protect(mvc, post("/api/v1/auth/login"))
                .contentType(MediaType.APPLICATION_JSON).content(payload())).andExpect(status().isInternalServerError()).andReturn();
        assertTrue(passwordLogin.getResponse().getHeaders("Set-Cookie").stream().noneMatch(h -> h.startsWith("crm_access=")));
    }

    @Test void identityInsertFailureRollsBackAndAllowsRetry() throws Exception {
        fixture(AccountRole.ADMIN, "user");
        UUID pending = authentication.google(new vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.VerifiedGoogleIdentity("subject", "new@gmail.com", true, null, null)).pendingId();
        failInserts("external_identities");
        assertEquals(500, link(pending).getResponse().getStatus());
        assertEquals(0, identities.count());
        assertEquals(0, jdbc.queryForObject("select count(*) from auth_sessions", Integer.class));
        assertNull(jdbc.queryForObject("select consumed_at from pending_external_logins", Object.class));
        removeFaults();
        assertEquals(200, link(pending).getResponse().getStatus());
    }

    @Test void postgresEnforcesBothGoogleUniquenessConstraints() {
        var account = fixture(AccountRole.ADMIN, "user");
        var other = fixture(AccountRole.ADMIN, "other");
        identities.saveAndFlush(new ExternalIdentity(account, "subject", clock.instant()));
        assertThrows(DataIntegrityViolationException.class, () -> identities.saveAndFlush(new ExternalIdentity(other, "subject", clock.instant())));
        assertThrows(DataIntegrityViolationException.class, () -> identities.saveAndFlush(new ExternalIdentity(account, "second", clock.instant())));
        assertEquals(1, identities.count());
    }

    @Test void failedRotationRollsBackHistoryAndLeavesOldTokenUsable() throws Exception {
        fixture(AccountRole.ADMIN, "user");
        var login = mvc.perform(CsrfTestClient.protect(mvc, post("/api/v1/auth/login"))
                .contentType(MediaType.APPLICATION_JSON).content(payload())).andExpect(status().isOk()).andReturn();
        var refresh = cookie(login, "crm_refresh");
        String originalHash = jdbc.queryForObject("select token_hash from auth_sessions", String.class);
        failWrites("auth_sessions", "UPDATE");
        var failed = mvc.perform(CsrfTestClient.protect(mvc, post("/api/v1/auth/refresh")).cookie(refresh))
                .andExpect(status().isInternalServerError()).andReturn();
        assertTrue(failed.getResponse().getHeaders("Set-Cookie").stream().noneMatch(h -> h.startsWith("crm_access=") || h.startsWith("crm_refresh=")));
        assertEquals(originalHash, jdbc.queryForObject("select token_hash from auth_sessions", String.class));
        assertEquals(0, jdbc.queryForObject("select count(*) from refresh_token_history", Integer.class));
        removeFaults();
        mvc.perform(CsrfTestClient.protect(mvc, post("/api/v1/auth/refresh")).cookie(refresh)).andExpect(status().isOk());
    }

    @ParameterizedTest @ValueSource(booleans = {false, true})
    void failedLogoutFlushOrDeferredCommitRollsBackAndPreservesCookiesForRetry(boolean deferred) throws Exception {
        fixture(AccountRole.ADMIN, "user");
        var login = mvc.perform(CsrfTestClient.protect(mvc, post("/api/v1/auth/login"))
                .contentType(MediaType.APPLICATION_JSON).content(payload())).andExpect(status().isOk()).andReturn();
        var before = jdbc.queryForMap("select revoked_at, last_activity_at, expires_at from auth_sessions");
        if (deferred) {
            jdbc.execute("CREATE FUNCTION uc02_test_failure() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN RAISE EXCEPTION 'uc03 injected commit failure' USING ERRCODE = '23514'; END; $$");
            jdbc.execute("CREATE CONSTRAINT TRIGGER uc02_test_failure AFTER UPDATE ON auth_sessions DEFERRABLE INITIALLY DEFERRED FOR EACH ROW EXECUTE FUNCTION uc02_test_failure()");
        } else failWrites("auth_sessions", "UPDATE");
        var local = new MockHttpSession();
        var failed = mvc.perform(CsrfTestClient.protect(mvc, post("/api/v1/auth/logout").session(local))
                        .cookie(cookie(login, "crm_refresh"), cookie(login, "crm_access")))
                .andExpect(status().isInternalServerError()).andExpect(jsonPath("$.message").value(LOGOUT_FAILURE))
                .andExpect(jsonPath("$.status").value(500)).andExpect(jsonPath("$.error").value("Internal Server Error"))
                .andExpect(header().string("Cache-Control", "no-store")).andReturn();
        assertTrue(failed.getResponse().getHeaders("Set-Cookie").isEmpty());
        assertFalse(local.isInvalid());
        assertEquals(before, jdbc.queryForMap("select revoked_at, last_activity_at, expires_at from auth_sessions"));
        mvc.perform(get("/api/v1/auth/me").cookie(cookie(login, "crm_access"))).andExpect(status().isOk());
        removeFaults();
        mvc.perform(CsrfTestClient.protect(mvc, post("/api/v1/auth/logout").session(local))
                        .cookie(cookie(login, "crm_refresh"), cookie(login, "crm_access")))
                .andExpect(status().isOk());
        assertTrue(local.isInvalid());
        mvc.perform(get("/api/v1/auth/me").cookie(cookie(login, "crm_access"))).andExpect(status().isUnauthorized());
        mvc.perform(CsrfTestClient.protect(mvc, post("/api/v1/auth/refresh"))
                .cookie(cookie(login, "crm_refresh"))).andExpect(status().isUnauthorized());
    }

    @RepeatedTest(3) void concurrentLogoutAndRefreshLeaveNoUsableTokens() throws Exception {
        fixture(AccountRole.ADMIN, "user");
        var login = mvc.perform(CsrfTestClient.protect(mvc, post("/api/v1/auth/login"))
                .contentType(MediaType.APPLICATION_JSON).content(payload())).andExpect(status().isOk()).andReturn();
        var counter = new java.util.concurrent.atomic.AtomicInteger();
        var results = race(() -> {
            String route = counter.getAndIncrement() == 0 ? "logout" : "refresh";
            return mvc.perform(CsrfTestClient.protect(mvc, post("/api/v1/auth/" + route))
                    .cookie(cookie(login, "crm_refresh"), cookie(login, "crm_access"))).andReturn();
        });
        var logout = results.stream().filter(r -> r.getRequest().getRequestURI().endsWith("/logout")).findFirst().orElseThrow();
        var refresh = results.stream().filter(r -> r.getRequest().getRequestURI().endsWith("/refresh")).findFirst().orElseThrow();
        assertEquals(200, logout.getResponse().getStatus());
        assertTrue(Set.of(200, 401).contains(refresh.getResponse().getStatus()));
        assertNotNull(jdbc.queryForObject("select revoked_at from auth_sessions", Object.class));
        var grants = new ArrayList<MvcResult>(); grants.add(login);
        if (refresh.getResponse().getStatus() == 200) grants.add(refresh);
        for (var grant : grants) {
            mvc.perform(get("/api/v1/auth/me").cookie(cookie(grant, "crm_access"))).andExpect(status().isUnauthorized());
            mvc.perform(CsrfTestClient.protect(mvc, post("/api/v1/auth/refresh"))
                    .cookie(cookie(grant, "crm_refresh"))).andExpect(status().isUnauthorized());
        }
    }

    @Test void cleanupRetainsReplayHistoryUntilAbsoluteExpiry() throws Exception {
        fixture(AccountRole.ADMIN, "user");
        var login = mvc.perform(CsrfTestClient.protect(mvc, post("/api/v1/auth/login"))
                .contentType(MediaType.APPLICATION_JSON).content(payload())).andExpect(status().isOk()).andReturn();
        mvc.perform(CsrfTestClient.protect(mvc, post("/api/v1/auth/refresh")).cookie(cookie(login, "crm_refresh")))
                .andExpect(status().isOk());
        authentication.google(new vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.VerifiedGoogleIdentity("unlinked-subject", "new@gmail.com", true, null, null));
        clock.advance(java.time.Duration.ofDays(6));
        maintenance.removeExpiredRecords();
        assertEquals(0, jdbc.queryForObject("select count(*) from pending_external_logins", Integer.class));
        assertEquals(1, jdbc.queryForObject("select count(*) from refresh_token_history", Integer.class));
        assertEquals(1, jdbc.queryForObject("select count(*) from auth_sessions", Integer.class));
        clock.advance(java.time.Duration.ofDays(24));
        maintenance.removeExpiredRecords();
        assertEquals(0, jdbc.queryForObject("select count(*) from refresh_token_history", Integer.class));
        assertEquals(0, jdbc.queryForObject("select count(*) from auth_sessions", Integer.class));
    }

    private MvcResult link(UUID pending) throws Exception {
        var session = new MockHttpSession(); session.setAttribute(GoogleLoginHandlers.PENDING_ID, pending);
        return mvc.perform(CsrfTestClient.protect(mvc, post("/api/v1/auth/google/register").session(session))
                .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(Map.of("flowId", pending,
                        "fullName", "Nhà An", "phoneNumber", "0347983243", "password", password, "confirmPassword", password)))).andReturn();
    }

    private String payload() { return json.writeValueAsString(Map.of("loginName", "user", "password", password)); }

    private List<MvcResult> race(Callable<MvcResult> operation) throws Exception {
        var ready = new CountDownLatch(2); var start = new CountDownLatch(1);
        Callable<MvcResult> contender = () -> { ready.countDown(); assertTrue(start.await(10, TimeUnit.SECONDS)); return operation.call(); };
        try (var pool = Executors.newFixedThreadPool(2)) {
            Future<MvcResult> first = pool.submit(contender), second = pool.submit(contender);
            assertTrue(ready.await(10, TimeUnit.SECONDS)); start.countDown();
            return List.of(first.get(30, TimeUnit.SECONDS), second.get(30, TimeUnit.SECONDS));
        }
    }

    private void failInserts(String table) {
        failWrites(table, "INSERT");
    }

    private void failWrites(String table, String operation) {
        jdbc.execute("CREATE FUNCTION uc02_test_failure() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN RAISE EXCEPTION 'uc02 injected failure'; END; $$");
        jdbc.execute("CREATE TRIGGER uc02_test_failure BEFORE " + operation + " ON " + table + " FOR EACH ROW EXECUTE FUNCTION uc02_test_failure()");
    }
}
