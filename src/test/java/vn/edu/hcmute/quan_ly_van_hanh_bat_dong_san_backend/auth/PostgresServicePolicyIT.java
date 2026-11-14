package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.auth;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.*;
import org.springframework.transaction.support.TransactionTemplate;
import javax.sql.DataSource;
import java.sql.Timestamp;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.PolicyMessages.*;

@SpringBootTest(properties = {"spring.flyway.enabled=true", "spring.jpa.hibernate.ddl-auto=validate",
        "spring.datasource.driver-class-name=org.postgresql.Driver", "uc20.postgres-tests=true"})
class PostgresServicePolicyIT extends ServicePolicyApiTest {
    @Autowired DataSource source;
    @DynamicPropertySource static void database(DynamicPropertyRegistry registry) { PostgresAuthIT.database(registry); }
    @AfterAll static void stopContainer() { PostgresAuthIT.stopContainer(); }
    @BeforeEach void clearBefore() { clearFaults(); }
    @AfterEach void clearFaults() {
        for (var table : List.of("catalog_services", "service_price_revisions", "building_service_configs", "room_service_configs"))
            jdbc.execute("DROP TRIGGER IF EXISTS uc20_test_failure ON " + table);
        jdbc.execute("DROP FUNCTION IF EXISTS uc20_test_failure()");
    }
    @Test void mappingsAndMigrationsValidateOnRealPostgres() {
        assertEquals(List.of("1","2","3","4","5","6","7","8","9","10","11","11.1","12","13","14","15","16"),
                jdbc.queryForList("select version from flyway_schema_history where success order by installed_rank", String.class));
    }
    @ParameterizedTest @ValueSource(strings = {"create", "terms", "default", "catalog"})
    void concurrentPoliciesAndUc19ShareOneVersion(String mode) throws Exception {
        var actor = host("owner"); var cookie = login(actor); var id = create(cookie, 100); var b = building(actor, "A");
        long version = 0;
        if (mode.equals("default")) { attach(cookie, id, b, 0, false); version = 1; }
        clock.advance(Duration.ofSeconds(1));
        final long expected = version;
        Map<String, ?> first = mode.equals("create") || mode.equals("default")
                ? Map.of("version", expected, "buildings", List.of(selection(b, true)))
                : Map.of("version", expected, "defaultPrice", 200, "prorate", true);
        Map<String, ?> second = mode.equals("create") || mode.equals("default")
                ? Map.of("version", expected, "buildings", List.of(selection(b, true)))
                : Map.of("version", expected, "defaultPrice", 300, "prorate", false);
        var result = race(() -> patchPolicy(cookie, id, first).andReturn().getResponse().getStatus(),
                () -> mode.equals("catalog") ? update(cookie, id, "Edited", "u", 300, expected).andReturn().getResponse().getStatus()
                        : patchPolicy(cookie, id, second).andReturn().getResponse().getStatus());
        assertEquals(List.of(200,409), result.stream().sorted().toList());
        assertEquals(expected + 1, jdbc.queryForObject("select version from catalog_services where id=?", Long.class, id));
        assertTrue(configCount() <= 1);
    }
    @ParameterizedTest @ValueSource(booleans = {false, true})
    void failedCombinedSaveRollsBackMethodClosedPriceAndAllBuildings(boolean deferred) throws Exception {
        var actor = host("owner"); var cookie = login(actor); var id = create(cookie, 100);
        var a = building(actor, "A"); var b = building(actor, "B");
        var before = jdbc.queryForMap("select * from catalog_services where id=?", id);
        clock.advance(Duration.ofSeconds(1));
        fail("building_service_configs", "INSERT", deferred);
        patchPolicy(cookie, id, Map.of("version", 0, "method", "QUANTITY", "defaultPrice", 200,
                "buildings", List.of(selection(a, true), selection(b, false))))
                .andExpect(status().isInternalServerError()).andExpect(jsonPath("$.message").value(SAVE_FAILURE));
        assertEquals(before, jdbc.queryForMap("select * from catalog_services where id=?", id));
        assertEquals(1, revisionCount(id)); assertEquals(0, configCount());
        assertNull(jdbc.queryForObject("select effective_to from service_price_revisions where service_id=?", Object.class, id));
    }
    @ParameterizedTest @ValueSource(booleans = {false, true})
    void failedRevisionWriteRestoresPreviousTermsAndVersion(boolean deferred) throws Exception {
        var actor = host("owner"); var cookie = login(actor); var id = create(cookie, 100);
        var before = jdbc.queryForMap("select * from catalog_services where id=?", id);
        clock.advance(Duration.ofSeconds(1)); fail("service_price_revisions", "INSERT", deferred);
        patchPolicy(cookie, id, Map.of("version", 0, "defaultPrice", 200, "prorate", true))
                .andExpect(status().isInternalServerError()).andExpect(jsonPath("$.message").value(SAVE_FAILURE));
        assertEquals(before, jdbc.queryForMap("select * from catalog_services where id=?", id));
        assertEquals(1, revisionCount(id));
    }
    @ParameterizedTest @ValueSource(booleans = {false, true})
    void failedAutomaticApplicationRollsBackNewRoomAndEveryAppliedService(boolean deferred) throws Exception {
        var actor = host("owner"); var cookie = login(actor); var b = building(actor, "A");
        var first = create(cookie, 100); var second = create(cookie, 200);
        attach(cookie, first, b, 0, true); attach(cookie, second, b, 0, true);
        fail("room_service_configs", "INSERT", deferred);
        createRoom(cookie, b, "101").andExpect(status().isInternalServerError());
        assertEquals(0, jdbc.queryForObject("select count(*) from rooms", Integer.class));
        assertEquals(0, jdbc.queryForObject("select count(*) from room_service_configs", Integer.class));
        assertEquals(0, jdbc.queryForObject("select count(*) from service_price_revisions where room_service_config_id is not null", Integer.class));
    }
    @ParameterizedTest @ValueSource(booleans = {false, true})
    void defaultChangeAndRoomCreationHaveASerialOutcome(boolean enabledInitially) throws Exception {
        var actor = host("owner"); var cookie = login(actor); var b = building(actor, "A"); var id = create(cookie, 100);
        attach(cookie, id, b, 0, enabledInitially);
        var result = race(() -> patchPolicy(cookie, id, Map.of("version", 1, "buildings", List.of(selection(b, !enabledInitially))))
                        .andReturn().getResponse().getStatus(),
                () -> createRoom(cookie, b, "101").andReturn().getResponse().getStatus());
        assertEquals(List.of(200,201), result.stream().sorted().toList());
        assertEquals(1, jdbc.queryForObject("select count(*) from rooms", Integer.class));
        assertTrue(jdbc.queryForObject("select count(*) from room_service_configs", Integer.class) <= 1);
        var next = newRoom(cookie, b, "102");
        assertEquals(enabledInitially ? 0 : 1, jdbc.queryForObject("select count(*) from room_service_configs where room_id=?", Integer.class, next));
    }
    @Test void committedUsageCannotRaceThroughMethodChangeAndFailedUsageUnlocksNothing() throws Exception {
        var actor = host("owner"); var cookie = login(actor); var id = create(cookie, 100);
        identify(actor);
        assertThrows(IllegalStateException.class, () -> new TransactionTemplate(transactions).executeWithoutResult(s -> {
            usage.markUsed(id); throw new IllegalStateException("simulated usage insert failure");
        }));
        assertNull(jdbc.queryForObject("select method_locked_at from catalog_services where id=?", Object.class, id));
        var locked = new CountDownLatch(1); var release = new CountDownLatch(1);
        try (var pool = Executors.newFixedThreadPool(2)) {
            var writer = pool.submit(() -> new TransactionTemplate(transactions).executeWithoutResult(s -> {
                identify(actor); usage.markUsed(id); locked.countDown();
                try { if (!release.await(10, TimeUnit.SECONDS)) throw new IllegalStateException("test gate timed out"); }
                catch (InterruptedException e) { Thread.currentThread().interrupt(); throw new IllegalStateException(e); }
            }));
            assertTrue(locked.await(10, TimeUnit.SECONDS));
            var change = pool.submit(() -> patchPolicy(cookie, id, Map.of("version", 0, "method", "METERED")).andReturn().getResponse().getStatus());
            release.countDown(); writer.get(15, TimeUnit.SECONDS);
            assertEquals(409, change.get(15, TimeUnit.SECONDS));
        }
        assertEquals("FIXED", jdbc.queryForObject("select method from catalog_services where id=?", String.class, id));
        assertNotNull(jdbc.queryForObject("select method_locked_at from catalog_services where id=?", Object.class, id));
    }
    @Test void postgresEnforcesOwnerXorNullTermsAndIndependentOwnerNamespaces() throws Exception {
        var actor = host("owner"); var cookie = login(actor); var b = building(actor, "A"); var id = create(cookie, 100);
        attach(cookie, id, b, 0, true); var room = newRoom(cookie, b, "101");
        UUID buildingConfig = jdbc.queryForObject("select id from building_service_configs", UUID.class);
        UUID roomConfig = roomConfig(room, id);
        assertThrows(DataIntegrityViolationException.class, () -> insertRevision(id, null, null));
        assertThrows(DataIntegrityViolationException.class, () -> insertRevision(id, buildingConfig, null));
        assertThrows(DataIntegrityViolationException.class, () -> insertRevision(null, null, null));
        assertThrows(DataIntegrityViolationException.class, () -> insertRevision(null, buildingConfig, null));
        assertThrows(DataIntegrityViolationException.class, () -> insertRevision(null, null, roomConfig));
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update("""
                insert into room_service_configs(id,room_id,service_id,applied_at,default_quantity,initialized_at,created_at,updated_at)
                select ?,room_id,service_id,applied_at,default_quantity,initialized_at,created_at,updated_at from room_service_configs where id=?
                """, UUID.randomUUID(), roomConfig));
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update("update room_service_configs set default_quantity=-1 where id=?", roomConfig));
        // A lower owner can have the same UUID as a different owner type without sharing its timeline.
        jdbc.update("delete from service_price_revisions where room_service_config_id=?", roomConfig);
        jdbc.update("update room_service_configs set id=? where id=?", buildingConfig, roomConfig);
        insertRevision(null, null, buildingConfig);
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update("delete from building_service_configs where id=?", buildingConfig));
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update("""
                insert into building_service_configs(id,building_id,service_id,default_for_new_room,initialized_at,created_at,updated_at)
                select ?,building_id,service_id,default_for_new_room,initialized_at,created_at,updated_at from building_service_configs where id=?
                """, UUID.randomUUID(), buildingConfig));
    }
    @Test void migrationFromV9PreservesCatalogHistoryAndCreatesNoApplications() throws Exception {
        String schema = "uc20_upgrade_" + UUID.randomUUID().toString().replace("-", "");
        jdbc.execute("create schema " + schema);
        try {
            Flyway.configure().dataSource(source).schemas(schema).defaultSchema(schema).target("9").load().migrate();
            try (var c = source.getConnection(); var s = c.createStatement()) {
                s.execute("set search_path to " + schema + ",public");
                s.execute("insert into accounts(id,login_name,login_name_norm,password_hash,role,status,created_at) values('11111111-1111-4111-8111-111111111111','old@example.test','old@example.test','hash','HOST','ACTIVE',now())");
                s.execute("insert into hosts(id,account_id,business_name,business_phone,business_email) values('22222222-2222-4222-8222-222222222222','11111111-1111-4111-8111-111111111111','Old','+84988888888','old@example.test')");
                s.execute("""
                        insert into catalog_services(id,host_id,name,unit,method,active,pricing_status,price_initialized_at,created_at,updated_at)
                        values('33333333-3333-4333-8333-333333333333','22222222-2222-4222-8222-222222222222','Old service','u','FIXED',true,'CONFIGURED','2026-01-01T00:00:00Z','2026-01-01T00:00:00Z','2026-01-01T00:00:00Z')
                        """);
                s.execute("""
                        insert into service_price_revisions(id,service_id,effective_from,unit_price,prorate,enabled)
                        values('44444444-4444-4444-8444-444444444444','33333333-3333-4333-8333-333333333333','2026-01-01T00:00:00Z',0,true,true)
                        """);
            }
            var before = jdbc.queryForMap("select id,service_id,effective_from,effective_to,unit_price,prorate,enabled from " + schema + ".service_price_revisions");
            var flyway = Flyway.configure().dataSource(source).schemas(schema).defaultSchema(schema).load();
            flyway.migrate(); flyway.migrate();
            assertEquals(before, jdbc.queryForMap("select id,service_id,effective_from,effective_to,unit_price,prorate,enabled from " + schema + ".service_price_revisions"));
            assertEquals(0, jdbc.queryForObject("select count(*) from " + schema + ".building_service_configs", Integer.class));
            assertEquals(0, jdbc.queryForObject("select count(*) from " + schema + ".room_service_configs", Integer.class));
        } finally { jdbc.execute("drop schema " + schema + " cascade"); }
    }
    private void insertRevision(UUID catalog, UUID building, UUID room) {
        jdbc.update("insert into service_price_revisions(id,service_id,building_service_config_id,room_service_config_id,effective_from,unit_price,prorate,enabled) values(?,?,?,?,?,null,null,true)",
                UUID.randomUUID(), catalog, building, room, Timestamp.from(clock.instant()));
    }
    private void fail(String table, String event, boolean deferred) {
        jdbc.execute("CREATE FUNCTION uc20_test_failure() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN RAISE EXCEPTION 'uc20 injected failure' USING ERRCODE='23514'; END; $$");
        jdbc.execute("CREATE " + (deferred ? "CONSTRAINT " : "") + "TRIGGER uc20_test_failure " + (deferred ? "AFTER " : "BEFORE ")
                + event + " ON " + table + (deferred ? " DEFERRABLE INITIALLY DEFERRED" : "") + " FOR EACH ROW EXECUTE FUNCTION uc20_test_failure()");
    }
    private List<Integer> race(Callable<Integer> one, Callable<Integer> two) throws Exception {
        try (var pool = Executors.newFixedThreadPool(2)) {
            var gate = new CountDownLatch(1);
            var first = pool.submit(() -> { gate.await(); return one.call(); });
            var second = pool.submit(() -> { gate.await(); return two.call(); });
            gate.countDown(); return List.of(first.get(30, TimeUnit.SECONDS), second.get(30, TimeUnit.SECONDS));
        }
    }
}
