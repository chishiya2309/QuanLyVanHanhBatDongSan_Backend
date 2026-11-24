package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.auth;

import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AccountRole;
import java.util.*;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AssetMessages.*;
import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AssetRoutes.BASE;

@SpringBootTest(properties = {"spring.flyway.enabled=true", "spring.jpa.hibernate.ddl-auto=validate",
        "spring.datasource.driver-class-name=org.postgresql.Driver", "uc17.postgres-tests=true"})
class PostgresAssetManagementIT extends AssetManagementApiTest {
    @Autowired PlatformTransactionManager transactions;
    @Autowired vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.AssetRepository assets;

    @DynamicPropertySource static void database(DynamicPropertyRegistry registry) { PostgresAuthIT.database(registry); }
    @AfterAll static void stopContainer() { PostgresAuthIT.stopContainer(); }

    @BeforeEach void removeFaults() {
        for (String table : List.of("assets", "asset_condition_records"))
            jdbc.execute("DROP TRIGGER IF EXISTS uc17_test_failure ON " + table);
        jdbc.execute("DROP FUNCTION IF EXISTS uc17_test_failure()");
    }

    @AfterEach void removeFaultsAfterTest() { removeFaults(); }

    @Test void flywaySchemaValidatesAndDatabaseConstraintsPreserveHistory() throws Exception {
        assertEquals(List.of("1", "2", "3", "4", "5", "6", "7", "8", "9", "10", "11", "11.1", "12", "13", "14", "15", "16"), jdbc.queryForList(
                "select version from flyway_schema_history where success order by installed_rank", String.class));
        var owner = account(AccountRole.HOST, "owner");
        var cookie = login(owner);
        UUID id = create(cookie, "Bed", 1);
        UUID hostId = hosts.findByAccountId(owner.getId()).orElseThrow().getId();
        assertEquals(id, assets.largeOffsetWindow(hostId, null, 20, 0).getFirst().getId());
        assertEquals(id, assets.largeOffsetWindow(hostId, "%bed%", 20, 0).getFirst().getId());
        assertTrue(assets.largeOffsetWindow(UUID.randomUUID(), null, 20, 0).isEmpty());
        assertTrue(assets.largeOffsetWindow(hostId, null, 20, (long) Integer.MAX_VALUE + 1).isEmpty());
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update("update assets set purchase_value=-1 where id=?", id));
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update("update assets set condition='UNKNOWN' where id=?", id));
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update("delete from assets where id=?", id));
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update("delete from accounts where id=?", owner.getId()));
        assertEquals(1, recordCount(id));
    }

    @ParameterizedTest @CsvSource({
            "assets, INSERT, false", "asset_condition_records, INSERT, false",
            "assets, INSERT, true", "asset_condition_records, INSERT, true"
    })
    void failedCreateFlushOrCommitLeavesNeitherAssetNorInitialRecord(String table, String operation, boolean deferred) throws Exception {
        var cookie = login(account(AccountRole.HOST, "owner"));
        failWrites(table, operation, deferred);
        var failed = write(post(BASE), cookie, "{\"name\":\"Bed\",\"purchaseValue\":1}")
                .andExpect(status().isInternalServerError()).andExpect(jsonPath("$.message").value(SAVE_FAILURE))
                .andExpect(jsonPath("$.status").value(500)).andExpect(jsonPath("$.fieldErrors").isEmpty())
                .andExpect(header().string("Cache-Control", "no-store")).andReturn();
        assertNull(failed.getResponse().getHeader("Location"));
        assertFalse(failed.getResponse().getContentAsString().contains("uc17 injected"));
        assertEquals(0, jdbc.queryForObject("select count(*) from assets", Integer.class));
        assertEquals(0, jdbc.queryForObject("select count(*) from asset_condition_records", Integer.class));
        removeFaults();
        create(cookie, "Retry", 1);
    }

    @ParameterizedTest @CsvSource({
            "assets, UPDATE, false", "asset_condition_records, INSERT, false",
            "assets, UPDATE, true", "asset_condition_records, INSERT, true"
    })
    void failedInspectionFlushOrCommitPreservesAssetAndAllOldHistory(String table, String operation, boolean deferred) throws Exception {
        var cookie = login(account(AccountRole.HOST, "owner"));
        UUID id = create(cookie, "Bed", 1);
        var before = jdbc.queryForMap("select * from assets where id=?", id);
        var history = jdbc.queryForList("select * from asset_condition_records where asset_id=?", id);
        failWrites(table, operation, deferred);
        write(post(BASE + "/" + id + "/condition-records"), cookie, "{\"condition\":\"DAMAGED\"}")
                .andExpect(status().isInternalServerError()).andExpect(jsonPath("$.message").value(SAVE_FAILURE))
                .andExpect(header().string("Cache-Control", "no-store"));
        assertEquals(before, jdbc.queryForMap("select * from assets where id=?", id));
        assertEquals(history, jdbc.queryForList("select * from asset_condition_records where asset_id=?", id));
        removeFaults();
        write(post(BASE + "/" + id + "/condition-records"), cookie, "{\"condition\":\"DAMAGED\"}")
                .andExpect(status().isCreated());
    }

    @ParameterizedTest @org.junit.jupiter.params.provider.ValueSource(booleans = {false, true})
    void failedInformationUpdateNeverReturnsSuccessOrChangesData(boolean deferred) throws Exception {
        var cookie = login(account(AccountRole.HOST, "owner"));
        UUID id = create(cookie, "Bed", 1);
        var before = jdbc.queryForMap("select * from assets where id=?", id);
        failWrites("assets", "UPDATE", deferred);
        write(put(BASE + "/" + id), cookie, "{\"name\":\"Changed\",\"purchaseValue\":2}")
                .andExpect(status().isInternalServerError()).andExpect(jsonPath("$.message").value(SAVE_FAILURE));
        assertEquals(before, jdbc.queryForMap("select * from assets where id=?", id));
        assertEquals(1, recordCount(id));
    }

    @RepeatedTest(3) void competingInspectionsPreserveBothRecords() throws Exception {
        var cookie = login(account(AccountRole.HOST, "owner"));
        UUID id = create(cookie, "Bed", 1);
        var results = race(
                () -> write(post(BASE + "/" + id + "/condition-records"), cookie, "{\"condition\":\"DAMAGED\"}").andReturn().getResponse().getStatus(),
                () -> write(post(BASE + "/" + id + "/condition-records"), cookie, "{\"condition\":\"REPAIRING\"}").andReturn().getResponse().getStatus());
        assertEquals(List.of(201, 201), results);
        assertEquals(3, recordCount(id));
        assertEquals(Set.of("GOOD", "DAMAGED", "REPAIRING"), new HashSet<>(
                jdbc.queryForList("select condition from asset_condition_records where asset_id=?", String.class, id)));
        assertTrue(Set.of("DAMAGED", "REPAIRING").contains(jdbc.queryForObject("select condition from assets where id=?", String.class, id)));
    }

    @RepeatedTest(3) void informationUpdatesCannotOverwriteConcurrentConditionChanges() throws Exception {
        var cookie = login(account(AccountRole.HOST, "owner"));
        UUID id = create(cookie, "Bed", 1);
        assertEquals(List.of(200, 201), race(
                () -> write(put(BASE + "/" + id), cookie, "{\"name\":\"New bed\",\"purchaseValue\":2,\"note\":\"general\"}").andReturn().getResponse().getStatus(),
                () -> write(post(BASE + "/" + id + "/condition-records"), cookie, "{\"condition\":\"DAMAGED\",\"note\":\"inspection\"}").andReturn().getResponse().getStatus()));
        var result = jdbc.queryForMap("select name, condition, note from assets where id=?", id);
        assertEquals(Map.of("name", "New bed", "condition", "DAMAGED", "note", "general"), result);
        assertEquals(2, recordCount(id));
    }

    @Test void conditionWritesWaitForTheAssetLockAndUseStateAfterThePreviousCommit() throws Exception {
        var cookie = login(account(AccountRole.HOST, "owner"));
        UUID id = create(cookie, "Bed", 1);
        var locked = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        var started = new CountDownLatch(1);
        try (var pool = Executors.newFixedThreadPool(2)) {
            var holder = pool.submit(() -> new TransactionTemplate(transactions).executeWithoutResult(_ -> {
                jdbc.queryForObject("select id from assets where id=? for update", UUID.class, id);
                locked.countDown();
                try { assertTrue(release.await(10, TimeUnit.SECONDS)); }
                catch (InterruptedException e) { Thread.currentThread().interrupt(); throw new IllegalStateException(e); }
            }));
            assertTrue(locked.await(10, TimeUnit.SECONDS));
            var writer = pool.submit(() -> {
                started.countDown();
                return write(post(BASE + "/" + id + "/condition-records"), cookie, "{\"condition\":\"REPAIRING\"}")
                        .andReturn().getResponse().getStatus();
            });
            try {
                assertTrue(started.await(10, TimeUnit.SECONDS));
                assertThrows(TimeoutException.class, () -> writer.get(300, TimeUnit.MILLISECONDS));
            } finally { release.countDown(); }
            holder.get(15, TimeUnit.SECONDS);
            assertEquals(201, writer.get(15, TimeUnit.SECONDS));
        }
        assertEquals("REPAIRING", jdbc.queryForObject("select condition from assets where id=?", String.class, id));
        assertEquals(2, recordCount(id));
    }

    private void failWrites(String table, String operation, boolean deferred) {
        jdbc.execute("CREATE FUNCTION uc17_test_failure() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN RAISE EXCEPTION 'uc17 injected failure' USING ERRCODE = '23514'; END; $$");
        String trigger = deferred ? "CREATE CONSTRAINT TRIGGER uc17_test_failure AFTER " : "CREATE TRIGGER uc17_test_failure BEFORE ";
        jdbc.execute(trigger + operation + " ON " + table + (deferred ? " DEFERRABLE INITIALLY DEFERRED" : "")
                + " FOR EACH ROW EXECUTE FUNCTION uc17_test_failure()");
    }

    private <T> List<T> race(Callable<T> first, Callable<T> second) throws Exception {
        var ready = new CountDownLatch(2);
        var start = new CountDownLatch(1);
        java.util.function.Function<Callable<T>, Callable<T>> contender = action -> () -> {
            ready.countDown();
            assertTrue(start.await(10, TimeUnit.SECONDS));
            return action.call();
        };
        try (var pool = Executors.newFixedThreadPool(2)) {
            var a = pool.submit(contender.apply(first));
            var b = pool.submit(contender.apply(second));
            assertTrue(ready.await(10, TimeUnit.SECONDS));
            start.countDown();
            return List.of(a.get(30, TimeUnit.SECONDS), b.get(30, TimeUnit.SECONDS));
        }
    }
}
