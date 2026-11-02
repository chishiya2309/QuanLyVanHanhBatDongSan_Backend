package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.auth;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AccountRole;
import javax.sql.DataSource;
import java.sql.Timestamp;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AssetMessages.*;
import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AssetRoutes.BASE;

@SpringBootTest(properties = {"spring.flyway.enabled=true", "spring.jpa.hibernate.ddl-auto=validate",
        "spring.datasource.driver-class-name=org.postgresql.Driver", "uc18.postgres-tests=true"})
class PostgresAssetPlacementIT extends AssetPlacementApiTest {
    @Autowired PlatformTransactionManager transactions;
    @Autowired DataSource dataSource;

    @DynamicPropertySource static void database(DynamicPropertyRegistry registry) { PostgresAuthIT.database(registry); }
    @AfterAll static void stopContainer() { PostgresAuthIT.stopContainer(); }

    @BeforeEach void removeFaultsBefore() { removeFaults(); }
    @AfterEach void removeFaults() {
        for (String table : List.of("asset_placements", "asset_condition_records"))
            jdbc.execute("DROP TRIGGER IF EXISTS uc18_test_failure ON " + table);
        jdbc.execute("DROP FUNCTION IF EXISTS uc18_test_failure()");
    }

    @RepeatedTest(3) void competingAssignmentsCreateExactlyOneEffectiveLocation() throws Exception {
        var owner = account(AccountRole.HOST, "owner");
        var cookie = login(owner);
        var asset = create(cookie, "Bed", 1);
        var first = room(owner, "101");
        var second = room(owner, "202");
        assertEquals(List.of(201, 409), race(
                () -> assign(cookie, asset, first).andReturn().getResponse().getStatus(),
                () -> assign(cookie, asset, second).andReturn().getResponse().getStatus()).stream().sorted().toList());
        assertEquals(1, placementCount(asset));
        assertEquals(1, recordCount(asset));
    }

    @RepeatedTest(3) void competingTransfersCannotReinterpretTheNewLocationAsTheirSource() throws Exception {
        var owner = account(AccountRole.HOST, "owner");
        var cookie = login(owner);
        var asset = create(cookie, "Bed", 1);
        var source = placementId(assign(cookie, asset, room(owner, "101")).andExpect(status().isCreated()).andReturn());
        var first = room(owner, "202");
        var second = room(owner, "303");
        clock.advance(Duration.ofSeconds(1));
        assertEquals(List.of(200, 409), race(
                () -> transfer(cookie, asset, first, source).andReturn().getResponse().getStatus(),
                () -> transfer(cookie, asset, second, source).andReturn().getResponse().getStatus()).stream().sorted().toList());
        assertEquals(2, placementCount(asset));
        assertEquals(1, jdbc.queryForObject("select count(*) from asset_placements where asset_id=? and to_at is null", Integer.class, asset));
        assertEquals(1, recordCount(asset));
    }

    @RepeatedTest(3) void inspectionAndTransferAtTheSameTimestampPreserveValidHistoricalContext() throws Exception {
        var owner = account(AccountRole.HOST, "owner");
        var cookie = login(owner);
        var asset = create(cookie, "Bed", 1);
        var source = placementId(assign(cookie, asset, room(owner, "101")).andExpect(status().isCreated()).andReturn());
        var target = room(owner, "202");
        clock.advance(Duration.ofSeconds(1));
        var results = race(
                () -> transfer(cookie, asset, target, source).andReturn().getResponse().getStatus(),
                () -> write(post(BASE + "/" + asset + "/condition-records"), cookie, "{\"condition\":\"DAMAGED\"}")
                        .andReturn().getResponse().getStatus());
        assertTrue(Set.of(200, 409).contains(results.getFirst()));
        assertEquals(201, results.getLast());
        assertEquals(2, recordCount(asset));
        assertEquals(0, jdbc.queryForObject("""
                select count(*) from asset_condition_records r join asset_placements p on p.id=r.placement_id
                where r.asset_id=? and (r.asset_id<>p.asset_id or r.recorded_at<p.from_at
                    or (p.to_at is not null and r.recorded_at>=p.to_at))
                """, Integer.class, asset));
        UUID context = jdbc.queryForObject("select placement_id from asset_condition_records where asset_id=? and condition='DAMAGED'", UUID.class, asset);
        assertEquals(results.getFirst() == 200 ? 2 : 1, placementCount(asset));
        assertEquals(results.getFirst() != 200, source.equals(context));
    }

    @ParameterizedTest @ValueSource(booleans = {false, true})
    void failedAssignmentFlushOrCommitCreatesNoPartialLocation(boolean deferred) throws Exception {
        var owner = account(AccountRole.HOST, "owner");
        var cookie = login(owner);
        var asset = create(cookie, "Bed", 1);
        var target = room(owner, "101");
        var before = jdbc.queryForMap("select * from assets where id=?", asset);
        failWrites("asset_placements", "INSERT", deferred);
        assign(cookie, asset, target).andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.message").value(ASSIGN_FAILURE)).andExpect(header().string("Cache-Control", "no-store"));
        assertEquals(0, placementCount(asset));
        assertEquals(1, recordCount(asset));
        assertEquals(before, jdbc.queryForMap("select * from assets where id=?", asset));
    }

