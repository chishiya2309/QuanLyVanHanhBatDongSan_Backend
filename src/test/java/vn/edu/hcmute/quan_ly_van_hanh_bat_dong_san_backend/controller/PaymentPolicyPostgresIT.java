package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller;

import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.*;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.postgresql.PostgreSQLContainer;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties={"uc40.api-tests=true","spring.flyway.enabled=true","spring.jpa.hibernate.ddl-auto=validate",
        "spring.datasource.driver-class-name=org.postgresql.Driver"})
class PaymentPolicyPostgresIT extends PaymentPolicyApiTest {
    static PostgreSQLContainer postgres;
    @DynamicPropertySource static void database(DynamicPropertyRegistry registry) {
        String url=System.getenv("UC42_TEST_JDBC_URL");
        if(url!=null && !url.isBlank()) {
            if(!url.matches("jdbc:postgresql://(?:127\\.0\\.0\\.1|localhost)(?::[0-9]+)?/uc42_test(?:_[A-Za-z0-9]+)?"))
                throw new IllegalArgumentException("Use a dedicated local database named uc42_test or uc42_test_<suffix>");
            registry.add("spring.datasource.url",()->url);
            registry.add("spring.datasource.username",()->System.getenv().getOrDefault("UC42_TEST_DB_USER","uc42_test"));
            registry.add("spring.datasource.password",()->System.getenv().getOrDefault("UC42_TEST_DB_PASSWORD",""));
        } else {
            postgres=new PostgreSQLContainer("postgres:18-alpine");postgres.start();
            registry.add("spring.datasource.url",postgres::getJdbcUrl);
            registry.add("spring.datasource.username",postgres::getUsername);
            registry.add("spring.datasource.password",postgres::getPassword);
        }
    }
    @AfterAll static void stop() {if(postgres!=null) postgres.stop();}

