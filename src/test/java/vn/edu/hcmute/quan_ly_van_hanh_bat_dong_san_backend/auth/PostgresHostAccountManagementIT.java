package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.auth;

import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MvcResult;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AccountRole;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.AuthFailure;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.ExternalIdentity;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.AuthenticationService;
import java.util.*;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.HostAccountMessages.*;

@SpringBootTest(properties = {"spring.flyway.enabled=true", "spring.jpa.hibernate.ddl-auto=validate",
        "spring.datasource.driver-class-name=org.postgresql.Driver", "uc07.postgres-tests=true"})
class PostgresHostAccountManagementIT extends HostAccountManagementApiTest {
    @Autowired vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.GoogleAuthenticationService authentication;

    @DynamicPropertySource static void database(DynamicPropertyRegistry registry) { PostgresAuthIT.database(registry); }
    @AfterAll static void stopContainer() { PostgresAuthIT.stopContainer(); }

    @AfterEach void removeFaults() {
        for (String table : List.of("accounts", "auth_sessions"))
            jdbc.execute("DROP TRIGGER IF EXISTS uc07_test_failure ON " + table);
        jdbc.execute("DROP FUNCTION IF EXISTS uc07_test_failure()");
    }

    @Test void concurrentSameActionHasOneWinnerAndOppositeActionsSerialize() throws Exception {
        var admin = account(AccountRole.ADMIN, "admin@example.test");
        var host = account(AccountRole.HOST, "host@example.test");
        var cookie = access(login(admin));
        assertEquals(List.of(200, 409), race(() -> change(host.getId(), "lock", cookie).andReturn().getResponse().getStatus(),
                () -> change(host.getId(), "lock", cookie).andReturn().getResponse().getStatus()).stream().sorted().toList());
        assertEquals("LOCKED", statusOf(host.getId()));
        assertEquals(List.of(200, 409), race(() -> change(host.getId(), "unlock", cookie).andReturn().getResponse().getStatus(),
                () -> change(host.getId(), "unlock", cookie).andReturn().getResponse().getStatus()).stream().sorted().toList());
        assertEquals("ACTIVE", statusOf(host.getId()));
        var results = race(() -> change(host.getId(), "lock", cookie).andReturn().getResponse().getStatus(),
                () -> change(host.getId(), "unlock", cookie).andReturn().getResponse().getStatus());
        assertTrue(results.contains(200));
        assertTrue(results.contains(409) || results.equals(List.of(200, 200)));
        assertEquals(results.contains(409) ? "LOCKED" : "ACTIVE", statusOf(host.getId()));
    }

    @Test void concurrentPasswordLoginCannotLeaveUsableSessionAfterLock() throws Exception {
        var admin = account(AccountRole.ADMIN, "admin@example.test");
        var host = account(AccountRole.HOST, "host@example.test");
        var cookie = access(login(admin));
        var results = race(() -> change(host.getId(), "lock", cookie).andReturn(),
                () -> signIn(host.getLoginName()).andReturn());
        assertEquals(200, results.getFirst().getResponse().getStatus());
        int loginStatus = results.getLast().getResponse().getStatus();
        assertTrue(loginStatus == 200 || loginStatus == 403);
        if (loginStatus == 200)
            mvc.perform(get("/api/v1/auth/me").cookie(access(results.getLast()))).andExpect(status().isUnauthorized());
        assertNoActiveHostSessions(host.getId());
    }

    @Test void concurrentGoogleLoginCannotLeaveUsableSessionAfterLock() throws Exception {
        var admin = account(AccountRole.ADMIN, "admin@example.test");
        var host = account(AccountRole.HOST, "host@example.test");
        identities.saveAndFlush(new ExternalIdentity(host, "verified-google-subject", clock.instant()));
        var cookie = access(login(admin));
        var results = race(() -> change(host.getId(), "lock", cookie).andReturn().getResponse().getStatus(), () -> {
            try { return authentication.google(new vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.VerifiedGoogleIdentity("verified-google-subject", null, false, null, null)).grant() == null ? 500 : 200; }
            catch (AuthFailure failure) { return failure.getStatus().value(); }
        });
        assertEquals(200, results.getFirst());
        assertTrue(results.getLast() == 200 || results.getLast() == 403);
        assertNoActiveHostSessions(host.getId());
    }