    @ParameterizedTest @CsvSource({"UPDATE,false", "INSERT,false", "UPDATE,true", "INSERT,true"})
    void failedTransferFlushOrCommitRestoresTheEntireSource(String operation, boolean deferred) throws Exception {
        var owner = account(AccountRole.HOST, "owner");
        var cookie = login(owner);
        var asset = create(cookie, "Bed", 1);
        var source = placementId(assign(cookie, asset, room(owner, "101")).andExpect(status().isCreated()).andReturn());
        clock.advance(Duration.ofSeconds(1));
        inspect(cookie, asset, "DAMAGED");
        clock.advance(Duration.ofSeconds(1));
        var target = room(owner, "202");
        var before = jdbc.queryForList("select * from asset_placements order by id");
        var records = jdbc.queryForList("select * from asset_condition_records order by id");
        failWrites("asset_placements", operation, deferred);
        var failed = transfer(cookie, asset, target, source).andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.message").value(TRANSFER_FAILURE)).andReturn();
        assertFalse(failed.getResponse().getContentAsString().contains("injected"));
        assertEquals(before, jdbc.queryForList("select * from asset_placements order by id"));
        assertEquals(records, jdbc.queryForList("select * from asset_condition_records order by id"));
    }

    @ParameterizedTest @ValueSource(booleans = {false, true})
    void failedInspectionWithLocationRollsBackConditionAndContext(boolean deferred) throws Exception {
        var owner = account(AccountRole.HOST, "owner");
        var cookie = login(owner);
        var asset = create(cookie, "Bed", 1);
        assign(cookie, asset, room(owner, "101")).andExpect(status().isCreated());
        clock.advance(Duration.ofSeconds(1));
        failWrites("asset_condition_records", "INSERT", deferred);
        write(post(BASE + "/" + asset + "/condition-records"), cookie, "{\"condition\":\"DAMAGED\"}")
                .andExpect(status().isInternalServerError()).andExpect(jsonPath("$.message").value(SAVE_FAILURE));
        assertEquals(1, recordCount(asset));
        assertEquals("GOOD", jdbc.queryForObject("select condition from assets where id=?", String.class, asset));
        assertEquals(1, placementCount(asset));
    }

