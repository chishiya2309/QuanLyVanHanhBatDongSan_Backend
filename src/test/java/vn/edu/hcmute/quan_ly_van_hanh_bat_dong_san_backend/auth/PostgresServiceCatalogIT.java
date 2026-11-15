package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.auth;

import jakarta.servlet.http.Cookie;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.*;
import javax.sql.DataSource;
import java.sql.*;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.CatalogMessages.*;
import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.CatalogRoutes.BASE;

@SpringBootTest(properties = {"spring.flyway.enabled=true", "spring.jpa.hibernate.ddl-auto=validate",
        "spring.datasource.driver-class-name=org.postgresql.Driver", "uc19.postgres-tests=true"})
class PostgresServiceCatalogIT extends ServiceCatalogApiTest {
    @Autowired DataSource dataSource;
    @DynamicPropertySource static void database(DynamicPropertyRegistry registry) { PostgresAuthIT.database(registry); }
    @AfterAll static void stopContainer() { PostgresAuthIT.stopContainer(); }
    @BeforeEach void clearFaultsBefore() { clearFaults(); }
    @AfterEach void clearFaults() {
        for (var table : List.of("catalog_services", "service_price_revisions")) jdbc.execute("DROP TRIGGER IF EXISTS uc19_test_failure ON " + table);
        jdbc.execute("DROP FUNCTION IF EXISTS uc19_test_failure()");
    }

    @Test void migrationsAndJpaMappingsWorkOnPostgres() {
        assertEquals(List.of("1", "2", "3", "4", "5", "6", "7", "8", "9", "10", "11", "11.1", "12", "13", "14", "15", "16"), jdbc.queryForList(
                "select version from flyway_schema_history where success order by installed_rank", String.class));
    }

    @ParameterizedTest @ValueSource(strings = {"initialize", "price", "metadata", "status"})
    void competingMutationsFromSameVersionHaveOneWinner(String operation) throws Exception {
        var owner = host("owner");
        Cookie cookie = login(owner);
        UUID id = operation.equals("initialize") ? defaultId(owner) : create(cookie, 1000);
        clock.advance(Duration.ofSeconds(1));
        List<Integer> result = race(
                () -> update(cookie, id, "First", "u", 2000, 0).andReturn().getResponse().getStatus(),
                () -> (operation.equals("status") ? change(cookie, id, false, 0)
                        : update(cookie, id, "Second", "u", operation.equals("metadata") ? 1000 : 3000, 0))
                        .andReturn().getResponse().getStatus());
        assertEquals(List.of(200, 409), result.stream().sorted().toList());
        assertEquals(1L, jdbc.queryForObject("select version from catalog_services where id=?", Long.class, id));
        assertEquals(1, jdbc.queryForObject("select count(*) from service_price_revisions where service_id=? and effective_to is null", Integer.class, id));
    }

    @ParameterizedTest @ValueSource(booleans = {false, true})
    void priceInsertFlushAndDeferredCommitFailuresRollBackClosedRevisionAndMetadata(boolean deferred) throws Exception {
        Cookie cookie = login(host("owner"));
        UUID id = create(cookie, 1000);
        var before = jdbc.queryForMap("select * from catalog_services where id=?", id);
        clock.advance(Duration.ofSeconds(1));
        failWrites("service_price_revisions", "INSERT", deferred);
        update(cookie, id, "Changed", "u", 2000, 0).andExpect(status().isInternalServerError()).andExpect(jsonPath("$.message").value(UPDATE_FAILURE));
        assertEquals(before, jdbc.queryForMap("select * from catalog_services where id=?", id));
        assertEquals(1, revisionCount(id));
        assertNull(jdbc.queryForObject("select effective_to from service_price_revisions where service_id=?", Object.class, id));
    }

    @ParameterizedTest @ValueSource(booleans = {false, true})
    void failedCreateAndFirstPriceNeverLeavePartialState(boolean deferred) throws Exception {
        var owner = host("owner");
        Cookie cookie = login(owner);
        UUID id = defaultId(owner);
        failWrites("service_price_revisions", "INSERT", deferred);
        write(post(BASE), cookie, "{\"name\":\"New\",\"unit\":\"u\",\"method\":\"CUSTOM\",\"defaultPrice\":0}")
                .andExpect(status().isInternalServerError()).andExpect(jsonPath("$.message").value(CREATE_FAILURE));
        update(cookie, id, "Electricity", "kWh", 0, 0).andExpect(status().isInternalServerError());
        assertEquals(2, jdbc.queryForObject("select count(*) from catalog_services", Integer.class));
        assertEquals(0, revisionCount(id));
        detail(cookie, id).andExpect(status().isOk()).andExpect(jsonPath("$.data.pricingStatus").value("UNCONFIGURED"))
                .andExpect(jsonPath("$.data.active").value(false)).andExpect(jsonPath("$.data.version").value(0));
    }

    @ParameterizedTest @ValueSource(booleans = {false, true})
    void failedStatusAndMetadataWritesRollBackVersionAndState(boolean deferred) throws Exception {
        Cookie cookie = login(host("owner"));
        UUID id = create(cookie, 1000);
        var before = jdbc.queryForMap("select * from catalog_services where id=?", id);
        failWrites("catalog_services", "UPDATE", deferred);
        change(cookie, id, false, 0).andExpect(status().isInternalServerError()).andExpect(jsonPath("$.message").value(STATUS_FAILURE));
        update(cookie, id, "Changed", "unit", 1000, 0).andExpect(status().isInternalServerError()).andExpect(jsonPath("$.message").value(UPDATE_FAILURE));
        assertEquals(before, jdbc.queryForMap("select * from catalog_services where id=?", id));
        assertEquals(1, revisionCount(id));
    }