    @Test void lockingOneRoomDoesNotLockItsBuildingOrOtherRooms() throws Exception {
        var building=building(host);var one=room(building,"101");var two=room(building,"102");
        var locked=new CountDownLatch(1);var release=new CountDownLatch(1);
        try(var pool=Executors.newFixedThreadPool(2)) {
            var first=pool.submit(()->new TransactionTemplate(transactions).executeWithoutResult(tx->{
                policyStore.room(host,one,true);locked.countDown();await(release);
            }));
            assertTrue(locked.await(10,TimeUnit.SECONDS));
            try {
                var second=pool.submit(()->new TransactionTemplate(transactions).executeWithoutResult(tx->policyStore.room(host,two,true)));
                second.get(5,TimeUnit.SECONDS);
            } finally {release.countDown();}
            first.get(15,TimeUnit.SECONDS);
        } finally {release.countDown();}
    }
    @Test void concurrentFirstCreatesAndUpdatesReturnOneConflict() throws Exception {
        var room=room(building(host),"101");var cash=create(false);var bank=create(true);
        assertEquals(List.of(200,409),race(
            ()->savePolicy(room,cash,null,null).andReturn().getResponse().getStatus(),
            ()->savePolicy(room,null,bank,null).andReturn().getResponse().getStatus()));
        // Both updates change the saved configuration and use the same observed version.
        UUID secondCash=create(false,"Second cash",cookie);
        assertEquals(List.of(200,409),race(
            ()->savePolicy(room,secondCash,bank,0L).andReturn().getResponse().getStatus(),
            ()->savePolicy(room,cash,bank,0L).andReturn().getResponse().getStatus()));
        assertEquals(1,jdbc.queryForObject("select count(*) from room_payment_policies",Integer.class));
        assertEquals(1,jdbc.queryForObject("select version from room_payment_policies where room_id=?",Long.class,room));
    }
    @Test void overlappingBatchesLockRoomsInStableOrderAndOverwriteLatestTargets() throws Exception {
        var b=building(host);var a=room(b,"101");var z=room(b,"102");var one=room(b,"103");var two=room(b,"104");
        var cash=create(false);var bank=create(true);
        savePolicy(a,cash,null,null).andExpect(status().isOk());savePolicy(z,null,bank,null).andExpect(status().isOk());
        assertEquals(List.of(200,200),race(
            ()->apply(a,false,List.of(one,two),0).andReturn().getResponse().getStatus(),
            ()->apply(z,false,List.of(two,one),0).andReturn().getResponse().getStatus()));
        var rows=jdbc.queryForList("select allow_cash,allow_transfer,cash_default_id,bank_default_id,version from room_payment_policies where room_id in (?,?)",one,two);
        assertEquals(2,rows.size());assertEquals(rows.get(0),rows.get(1));assertEquals(1L,rows.get(0).get("version"));
    }
    @Test void sourceDeactivatedWhileWriterWaitsIsRevalidatedBeforeSaving() throws Exception {
        var room=room(building(host),"101");var cash=create(false);
        var locked=new CountDownLatch(1);var release=new CountDownLatch(1);
        try(var pool=Executors.newFixedThreadPool(2)) {
            var off=pool.submit(()->new TransactionTemplate(transactions).executeWithoutResult(tx->{
                jdbc.update("update funding_sources set active=false,version=version+1 where id=?",cash);locked.countDown();await(release);
            }));
            assertTrue(locked.await(10,TimeUnit.SECONDS));
            var save=pool.submit(()->savePolicy(room,cash,null,null).andReturn().getResponse().getStatus());
            awaitLock("funding_sources");release.countDown();off.get(15,TimeUnit.SECONDS);
            assertEquals(400,save.get(15,TimeUnit.SECONDS));
            assertEquals(0,jdbc.queryForObject("select count(*) from room_payment_policies",Integer.class));
        } finally {release.countDown();}
    }
    @Test void uc40DeactivationSeesCommittedPolicyImpactAndRejectsOldConfirmation() throws Exception {
        var room=room(building(host),"101");var cash=create(false);var preview=impact(cash);
        var flushed=new CountDownLatch(1);var release=new CountDownLatch(1);
        doAnswer(invocation->{invocation.callRealMethod();flushed.countDown();await(release);return null;})
            .when(policyStore).save(org.mockito.ArgumentMatchers.any(),org.mockito.ArgumentMatchers.anyBoolean());
        try(var pool=Executors.newFixedThreadPool(2)) {
            var save=pool.submit(()->savePolicy(room,cash,null,null).andReturn().getResponse().getStatus());
            assertTrue(flushed.await(10,TimeUnit.SECONDS));
            var off=pool.submit(()->deactivate(cash,preview).andReturn().getResponse().getStatus());
            awaitLock("funding_sources");release.countDown();assertEquals(200,save.get(15,TimeUnit.SECONDS));
            assertEquals(409,off.get(15,TimeUnit.SECONDS));
            assertTrue(jdbc.queryForObject("select active from funding_sources where id=?",Boolean.class,cash));
        } finally {release.countDown();}
    }
    @Test void bankEditWaitsUntilSnapshotTransactionCommits() throws Exception {
        var room=room(building(host),"101");var bank=create(true);savePolicy(room,null,bank,null).andExpect(status().isOk());
        var captured=new CountDownLatch(1);var release=new CountDownLatch(1);
        try(var pool=Executors.newFixedThreadPool(2)) {
            var capture=pool.submit(()->new TransactionTemplate(transactions).execute(tx->{
                var result=snapshot(room);captured.countDown();await(release);return result;
            }));
            assertTrue(captured.await(10,TimeUnit.SECONDS));
            var edit=pool.submit(()->write(patch(BASE+"/"+bank),"{\"bankDetails\":{\"bankCode\":\"MB\",\"accountNumber\":\"00987654\",\"accountHolder\":\"Changed\"},\"version\":0}").andReturn().getResponse().getStatus());
            awaitLock("funding_sources");release.countDown();var old=capture.get(15,TimeUnit.SECONDS);
            assertEquals(200,edit.get(15,TimeUnit.SECONDS));assertEquals("00123456",old.bankRecipient().accountNumber());
            assertEquals("00987654",snapshot(room).bankRecipient().accountNumber());
        } finally {release.countDown();}
    }
    @Test void policyReadAfterWaitingForRoomLockUsesLatestVersion() throws Exception {
        var room=room(building(host),"101");var cash=create(false);var bank=create(true);
        savePolicy(room,cash,null,null).andExpect(status().isOk());
        var flushed=new CountDownLatch(1);var release=new CountDownLatch(1);
        doAnswer(invocation->{invocation.callRealMethod();flushed.countDown();await(release);return null;})
            .when(policyStore).save(org.mockito.ArgumentMatchers.any(),org.mockito.ArgumentMatchers.anyBoolean());
        try(var pool=Executors.newFixedThreadPool(2)) {
            var first=pool.submit(()->savePolicy(room,null,bank,0L).andReturn().getResponse().getStatus());
            assertTrue(flushed.await(10,TimeUnit.SECONDS));
            var stale=pool.submit(()->savePolicy(room,cash,bank,0L).andReturn().getResponse().getStatus());
            awaitLock("rooms");release.countDown();assertEquals(200,first.get(15,TimeUnit.SECONDS));assertEquals(409,stale.get(15,TimeUnit.SECONDS));
        } finally {release.countDown();}
    }
    @Test void migrationRejectsInvalidLegacyDataWithoutRepairingIt() throws Exception {
        var migration=new org.springframework.core.io.ClassPathResource("db/migration/V23__room_payment_policy_constraints.sql");
        String sql;try(var in=migration.getInputStream()){sql=new String(in.readAllBytes(),java.nio.charset.StandardCharsets.UTF_8);}
        // A connection-local table shadows the production-shaped table; exercise the exact migration SQL.
        try(var connection=jdbc.getDataSource().getConnection();var statement=connection.createStatement()) {
            statement.execute("create temporary table room_payment_policies(allow_cash boolean not null,allow_transfer boolean not null,cash_default_id uuid,bank_default_id uuid,version bigint not null)");
            try {
                statement.execute("insert into room_payment_policies values(true,false,null,null,0)");
                var failure=assertThrows(java.sql.SQLException.class,()->statement.execute(sql));
                assertTrue(failure.getMessage().contains("UC42: 1 invalid room payment policies"));
                try(var row=statement.executeQuery("select count(*) from room_payment_policies where allow_cash and cash_default_id is null")){
                    assertTrue(row.next());assertEquals(1,row.getInt(1));
                }
            } finally {statement.execute("drop table pg_temp.room_payment_policies");}
        }
    }
    @Test void databaseConstraintsRejectInvalidMethodDefaultsAndVersions() throws Exception {
        var room=room(building(host),"101");var cash=create(false);savePolicy(room,cash,null,null).andExpect(status().isOk());
        for(String update:List.of("allow_cash=false", "cash_default_id=null", "allow_transfer=true", "version=-1")) {
            assertThrows(DataIntegrityViolationException.class,()->jdbc.update("update room_payment_policies set "+update+" where room_id=?",room));
        }
        assertEquals(cash,jdbc.queryForObject("select cash_default_id from room_payment_policies where room_id=?",UUID.class,room));
    }
    private static void await(CountDownLatch latch) {
        try {assertTrue(latch.await(15,TimeUnit.SECONDS));}catch(InterruptedException e){Thread.currentThread().interrupt();throw new IllegalStateException(e);}
    }
    private void awaitLock(String table) throws InterruptedException {
        long deadline=System.nanoTime()+TimeUnit.SECONDS.toNanos(8);
        do {
            if(Boolean.TRUE.equals(jdbc.queryForObject("""
                select exists(select 1 from pg_stat_activity where datname=current_database()
                  and wait_event_type='Lock' and query ilike ?
                  and (query ilike '%for update%' or query ilike '%for no key update%'))
                """,Boolean.class,"%"+table+"%"))) return;
            TimeUnit.MILLISECONDS.sleep(25);
        } while(System.nanoTime()<deadline);
        fail("Expected a competing writer to wait on "+table);
    }
    private List<Integer> race(Callable<Integer> a,Callable<Integer> b) throws Exception {
        try(var pool=Executors.newFixedThreadPool(2)) {
            var start=new CountDownLatch(1);
            var one=pool.submit(()->{await(start);return a.call();});var two=pool.submit(()->{await(start);return b.call();});start.countDown();
            return java.util.stream.Stream.of(one.get(25,TimeUnit.SECONDS),two.get(25,TimeUnit.SECONDS)).sorted().toList();
        }
    }
}