    @Test void postgresEnforcesIntervalsAssetContextAndHistoryForeignKeys() throws Exception {
        var owner = account(AccountRole.HOST, "owner");
        var cookie = login(owner);
        UUID asset = create(cookie, "Bed", 1), other = create(cookie, "Other", 1), room = room(owner, "101");
        UUID source = placementId(assign(cookie, asset, room).andExpect(status().isCreated()).andReturn());
        Timestamp at = Timestamp.from(clock.instant());
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update("""
                insert into asset_placements(id,asset_id,room_id,from_at,condition_at_start) values(?,?,?,?,'GOOD')
                """, UUID.randomUUID(), asset, room, at));
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update("""
                insert into asset_placements(id,asset_id,room_id,from_at,to_at,condition_at_start) values(?,?,?,?,?,'GOOD')
                """, UUID.randomUUID(), other, room, at, at));
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update("""
                insert into asset_condition_records(id,asset_id,condition,recorded_at,actor_account_id,placement_id)
                values(?,?,'GOOD',?,?,?)
                """, UUID.randomUUID(), other, at, owner.getId(), source));
        for (String table : List.of("rooms", "assets", "accounts")) {
            UUID id = table.equals("rooms") ? room : table.equals("assets") ? asset : owner.getId();
            assertThrows(DataIntegrityViolationException.class, () -> jdbc.update("delete from " + table + " where id=?", id));
        }
        clock.advance(Duration.ofSeconds(1));
        var next = placementId(transfer(cookie, asset, room(owner, "202"), source).andExpect(status().isOk()).andReturn());
        var end = jdbc.queryForObject("select to_at from asset_placements where id=?", Timestamp.class, source);
        // A finite historical interval also conflicts with the next interval, not just another open row.
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update("""
                insert into asset_placements(id,asset_id,room_id,from_at,to_at,condition_at_start) values(?,?,?,?,?,'GOOD')
                """, UUID.randomUUID(), asset, room, at, Timestamp.from(end.toInstant().plusSeconds(1))));
        assertNotEquals(source, next);
    }

    @Test void assignmentWaitsForAssetLockAndSamplesClockAfterItIsAcquired() throws Exception {
        var owner = account(AccountRole.HOST, "owner");
        var cookie = login(owner);
        var asset = create(cookie, "Bed", 1);
        var target = room(owner, "101");
        var locked = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        var started = new CountDownLatch(1);
        try (var pool = Executors.newFixedThreadPool(2)) {
            var holder = pool.submit(() -> new TransactionTemplate(transactions).executeWithoutResult(_ -> {
                jdbc.queryForObject("select id from assets where id=? for update", UUID.class, asset);
                locked.countDown();
                try { assertTrue(release.await(10, TimeUnit.SECONDS)); }
                catch (InterruptedException e) { Thread.currentThread().interrupt(); throw new IllegalStateException(e); }
            }));
            assertTrue(locked.await(10, TimeUnit.SECONDS));
            var writer = pool.submit(() -> {
                started.countDown();
                return assign(cookie, asset, target).andExpect(status().isCreated()).andReturn();
            });
            try {
                assertTrue(started.await(10, TimeUnit.SECONDS));
                assertThrows(TimeoutException.class, () -> writer.get(250, TimeUnit.MILLISECONDS));
                clock.advance(Duration.ofSeconds(1));
            } finally { release.countDown(); }
            holder.get(15, TimeUnit.SECONDS);
            assertEquals(clock.instant().toString(), data(writer.get(15, TimeUnit.SECONDS)).get("fromAt").asText());
        }
    }

    @Test void upgradesV5WithLegacyRoomTablesAndPreservesExistingHistoryWithoutBackfill() throws Exception {
        String schema = "uc18_upgrade_" + UUID.randomUUID().toString().replace("-", "");
        try {
            Flyway.configure().dataSource(dataSource).schemas(schema).defaultSchema(schema).target("5").load().migrate();
            try (var connection = dataSource.getConnection(); var statement = connection.createStatement()) {
                String originalSchema = connection.getSchema();
                try {
                    connection.setSchema(schema);
                    // Simulate property tables previously provisioned by Hibernate, outside Flyway history.
                    try (var legacy = new org.springframework.core.io.ClassPathResource(
                            "db/migration/V6__property_room_schema.sql").getInputStream()) {
                        statement.execute(new String(legacy.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8));
                    }
                    UUID account = UUID.randomUUID(), host = UUID.randomUUID(), asset = UUID.randomUUID();
                    statement.execute("insert into accounts values('" + account + "','legacy','legacy','hash','HOST','ACTIVE',now())");
                    statement.execute("insert into hosts(id,business_name,business_phone,business_email,account_id) values('" + host
                            + "','Legacy','+84912345678','legacy@example.test','" + account + "')");
                    statement.execute("insert into assets values('" + asset + "','" + host + "','Legacy asset',10,'GOOD',null,now(),now())");
                    statement.execute("insert into asset_condition_records values(gen_random_uuid(),'" + asset + "','GOOD',now(),'" + account + "',null)");
                    statement.execute("insert into areas values(gen_random_uuid(),'" + host + "','Legacy area',null,true,now(),null)");
                    statement.execute("insert into buildings values(gen_random_uuid(),(select id from areas),'Legacy building',null,true,now(),null)");
                    statement.execute("insert into floors values(gen_random_uuid(),(select id from buildings),'Legacy floor',1,now(),null)");
                    statement.execute("insert into rooms values(gen_random_uuid(),(select id from floors),'101','Legacy room',20,0,0,false,now(),null)");
                } finally {
                    // Hikari has no configured default schema here: restore before returning the connection.
                    connection.setSchema(originalSchema);
                }
            }
            Flyway.configure().dataSource(dataSource).schemas(schema).defaultSchema(schema).load().migrate();
            assertEquals(1, jdbc.queryForObject("select count(*) from " + schema + ".assets", Integer.class));
            assertEquals(1, jdbc.queryForObject("select count(*) from " + schema + ".areas", Integer.class));
            assertEquals("Legacy room", jdbc.queryForObject("select name from " + schema + ".rooms", String.class));
            assertEquals(1, jdbc.queryForObject("select count(*) from " + schema + ".asset_condition_records where placement_id is null", Integer.class));
            assertEquals(0, jdbc.queryForObject("select count(*) from " + schema + ".asset_placements", Integer.class));
        } finally { jdbc.execute("DROP SCHEMA IF EXISTS " + schema + " CASCADE"); }
    }

    private void failWrites(String table, String operation, boolean deferred) {
        jdbc.execute("CREATE FUNCTION uc18_test_failure() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN RAISE EXCEPTION 'uc18 injected failure' USING ERRCODE = '23514'; END; $$");
        String trigger = deferred ? "CREATE CONSTRAINT TRIGGER uc18_test_failure AFTER " : "CREATE TRIGGER uc18_test_failure BEFORE ";
        jdbc.execute(trigger + operation + " ON " + table + (deferred ? " DEFERRABLE INITIALLY DEFERRED" : "")
                + " FOR EACH ROW EXECUTE FUNCTION uc18_test_failure()");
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
