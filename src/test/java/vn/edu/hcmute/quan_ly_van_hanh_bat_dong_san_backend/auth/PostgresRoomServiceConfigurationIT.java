package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.auth;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.*;
import javax.sql.DataSource;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.RoomServiceMessages.*;

@SpringBootTest(properties = {"spring.flyway.enabled=true", "spring.jpa.hibernate.ddl-auto=validate",
        "spring.datasource.driver-class-name=org.postgresql.Driver", "uc36.postgres-tests=true"})
class PostgresRoomServiceConfigurationIT extends RoomServiceConfigurationApiTest {
    @Autowired DataSource source;
    @Autowired vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.CatalogServiceRepository catalogRepository;
    @DynamicPropertySource static void database(DynamicPropertyRegistry registry) { PostgresAuthIT.database(registry); }
    @AfterAll static void stopContainer() { PostgresAuthIT.stopContainer(); }
    @BeforeEach void clearBefore() { clearFaults(); }
    @AfterEach void clearFaults() {
        for (String table : List.of("service_price_revisions", "room_service_configs")) jdbc.execute("DROP TRIGGER IF EXISTS uc36_test_failure ON " + table);
        jdbc.execute("DROP FUNCTION IF EXISTS uc36_test_failure()");
    }
    @Test void migrationAndMappingsValidateIncludingSourceConstraint() throws Exception {
        assertEquals("16", jdbc.queryForObject("select version from flyway_schema_history where success order by installed_rank desc limit 1", String.class));
        var f = fixture(false); add(f).andExpect(status().isCreated());
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update("update room_service_configs set application_source=null"));
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update("update room_service_configs set application_source='UNKNOWN'"));
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update("""
                insert into room_service_configs(id,room_id,service_id,applied_at,default_quantity,initialized_at,created_at,updated_at,application_source)
                select ?,room_id,service_id,applied_at,default_quantity,initialized_at,created_at,updated_at,application_source from room_service_configs
                """, UUID.randomUUID()));
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update("""
                insert into service_price_revisions(id,room_service_config_id,effective_from,unit_price,prorate,enabled)
                select ?,room_service_config_id,effective_from,0,null,true from service_price_revisions where room_service_config_id is not null
                """, UUID.randomUUID()));
    }
    @Test void concurrentAddsProduceOneConfigurationAndOneInitialHistory() throws Exception {
        var f = fixture(false); String v = candidateVersion(f);
        assertEquals(List.of(201,409), race(() -> addWith(f, v).andReturn().getResponse().getStatus(),
                () -> addWith(f, v).andReturn().getResponse().getStatus()));
        assertEquals(1, roomConfigs.count()); assertEquals(2, revisionTotal());
    }
    @ParameterizedTest @ValueSource(booleans = {false, true})
    void concurrentStateAndPriceOrTwoPricesCannotOverwriteEachOther(boolean statusChange) throws Exception {
        var f = fixture(false); add(f).andExpect(status().isCreated()); String v = version(f);
        clock.advance(Duration.ofSeconds(1));
        assertEquals(List.of(200,409), race(() -> priceWith(f, v, 200).andReturn().getResponse().getStatus(),
                () -> statusChange ? write(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch(base(f.room()) + "/" + f.service() + "/status"),
                        f.cookie(), json.writeValueAsString(Map.of("enabled", false, "version", v))).andReturn().getResponse().getStatus()
                        : priceWith(f, v, 300).andReturn().getResponse().getStatus()));
        assertEquals(3, revisionTotal());
    }
    @Test void catalogWriteInFlightMakesAnAlreadyReadRoomVersionStale() throws Exception {
        var f = fixture(false); add(f).andExpect(status().isCreated()); String v = version(f);
        clock.advance(Duration.ofSeconds(1));
        var locked = new CountDownLatch(1); var release = new CountDownLatch(1);
        try (var pool = Executors.newFixedThreadPool(2)) {
            var upper = pool.submit(() -> new org.springframework.transaction.support.TransactionTemplate(transactions).executeWithoutResult(tx -> {
                var hostId = hosts.findByAccountId(f.actor().getId()).orElseThrow().getId();
                var owner = catalogRepository.lockByIdAndHostId(f.service(), hostId).orElseThrow();
                owner.updateInfo("Changed while editing room", owner.getUnit()); owner.changedAt(clock.instant());
                locked.countDown();
                try { if (!release.await(10, TimeUnit.SECONDS)) throw new IllegalStateException("test gate timed out"); }
                catch (InterruptedException e) { Thread.currentThread().interrupt(); throw new IllegalStateException(e); }
            }));
            assertTrue(locked.await(10, TimeUnit.SECONDS));
            var pending = pool.submit(() -> priceWith(f, v, 200).andReturn().getResponse().getStatus());
            release.countDown(); upper.get(15, TimeUnit.SECONDS);
            assertEquals(409, pending.get(15, TimeUnit.SECONDS));
        } finally { release.countDown(); }
        list(f).andExpect(jsonPath("$.data.services[0].unitPrice").value(100));
        assertEquals(2, revisionTotal());
    }
    @ParameterizedTest @ValueSource(booleans = {false, true})
    void failedInitialConfigurationAndRevisionLeaveNothingPartial(boolean deferred) throws Exception {
        for (String table : List.of("room_service_configs", "service_price_revisions")) {
            var f = fixture(false); String v = candidateVersion(f); long before = revisionTotal();
            fail(table, "INSERT", deferred);
            addWith(f, v).andExpect(status().isInternalServerError()).andExpect(jsonPath("$.message").value(SAVE_FAILURE));
            assertEquals(0, roomConfigs.count()); assertEquals(before, revisionTotal());
            clearFaults(); clean();
        }
    }
    @ParameterizedTest @ValueSource(booleans = {false, true})
    void failedRevisionOrConfigurationUpdateRestoresClosedIntervalAndPrice(boolean deferred) throws Exception {
        for (String table : List.of("service_price_revisions", "room_service_configs")) {
            var f = fixture(false); add(f).andExpect(status().isCreated()); String v = version(f);
            var before = jdbc.queryForList("select * from service_price_revisions order by id");
            var configBefore = jdbc.queryForMap("select * from room_service_configs");
            clock.advance(Duration.ofSeconds(1)); fail(table, table.equals("room_service_configs") ? "UPDATE" : "INSERT", deferred);
            priceWith(f, v, 200).andExpect(status().isInternalServerError()).andExpect(jsonPath("$.message").value(SAVE_FAILURE));
            assertEquals(before, jdbc.queryForList("select * from service_price_revisions order by id"));
            assertEquals(configBefore, jdbc.queryForMap("select * from room_service_configs"));
            clearFaults(); clean();
        }
    }
    @Test void successfulSaveRemainsCommittedWhenLaterGetFails() throws Exception {
        var f = fixture(false); add(f).andExpect(status().isCreated()); clock.advance(Duration.ofSeconds(1));
        price(f, 200).andExpect(status().isOk()); long total = revisionTotal();
        jdbc.execute("ALTER TABLE service_price_revisions RENAME TO uc36_saved_revisions");
        try {
            list(f).andExpect(status().isInternalServerError()).andExpect(jsonPath("$.message").value(GET_FAILURE))
                    .andExpect(jsonPath("$.data").doesNotExist());
            assertEquals(total, jdbc.queryForObject("select count(*) from uc36_saved_revisions", Long.class));
        } finally { jdbc.execute("ALTER TABLE uc36_saved_revisions RENAME TO service_price_revisions"); }
        list(f).andExpect(status().isOk()).andExpect(jsonPath("$.data.services[0].unitPrice").value(200));
        assertEquals(total, revisionTotal());
    }
    @Test void upgradeProvesLegacyOriginAndPreservesPriceHistory() throws Exception {
        var f = fixture(true);
        // Today's default flag and today's overridden price cannot determine origin.
        attach(f, false); clock.advance(Duration.ofSeconds(1)); price(f, 0).andExpect(status().isOk());
        String schema = "uc36_upgrade_" + UUID.randomUUID().toString().replace("-", "");
        jdbc.execute("create schema " + schema);
        try {
            var old = Flyway.configure().dataSource(source).schemas(schema).defaultSchema(schema).target("14").load(); old.migrate();
            // Copy a real UC20 fixture with all FK prerequisites into the pre-UC36 schema.
            for (var table : List.of("accounts", "hosts", "areas", "buildings", "floors", "rooms", "catalog_services", "building_service_configs"))
                jdbc.execute("insert into " + schema + "." + table + " select * from public." + table);
            jdbc.execute("insert into " + schema + ".room_service_configs(id,room_id,service_id,applied_at,default_quantity,initialized_at,created_at,updated_at) select id,room_id,service_id,applied_at,default_quantity,initialized_at,created_at,updated_at from public.room_service_configs");
            jdbc.execute("insert into " + schema + ".service_price_revisions select * from public.service_price_revisions");
            var before = jdbc.queryForList("select * from " + schema + ".service_price_revisions order by id");
            var uc29Before = jdbc.queryForMap("select * from " + schema + ".flyway_schema_history where version='14'");
            assertEquals(2066763689, ((Number) uc29Before.get("checksum")).intValue());
            Flyway.configure().dataSource(source).schemas(schema).defaultSchema(schema).load().migrate();
            assertEquals(uc29Before, jdbc.queryForMap("select * from " + schema + ".flyway_schema_history where version='14'"));
            assertEquals("BUILDING_INHERITED", jdbc.queryForObject("select application_source from " + schema + ".room_service_configs", String.class));
            assertEquals(before, jdbc.queryForList("select * from " + schema + ".service_price_revisions order by id"));
        } finally { jdbc.execute("drop schema " + schema + " cascade"); }
    }
    @Test void upgradeRefusesToGuessAnUnprovenLegacySource() throws Exception {
        var f = fixture(false); clock.advance(Duration.ofSeconds(1)); add(f).andExpect(status().isCreated());
        String schema = "uc36_unknown_" + UUID.randomUUID().toString().replace("-", "");
        jdbc.execute("create schema " + schema);
        try {
            Flyway.configure().dataSource(source).schemas(schema).defaultSchema(schema).target("14").load().migrate();
            for (var table : List.of("accounts", "hosts", "areas", "buildings", "floors", "rooms", "catalog_services", "building_service_configs"))
                jdbc.execute("insert into " + schema + "." + table + " select * from public." + table);
            jdbc.execute("insert into " + schema + ".room_service_configs(id,room_id,service_id,applied_at,default_quantity,initialized_at,created_at,updated_at) select id,room_id,service_id,applied_at,default_quantity,initialized_at,created_at,updated_at from public.room_service_configs");
            jdbc.execute("insert into " + schema + ".service_price_revisions select * from public.service_price_revisions");
            assertThrows(org.flywaydb.core.api.FlywayException.class, () -> Flyway.configure().dataSource(source).schemas(schema).defaultSchema(schema).load().migrate());
            assertEquals(1, jdbc.queryForObject("select count(*) from " + schema + ".room_service_configs", Integer.class));
            assertEquals(0, jdbc.queryForObject("select count(*) from information_schema.columns where table_schema=? and table_name='room_service_configs' and column_name='application_source'", Integer.class, schema));
        } finally { jdbc.execute("drop schema " + schema + " cascade"); }
    }
    private List<Integer> race(Callable<Integer> a, Callable<Integer> b) throws Exception {
        var gate = new CountDownLatch(1);
        try (var pool = Executors.newFixedThreadPool(2)) {
            var first = pool.submit(() -> { gate.await(); return a.call(); });
            var second = pool.submit(() -> { gate.await(); return b.call(); });
            gate.countDown(); return java.util.stream.Stream.of(first.get(25, TimeUnit.SECONDS), second.get(25, TimeUnit.SECONDS)).sorted().toList();
        }
    }
    private void fail(String table, String event, boolean deferred) {
        jdbc.execute("CREATE FUNCTION uc36_test_failure() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN RAISE EXCEPTION 'uc36 injected failure' USING ERRCODE='23514'; END; $$");
        jdbc.execute("CREATE " + (deferred ? "CONSTRAINT " : "") + "TRIGGER uc36_test_failure " + (deferred ? "AFTER " : "BEFORE ")
                + event + " ON " + table + (deferred ? " DEFERRABLE INITIALLY DEFERRED" : "") + " FOR EACH ROW EXECUTE FUNCTION uc36_test_failure()");
    }
}