    @ParameterizedTest @ValueSource(booleans = {false, true})
    void failedProvisioningRollsBackAccountAndHost(boolean deferred) {
        failWrites("catalog_services", "INSERT", deferred);
        assertThrows(RuntimeException.class, () -> host("failed"));
        assertEquals(0, accounts.count());
        assertEquals(0, hosts.count());
        assertEquals(0, jdbc.queryForObject("select count(*) from catalog_services", Integer.class));
    }

    @Test void postgresRejectsOverlapEmptyIntervalsDuplicateDefaultsAndHistoryDeletion() throws Exception {
        var owner = host("owner");
        Cookie cookie = login(owner);
        UUID id = create(cookie, 1000);
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update("""
                insert into service_price_revisions(id,service_id,effective_from,unit_price,prorate,enabled)
                values(?,?,?,1,false,true)
                """, UUID.randomUUID(), id, Timestamp.from(clock.instant())));
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update("""
                insert into service_price_revisions(id,service_id,effective_from,effective_to,unit_price,prorate,enabled)
                values(?,?,?,?,1,false,true)
                """, UUID.randomUUID(), id, Timestamp.from(clock.instant()), Timestamp.from(clock.instant())));
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update("""
                insert into catalog_services(id,host_id,system_code,name,unit,method,active,pricing_status,created_at,updated_at)
                select ?,host_id,system_code,name,unit,method,active,pricing_status,created_at,updated_at from catalog_services where id=?
                """, UUID.randomUUID(), defaultId(owner)));
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update("delete from catalog_services where id=?", id));
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update("delete from hosts where account_id=?", owner.getId()));
    }

    @Test void corruptGapIsRejectedRatherThanFilledWithCurrentPrice() throws Exception {
        var owner = host("owner");
        Cookie cookie = login(owner);
        UUID id = create(cookie, 1);
        clock.advance(Duration.ofSeconds(2));
        update(cookie, id, "Internet", "tháng", 2, 0).andExpect(status().isOk());
        jdbc.update("update service_price_revisions set effective_to=effective_to-interval '1 second' where service_id=? and effective_to is not null", id);
        detail(cookie, id).andExpect(status().isInternalServerError());
        update(cookie, id, "New", "u", 2, 1).andExpect(status().isConflict());
        identify(owner);
        assertThrows(vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.CatalogFailure.class,
                () -> catalog.resolveRateAt(id, clock.instant()));
    }

    @Test void upgradeBackfillsExistingHostsWithoutInventingPricesAndIsRepeatable() throws Exception {
        String schema = "uc19_upgrade_" + UUID.randomUUID().toString().replace("-", "");
        jdbc.execute("create schema " + schema);
        try {
            Flyway.configure().dataSource(dataSource).schemas(schema).defaultSchema(schema).target("8").load().migrate();
            UUID account = UUID.randomUUID(), host = UUID.randomUUID();
            try (var connection = dataSource.getConnection(); var statement = connection.createStatement()) {
                statement.execute("set search_path to " + schema + ", public");
                try (var insert = connection.prepareStatement("insert into accounts(id,login_name,login_name_norm,password_hash,role,status,created_at) values(?,?,?,'hash','HOST','ACTIVE',now())")) {
                    insert.setObject(1, account); insert.setString(2, "legacy@example.test"); insert.setString(3, "legacy@example.test"); insert.executeUpdate();
                }
                try (var insert = connection.prepareStatement("insert into hosts(id,account_id,business_name,business_phone,business_email) values(?,?,'Legacy','+84999999999','legacy@example.test')")) {
                    insert.setObject(1, host); insert.setObject(2, account); insert.executeUpdate();
                }
            }
            var flyway = Flyway.configure().dataSource(dataSource).schemas(schema).defaultSchema(schema).load();
            flyway.migrate();
            assertEquals(2, jdbc.queryForObject("select count(*) from " + schema + ".catalog_services where pricing_status='UNCONFIGURED' and not active", Integer.class));
            assertEquals(0, jdbc.queryForObject("select count(*) from " + schema + ".service_price_revisions", Integer.class));
            assertEquals("Legacy", jdbc.queryForObject("select business_name from " + schema + ".hosts", String.class));
            flyway.migrate();
            assertEquals(2, jdbc.queryForObject("select count(*) from " + schema + ".catalog_services", Integer.class));
        } finally { jdbc.execute("drop schema " + schema + " cascade"); }
    }

    private void failWrites(String table, String event, boolean deferred) {
        jdbc.execute("CREATE FUNCTION uc19_test_failure() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN RAISE EXCEPTION 'uc19 injected failure' USING ERRCODE='23514'; END; $$");
        jdbc.execute("CREATE " + (deferred ? "CONSTRAINT " : "") + "TRIGGER uc19_test_failure "
                + (deferred ? "AFTER " : "BEFORE ") + event + " ON " + table
                + (deferred ? " DEFERRABLE INITIALLY DEFERRED" : "") + " FOR EACH ROW EXECUTE FUNCTION uc19_test_failure()");
    }
    private List<Integer> race(Callable<Integer> first, Callable<Integer> second) throws Exception {
        try (var pool = Executors.newFixedThreadPool(2)) {
            var gate = new CountDownLatch(1);
            var one = pool.submit(() -> { gate.await(); return first.call(); });
            var two = pool.submit(() -> { gate.await(); return second.call(); });
            gate.countDown();
            return List.of(one.get(30, TimeUnit.SECONDS), two.get(30, TimeUnit.SECONDS));
        }
    }
}
