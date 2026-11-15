package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.auth;

import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MvcResult;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AccountRole;
import java.util.*;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.ProfileMessages.*;

@SpringBootTest(properties = {"spring.flyway.enabled=true", "spring.jpa.hibernate.ddl-auto=validate",
        "spring.datasource.driver-class-name=org.postgresql.Driver", "uc04.postgres-tests=true"})
class PostgresProfileIT extends ProfileApiTest {
    @DynamicPropertySource static void database(DynamicPropertyRegistry registry) { PostgresAuthIT.database(registry); }
    @AfterAll static void stopContainer() { PostgresAuthIT.stopContainer(); }
    @AfterEach void removeFaults() {
        jdbc.execute("DROP TRIGGER IF EXISTS uc04_test_failure ON hosts");
        jdbc.execute("DROP FUNCTION IF EXISTS uc04_test_failure()");
    }

    @Test void migrationV3PreservesExistingSchemaAndAddsProfiles() {
        assertEquals(List.of("1", "2", "3", "4", "5", "6", "7", "8", "9", "10", "11", "11.1", "12", "13", "14", "15", "16"), jdbc.queryForList("select version from flyway_schema_history where success order by installed_rank", String.class));
        assertThrows(IllegalArgumentException.class, () -> new vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.AdminProfile(
                fixture(AccountRole.HOST, "user"), "Not admin", "not@example.test", null));
    }

    @ParameterizedTest @ValueSource(booleans = {false, true})
    void databaseFlushAndCommitFailuresRollbackAndCompensateNewS3Object(boolean deferred) throws Exception {
        var account = fixture(AccountRole.HOST, "user");
        var grant = login("user");
        var before = state(AccountRole.HOST, account.getId());
        String key = "profiles/hosts/" + UUID.randomUUID() + "/" + UUID.randomUUID() + ".png";
        when(images.upload(any(), any())).thenReturn(key);
        jdbc.execute("CREATE FUNCTION uc04_test_failure() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN RAISE EXCEPTION 'uc04 injected failure' USING ERRCODE = '23514'; END; $$");
        jdbc.execute(deferred
                ? "CREATE CONSTRAINT TRIGGER uc04_test_failure AFTER UPDATE ON hosts DEFERRABLE INITIALLY DEFERRED FOR EACH ROW EXECUTE FUNCTION uc04_test_failure()"
                : "CREATE TRIGGER uc04_test_failure BEFORE UPDATE ON hosts FOR EACH ROW EXECUTE FUNCTION uc04_test_failure()");
        upload(grant, "{\"businessName\":\"overwrite\",\"phoneNumber\":\"+84999999999\"}", png())
                .andExpect(status().isInternalServerError()).andExpect(jsonPath("$.message").value(SAVE_FAILURE));
        assertEquals(before, state(AccountRole.HOST, account.getId()));
        verify(images).deleteUnreferenced(key);
        removeFaults();
        update(grant, "{\"businessName\":\"Retry successful\"}").andExpect(status().isOk())
                .andExpect(jsonPath("$.data.businessName").value("Retry successful"));
    }

    @Test void concurrentHostsCannotClaimTheSamePhone() throws Exception {
        fixture(AccountRole.HOST, "user"); fixture(AccountRole.HOST, "other");
        var first = login("user"); var second = login("other");
        var results = race(() -> update(first, "{\"phoneNumber\":\"+84911111111\"}").andReturn(),
                () -> update(second, "{\"phoneNumber\":\"0911111111\"}").andReturn());
        assertEquals(List.of(200, 409), results.stream().map(r -> r.getResponse().getStatus()).sorted().toList());
        var loser = results.stream().filter(r -> r.getResponse().getStatus() == 409).findFirst().orElseThrow();
        assertEquals(PHONE_DUPLICATE, json.readTree(loser.getResponse().getContentAsString()).get("message").asText());
        assertEquals(1, jdbc.queryForObject("select count(*) from hosts where business_phone='+84911111111'", Integer.class));
    }

    @Test void concurrentPartialUpdatesMergeWithoutLosingOtherFields() throws Exception {
        fixture(AccountRole.HOST, "user");
        var grant = login("user");
        for (var result : race(() -> update(grant, "{\"businessName\":\"New name\"}").andReturn(),
                () -> update(grant, "{\"officeAddress\":\"New office\"}").andReturn()))
            assertEquals(200, result.getResponse().getStatus());
        assertEquals("New name", jdbc.queryForObject("select business_name from hosts", String.class));
        assertEquals("New office", jdbc.queryForObject("select office_address from hosts", String.class));
        assertEquals("user@example.test", jdbc.queryForObject("select business_email from hosts", String.class));
    }

    private List<MvcResult> race(Callable<MvcResult> first, Callable<MvcResult> second) throws Exception {
        var ready = new CountDownLatch(2); var start = new CountDownLatch(1);
        try (var pool = Executors.newFixedThreadPool(2)) {
            var a = pool.submit(() -> run(first, ready, start));
            var b = pool.submit(() -> run(second, ready, start));
            assertTrue(ready.await(10, TimeUnit.SECONDS)); start.countDown();
            return List.of(a.get(30, TimeUnit.SECONDS), b.get(30, TimeUnit.SECONDS));
        }
    }
    private MvcResult run(Callable<MvcResult> task, CountDownLatch ready, CountDownLatch start) throws Exception {
        ready.countDown(); assertTrue(start.await(10, TimeUnit.SECONDS)); return task.call();
    }
}
