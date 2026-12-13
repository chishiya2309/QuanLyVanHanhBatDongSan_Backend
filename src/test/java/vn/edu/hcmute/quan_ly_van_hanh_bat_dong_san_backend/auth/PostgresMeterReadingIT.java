package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.auth;

import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.*;
import org.springframework.transaction.support.TransactionTemplate;
import org.flywaydb.core.Flyway;
import javax.sql.DataSource;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties={"spring.flyway.enabled=true","spring.jpa.hibernate.ddl-auto=validate",
        "spring.datasource.driver-class-name=org.postgresql.Driver","uc37.postgres-tests=true"})
class PostgresMeterReadingIT extends MeterReadingApiTest {
    @Autowired DataSource source;
    @Autowired jakarta.persistence.EntityManager entityManager;
    @DynamicPropertySource static void database(DynamicPropertyRegistry registry) { PostgresAuthIT.database(registry); }
    @AfterAll static void stopContainer() { PostgresAuthIT.stopContainer(); }
    @Autowired vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.BillingPeriodAutoDraftRepository autoPeriods;

    @Test void autoDraftRestoresBothMetersAndLinksNextPeriod() throws Exception {
        var f = make();
        secondService(f);
        jdbc.update("delete from period_meter_requirements where period_id=?", f.period());
        var start = java.time.LocalDate.of(2026,10,21);
        var end = start.plusMonths(1);
        var tx = new TransactionTemplate(transactions);
        for (int attempt = 0; attempt < 2; attempt++) {
            assertEquals(f.period(), tx.execute(status ->
                autoPeriods.findOrCreateOpenPeriod(f.tenancy(), start, end, start, end)));
        }
        items(f).andExpect(jsonPath("$.data.items.length()").value(2));
        progress(f).andExpect(jsonPath("$.data.required").value(1)).andExpect(jsonPath("$.data.pending").value(1));
        save(f,"0","10").andExpect(status().isCreated());
        UUID next = tx.execute(status -> autoPeriods.findOrCreateOpenPeriod(
            f.tenancy(), end, end.plusMonths(1), end, end.plusMonths(1)));
        assertEquals(2, jdbc.queryForObject("select count(previous_requirement_id) from period_meter_requirements where period_id=?", Integer.class, next));
    }
    @AfterEach void clearMeterFaults() {
        jdbc.execute("DROP TRIGGER IF EXISTS uc37_test_failure ON meter_readings");
        jdbc.execute("DROP FUNCTION IF EXISTS uc37_test_failure()");
        jdbc.execute("DROP TRIGGER IF EXISTS uc37_revoke_session ON meter_readings");
        jdbc.execute("DROP FUNCTION IF EXISTS uc37_revoke_session()");
    }
    @Test void postgresUniquenessOverlapAndSourceConstraintsAreEffective() throws Exception {
        var f=make(); save(f,"0","10").andExpect(status().isCreated());
        assertThrows(DataIntegrityViolationException.class,()->jdbc.update("""
            insert into meter_readings(id,requirement_id,period_id,room_service_id,start_index,end_index,source,recorded_by,recorded_at,version)
            select ?,requirement_id,period_id,room_service_id,start_index,end_index,source,recorded_by,recorded_at,0 from meter_readings
            """,UUID.randomUUID()));
        assertThrows(DataIntegrityViolationException.class,()->jdbc.update("""
            insert into billing_periods(id,tenancy_id,from_date,to_date,cycle_start,cycle_end,status,version)
            select ?,tenancy_id,from_date+1,to_date,cycle_start,cycle_end,'OPEN',0 from billing_periods where id=?
            """,UUID.randomUUID(),f.period()));
        assertThrows(DataIntegrityViolationException.class,()->jdbc.update("update meter_readings set start_index=-1"));
        assertThrows(DataIntegrityViolationException.class,()->jdbc.update("update meter_readings set end_index='NaN'::numeric"));
        assertThrows(DataIntegrityViolationException.class,()->jdbc.update("update period_meter_requirements set initial_period=false"));
    }
    @Test void concurrentCreatesCommitExactlyOneReading() throws Exception {
        var f=make(); String request=command(f,"0","10");
        assertEquals(List.of(201,409),race(
            ()->write(post(METERS),f.cookie(),request).andReturn().getResponse().getStatus(),
            ()->write(post(METERS),f.cookie(),request).andReturn().getResponse().getStatus()));
        assertEquals(1,jdbc.queryForObject("select count(*) from meter_readings",Integer.class));
    }
    @Test void concurrentCorrectionsCannotLoseAnUpdate() throws Exception {
        var f=make(); var saved=data(save(f,"0","10").andReturn()); var id=saved.get("readingId").asText();
        String v=saved.get("version").asText();
        assertEquals(List.of(200,409),race(
            ()->write(patch(METERS+"/"+id),f.cookie(),"{\"endIndex\":11,\"version\":\""+v+"\"}").andReturn().getResponse().getStatus(),
            ()->write(patch(METERS+"/"+id),f.cookie(),"{\"endIndex\":12,\"version\":\""+v+"\"}").andReturn().getResponse().getStatus()));
    }
    @Test void persistedRevocationIsVisibleEvenWhenJpaAlreadyCachedTheSession() throws Exception {
        var f=make(); authenticate(f);
        new TransactionTemplate(transactions).executeWithoutResult(tx->{
            UUID session=jdbc.queryForObject("select id from auth_sessions where account_id=? and revoked_at is null",UUID.class,f.actor().getId());
            var cached=entityManager.find(vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.AuthSession.class,session);
            assertTrue(cached.isValid(clock.instant()));
            jdbc.update("update auth_sessions set revoked_at=? where id=?",Timestamp.from(clock.instant()),session);
            assertEquals(401,assertThrows(vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.meter.MeterFailure.class,()->meterAccess.require()).getStatus().value());
        });
    }
    @ParameterizedTest @ValueSource(booleans={false,true})
    void periodOrInvoiceLockAcquiredAfterGetBlocksPendingSave(boolean invoice) throws Exception {
        var f=make(); String request=command(f,"0","10"); var locked=new CountDownLatch(1); var release=new CountDownLatch(1);
        try(var pool=Executors.newFixedThreadPool(2)) {
            var blocker=pool.submit(()->new TransactionTemplate(transactions).executeWithoutResult(tx->{
                jdbc.queryForList("select id from billing_periods where id=? for update",f.period()); locked.countDown();
                try { assertTrue(release.await(10,TimeUnit.SECONDS)); } catch(InterruptedException e) { throw new IllegalStateException(e); }
                if(invoice) jdbc.update("insert into invoices(id,period_id,lifecycle,issued_at,version) values(?,?,'ISSUED',?,0)",UUID.randomUUID(),f.period(),Timestamp.from(clock.instant()));
                else jdbc.update("update billing_periods set status='SEALED',version=version+1 where id=?",f.period());
            }));
            assertTrue(locked.await(10,TimeUnit.SECONDS));
            var save=pool.submit(()->write(post(METERS),f.cookie(),request).andReturn().getResponse().getStatus());
            release.countDown(); blocker.get(15,TimeUnit.SECONDS);
            assertEquals(409,save.get(15,TimeUnit.SECONDS));
        } finally { release.countDown(); }
        assertEquals(0,jdbc.queryForObject("select count(*) from meter_readings",Integer.class));
    }
    @ParameterizedTest @ValueSource(booleans={false,true})
    void dependentWriteOrCommitFailureRollsBackRootAndChild(boolean deferred) throws Exception {
        var f=make(); UUID id=UUID.fromString(data(save(f,"0","10").andReturn()).get("readingId").asText());
        var n=next(f); save(n,null,"20").andExpect(status().isCreated());
        var before=jdbc.queryForList("select * from meter_readings order by id");
        fail("UPDATE",deferred,"NEW.source='PREVIOUS_READING'");
        correct(f,id,"15").andExpect(status().isInternalServerError());
        assertEquals(before,jdbc.queryForList("select * from meter_readings order by id"));
    }
    @Test void failedBatchItemDoesNotEraseCommittedSibling() throws Exception {
        var f=make(); var n=next(f);
        // Save the later item first: it is a business failure, then the independent first item commits.
        write(post(METERS+"/batch"),f.cookie(),"{\"items\":["+command(n,null,"20")+","+command(f,"0","10")+"]}")
            .andExpect(jsonPath("$.data.saved").value(1));
        fail("INSERT",false,"true");
        save(n,null,"20").andExpect(status().isInternalServerError());
        assertEquals(1,jdbc.queryForObject("select count(*) from meter_readings",Integer.class));
    }
    @Test void batchStopsAfterPersistedSessionRevocationAndKeepsKnownSuccess() throws Exception {
        var f=make(); var n=next(f); var last=next(n);
        jdbc.execute("""
            CREATE FUNCTION uc37_revoke_session() RETURNS trigger LANGUAGE plpgsql AS $$
            BEGIN UPDATE auth_sessions SET revoked_at=NEW.recorded_at WHERE account_id=NEW.recorded_by; RETURN NEW; END $$;
            """);
        jdbc.execute("CREATE TRIGGER uc37_revoke_session AFTER INSERT ON meter_readings FOR EACH ROW EXECUTE FUNCTION uc37_revoke_session()");
        write(post(METERS+"/batch"),f.cookie(),"{\"items\":["+command(f,"0","10")+","+command(n,null,"20")+","+command(last,null,"30")+"]}")
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.outcome").value("INTERRUPTED"))
            .andExpect(jsonPath("$.data.results[0].state").value("SAVED")).andExpect(jsonPath("$.data.results[1].code").value("SESSION_INVALID"))
            .andExpect(jsonPath("$.data.results[2].state").value("NOT_PROCESSED"));
        assertEquals(1,jdbc.queryForObject("select count(*) from meter_readings",Integer.class));
    }
    @Test void laterGetFailureNeverRollsBackSuccessfulSaveOrPretendsZero() throws Exception {
        var f=make(); save(f,"0","10").andExpect(status().isCreated());
        jdbc.execute("ALTER TABLE meter_readings RENAME TO uc37_saved_readings");
        try {
            items(f).andExpect(status().isInternalServerError()).andExpect(jsonPath("$.data").doesNotExist());
            progress(f).andExpect(status().isInternalServerError()).andExpect(jsonPath("$.data").doesNotExist());
            assertEquals(1,jdbc.queryForObject("select count(*) from uc37_saved_readings",Integer.class));
        } finally { jdbc.execute("ALTER TABLE uc37_saved_readings RENAME TO meter_readings"); }
        progress(f).andExpect(jsonPath("$.data.completed").value(1));
    }
    @Test void confirmedSnapshotsAndIssuedInvoicesAreImmutable() throws Exception {
        var f=make(); snapshot(f,new BigDecimal("1"));
        assertThrows(DataIntegrityViolationException.class,()->jdbc.update("update meter_snapshots set index_value=2"));
        assertThrows(DataIntegrityViolationException.class,()->jdbc.update("update handover_reports set confirmed=false"));
        jdbc.update("insert into invoices(id,period_id,lifecycle,issued_at,version) values(?,?,'ISSUED',?,0)",UUID.randomUUID(),f.period(),Timestamp.from(clock.instant()));
        assertThrows(DataIntegrityViolationException.class,()->jdbc.update("update invoices set lifecycle='DRAFT',issued_at=null"));
    }
    @Test void databaseRejectsAParentOnlyUpdateThatBreaksContinuity() throws Exception {
        var f=make(); UUID id=UUID.fromString(data(save(f,"0","10").andReturn()).get("readingId").asText());
        var n=next(f); save(n,null,"20").andExpect(status().isCreated());
        assertThrows(DataIntegrityViolationException.class,()->jdbc.update("update meter_readings set end_index=11 where id=?",id));
        assertEquals(0,new BigDecimal("10").compareTo(jdbc.queryForObject("select end_index from meter_readings where id=?",BigDecimal.class,id)));
    }
    @Test void upgradeFromV15PreservesExistingBusinessDataAndOldChecksums() throws Exception {
        make();
        String schema="uc37_upgrade_"+UUID.randomUUID().toString().replace("-","");
        jdbc.execute("create schema "+schema);
        try {
            var old=Flyway.configure().dataSource(source).schemas(schema).defaultSchema(schema).target("15").load(); old.migrate();
            // Existing non-UC37 records are left untouched by the additive migration.
            new TransactionTemplate(transactions).executeWithoutResult(tx->{
                for(String table:List.of("accounts","hosts","customers","areas","buildings","floors","rooms","catalog_services",
                        "room_service_configs","service_price_revisions","contracts","rental_contracts","room_tenancies"))
                    jdbc.execute("insert into "+schema+"."+table+" select * from public."+table);
            });
            long before=jdbc.queryForObject("select count(*) from "+schema+".accounts",Long.class);
            var checksums=jdbc.queryForList("select version,checksum from "+schema+".flyway_schema_history where success order by installed_rank");
            Flyway.configure().dataSource(source).schemas(schema).defaultSchema(schema).load().migrate();
            assertEquals(before,jdbc.queryForObject("select count(*) from "+schema+".accounts",Long.class));
            assertEquals(checksums,jdbc.queryForList("select version,checksum from "+schema+".flyway_schema_history where success and version<>'16' order by installed_rank"));
            assertEquals(0,jdbc.queryForObject("select count(*) from "+schema+".meter_readings",Integer.class));
        } finally { jdbc.execute("drop schema "+schema+" cascade"); }
    }
    private void fail(String event,boolean deferred,String condition) {
        jdbc.execute("CREATE FUNCTION uc37_test_failure() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN IF "+condition+" THEN RAISE EXCEPTION 'injected test failure'; END IF; RETURN NEW; END $$");
        jdbc.execute("CREATE "+(deferred?"CONSTRAINT ":"")+"TRIGGER uc37_test_failure "+(deferred?"AFTER ":"BEFORE ")+event+
                " ON meter_readings "+(deferred?"DEFERRABLE INITIALLY DEFERRED ":"")+"FOR EACH ROW EXECUTE FUNCTION uc37_test_failure()");
    }
    private static List<Integer> race(Callable<Integer> left,Callable<Integer> right) throws Exception {
        var start=new CountDownLatch(1);
        try(var pool=Executors.newFixedThreadPool(2)) {
            var a=pool.submit(()->{start.await();return left.call();}); var b=pool.submit(()->{start.await();return right.call();}); start.countDown();
            var results=new ArrayList<>(List.of(a.get(20,TimeUnit.SECONDS),b.get(20,TimeUnit.SECONDS))); Collections.sort(results);return results;
        }
    }
}