    @Test void concurrentRefreshCannotRecreateUsableHostSessionAfterLock() throws Exception {
        var admin = account(AccountRole.ADMIN, "admin@example.test");
        var host = account(AccountRole.HOST, "host@example.test");
        var grant = login(host);
        var cookie = access(login(admin));
        var results = race(() -> change(host.getId(), "lock", cookie).andReturn(), () -> mvc.perform(
                CsrfTestClient.protect(mvc, post("/api/v1/auth/refresh"))
                        .cookie(AuthApiTest.cookie(grant, "crm_refresh"))).andReturn());
        assertEquals(200, results.getFirst().getResponse().getStatus());
        int refreshStatus = results.getLast().getResponse().getStatus();
        assertTrue(refreshStatus == 200 || refreshStatus == 401);
        if (refreshStatus == 200)
            mvc.perform(get("/api/v1/auth/me").cookie(access(results.getLast()))).andExpect(status().isUnauthorized());
        assertNoActiveHostSessions(host.getId());
    }

    @ParameterizedTest @CsvSource({"accounts,false", "accounts,true", "auth_sessions,false", "auth_sessions,true"})
    void accountOrSessionUpdateFailureRollsBackLockEvenAtCommit(String table, boolean deferred) throws Exception {
        var admin = account(AccountRole.ADMIN, "admin@example.test");
        var host = account(AccountRole.HOST, "host@example.test");
        var cookie = access(login(admin));
        var hostGrant = login(host);
        var before = jdbc.queryForList("select * from auth_sessions where account_id=?", host.getId());
        fault(table, deferred);
        change(host.getId(), "lock", cookie).andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.message").value(LOCK_FAILURE));
        assertEquals("ACTIVE", statusOf(host.getId()));
        assertEquals(before, jdbc.queryForList("select * from auth_sessions where account_id=?", host.getId()));
        mvc.perform(get("/api/v1/auth/me").cookie(access(hostGrant))).andExpect(status().isOk());
        removeFaults();
        change(host.getId(), "lock", cookie).andExpect(status().isOk());
    }

    @ParameterizedTest @org.junit.jupiter.params.provider.ValueSource(booleans = {false, true})
    void accountUpdateFailureRollsBackUnlockEvenAtCommit(boolean deferred) throws Exception {
        var admin = account(AccountRole.ADMIN, "admin@example.test");
        var host = account(AccountRole.HOST, "host@example.test");
        var cookie = access(login(admin));
        change(host.getId(), "lock", cookie).andExpect(status().isOk());
        fault("accounts", deferred);
        change(host.getId(), "unlock", cookie).andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.message").value(UNLOCK_FAILURE));
        assertEquals("LOCKED", statusOf(host.getId()));
        removeFaults();
        change(host.getId(), "unlock", cookie).andExpect(status().isOk());
    }

    private void fault(String table, boolean deferred) {
        jdbc.execute("CREATE FUNCTION uc07_test_failure() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN RAISE EXCEPTION 'uc07 injected failure' USING ERRCODE = '23514'; END; $$");
        jdbc.execute(deferred
                ? "CREATE CONSTRAINT TRIGGER uc07_test_failure AFTER UPDATE ON " + table
                    + " DEFERRABLE INITIALLY DEFERRED FOR EACH ROW EXECUTE FUNCTION uc07_test_failure()"
                : "CREATE TRIGGER uc07_test_failure BEFORE UPDATE ON " + table
                    + " FOR EACH ROW EXECUTE FUNCTION uc07_test_failure()");
    }

    private void assertNoActiveHostSessions(UUID accountId) {
        assertEquals(0, jdbc.queryForObject("select count(*) from auth_sessions where account_id=? and revoked_at is null",
                Integer.class, accountId));
    }

    private <T> List<T> race(Callable<T> first, Callable<T> second) throws Exception {
        var barrier = new CyclicBarrier(2);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var a = executor.submit(() -> { barrier.await(10, TimeUnit.SECONDS); return first.call(); });
            var b = executor.submit(() -> { barrier.await(10, TimeUnit.SECONDS); return second.call(); });
            return List.of(a.get(45, TimeUnit.SECONDS), b.get(45, TimeUnit.SECONDS));
        }
    }
}
