package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.auth;

import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.*;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MvcResult;
import java.util.*;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.mockito.Mockito.*;
import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.PasswordResetMessages.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AccountRole;

@SpringBootTest(properties = {"spring.flyway.enabled=true", "spring.jpa.hibernate.ddl-auto=validate",
        "spring.datasource.driver-class-name=org.postgresql.Driver", "uc06.postgres-tests=true"})
class PostgresPasswordResetIT extends PasswordResetApiTest {
    @DynamicPropertySource static void database(DynamicPropertyRegistry registry) { PostgresAuthIT.database(registry); }
    @AfterAll static void stopContainer() { PostgresAuthIT.stopContainer(); }

    @AfterEach void removeFaults() {
        for (String table : List.of("accounts", "password_reset_tokens", "auth_sessions"))
            jdbc.execute("DROP TRIGGER IF EXISTS uc06_test_failure ON " + table);
        jdbc.execute("DROP FUNCTION IF EXISTS uc06_test_failure()");
    }

    @Test void migrationAddsOnlyTokenHashesWithForeignKeyAndUniqueConstraint() {
        assertEquals(List.of("1", "2", "3", "4", "5", "6", "7", "8", "9", "10", "11", "11.1", "12", "13", "14", "15", "16"), jdbc.queryForList("select version from flyway_schema_history where success order by installed_rank", String.class));
        assertEquals(List.of("id", "account_id", "token_hash", "created_at", "expires_at", "used_at", "invalidated_at"),
                jdbc.queryForList("select column_name from information_schema.columns where table_name='password_reset_tokens' order by ordinal_position", String.class));
    }

    @ParameterizedTest @ValueSource(booleans = {false, true})
    void concurrentSameOrDifferentTokensHaveExactlyOneWinner(boolean differentTokens) throws Exception {
        fixture(AccountRole.ADMIN, "user@example.test");
        String first = issue("user@example.test");
        String second = differentTokens ? issue("user@example.test") : first;
        var results = race(() -> complete(first, "firstPassword123", "firstPassword123").andReturn(),
                () -> complete(second, "secondPassword123", "secondPassword123").andReturn());
        assertEquals(List.of(200, 400), results.stream().map(r -> r.getResponse().getStatus()).sorted().toList());
        int winner = results.getFirst().getResponse().getStatus() == 200 ? 0 : 1;
        String expected = winner == 0 ? "firstPassword123" : "secondPassword123";
        assertTrue(encoder.matches(expected, accounts.findByLoginNameNorm("user@example.test").orElseThrow().getPasswordHash()));
        assertEquals(1, jdbc.queryForObject("select count(*) from password_reset_tokens where used_at is not null", Integer.class));
    }

    @ParameterizedTest @CsvSource({"accounts,false", "accounts,true", "password_reset_tokens,false",
            "password_reset_tokens,true", "auth_sessions,false", "auth_sessions,true"})
    void flushAndDeferredCommitFailuresRollbackEveryChange(String table, boolean deferred) throws Exception {
        var account = fixture(AccountRole.ADMIN, "user@example.test");
        login(account.getLoginName(), OLD_PASSWORD).andExpect(status().isOk());
        login(account.getLoginName(), OLD_PASSWORD).andExpect(status().isOk());
        String raw = issue(account.getLoginName()); issue(account.getLoginName());
        var beforeTokens = jdbc.queryForList("select * from password_reset_tokens order by id");
        var beforeSessions = jdbc.queryForList("select * from auth_sessions order by id");
        String oldHash = accounts.findById(account.getId()).orElseThrow().getPasswordHash();
        fault(table, "UPDATE", deferred);
        var result = complete(raw, NEW_PASSWORD, NEW_PASSWORD).andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.message").value(FAILURE)).andExpect(header().string("Cache-Control", "no-store")).andReturn();
        AuthApiTest.assertNoAuthCookieChanges(result);
        assertEquals(oldHash, accounts.findById(account.getId()).orElseThrow().getPasswordHash());
        assertEquals(beforeTokens, jdbc.queryForList("select * from password_reset_tokens order by id"));
        assertEquals(beforeSessions, jdbc.queryForList("select * from auth_sessions order by id"));
        removeFaults();
        complete(raw, NEW_PASSWORD, NEW_PASSWORD).andExpect(status().isOk());
    }

    @ParameterizedTest @ValueSource(booleans = {false, true})
    void tokenInsertOrCommitFailureReturnsAcknowledgementAndDoesNotSendEmail(boolean deferred) throws Exception {
        fixture(AccountRole.ADMIN, "user@example.test");
        String previous = issue("user@example.test");
        clearInvocations(email);
        fault("password_reset_tokens", "INSERT", deferred);
        call(FORGOT, Map.of("email", "user@example.test")).andExpect(status().isOk()).andExpect(jsonPath("$.message").value(ACCEPTED));
        verifyNoInteractions(email); assertEquals(1, count("password_reset_tokens"));
        removeFaults(); validate(previous).andExpect(status().isOk());
    }

    private void fault(String table, String event, boolean deferred) {
        jdbc.execute("CREATE FUNCTION uc06_test_failure() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN RAISE EXCEPTION 'uc06 injected failure' USING ERRCODE = '23514'; END; $$");
        jdbc.execute(deferred
                ? "CREATE CONSTRAINT TRIGGER uc06_test_failure AFTER " + event + " ON " + table + " DEFERRABLE INITIALLY DEFERRED FOR EACH ROW EXECUTE FUNCTION uc06_test_failure()"
                : "CREATE TRIGGER uc06_test_failure BEFORE " + event + " ON " + table + " FOR EACH ROW EXECUTE FUNCTION uc06_test_failure()");
    }

    @Test void concurrentOldPasswordLoginCannotLeaveAUsableSessionAfterReset() throws Exception {
        var account = fixture(AccountRole.ADMIN, "user@example.test");
        String raw = issue(account.getLoginName());
        var results = race(() -> complete(raw, NEW_PASSWORD, NEW_PASSWORD).andReturn(),
                () -> login(account.getLoginName(), OLD_PASSWORD).andReturn());
        assertEquals(200, results.getFirst().getResponse().getStatus());
        assertTrue(List.of(200, 401).contains(results.getLast().getResponse().getStatus()));
        assertEquals(0, jdbc.queryForObject("select count(*) from auth_sessions where account_id=? and revoked_at is null", Integer.class, account.getId()));
    }

    private List<MvcResult> race(Callable<MvcResult> first, Callable<MvcResult> second) throws Exception {
        var barrier = new CyclicBarrier(2);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var a = executor.submit(() -> { barrier.await(10, TimeUnit.SECONDS); return first.call(); });
            var b = executor.submit(() -> { barrier.await(10, TimeUnit.SECONDS); return second.call(); });
            return List.of(a.get(30, TimeUnit.SECONDS), b.get(30, TimeUnit.SECONDS));
        }
    }
}
