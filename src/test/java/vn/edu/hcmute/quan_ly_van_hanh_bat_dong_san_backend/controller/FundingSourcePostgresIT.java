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
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.FundingSource;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties={"uc40.api-tests=true","spring.flyway.enabled=true","spring.jpa.hibernate.ddl-auto=validate",
        "spring.datasource.driver-class-name=org.postgresql.Driver"})
class FundingSourcePostgresIT extends FundingSourceApiTest {
    static PostgreSQLContainer postgres;
    @Autowired PlatformTransactionManager transactions;
    @Autowired jakarta.persistence.EntityManager entities;
    @Autowired java.time.Clock clock;
    @Autowired vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.AuthSessionRepository authSessions;
    @DynamicPropertySource static void database(DynamicPropertyRegistry registry) {
        String url=System.getenv("UC40_TEST_JDBC_URL");
        if(url!=null && !url.isBlank()) {
            if(!url.matches("jdbc:postgresql://(?:127\\.0\\.0\\.1|localhost)(?::[0-9]+)?/uc40_test(?:_[A-Za-z0-9]+)?"))
                throw new IllegalArgumentException("Use a dedicated local database named uc40_test or uc40_test_<suffix>");
            registry.add("spring.datasource.url",()->url);
            registry.add("spring.datasource.username",()->System.getenv().getOrDefault("UC40_TEST_DB_USER","uc40_test"));
            registry.add("spring.datasource.password",()->System.getenv().getOrDefault("UC40_TEST_DB_PASSWORD",""));
        } else {
            postgres=new PostgreSQLContainer("postgres:18-alpine");postgres.start();
            registry.add("spring.datasource.url",postgres::getJdbcUrl);
            registry.add("spring.datasource.username",postgres::getUsername);
            registry.add("spring.datasource.password",postgres::getPassword);
        }
    }
    @AfterAll static void stop() {if(postgres!=null) postgres.stop();}
    UUID room() {
        UUID area=UUID.randomUUID(),building=UUID.randomUUID(),floor=UUID.randomUUID(),room=UUID.randomUUID();var now=Timestamp.from(Instant.now());
        jdbc.update("insert into areas(id,host_id,name,active,created_at) values(?,?,'Area',true,?)",area,host,now);
        jdbc.update("insert into buildings(id,area_id,name,active,created_at) values(?,?,'Building',true,?)",building,area,now);
        jdbc.update("insert into floors(id,building_id,name,level,created_at) values(?,?,'Floor',1,?)",floor,building,now);
        jdbc.update("insert into rooms(id,floor_id,code,name,area,default_rent,default_deposit,maintenance,created_at) values(?,?,'P101','Room',20,1000000,0,false,?)",room,floor,now);return room;
    }
    void policy(UUID room,UUID cash,UUID bank) {
        jdbc.update("insert into room_payment_policies(room_id,host_id,allow_cash,allow_transfer,cash_default_id,bank_default_id,version) values(?,?,?,?,?,?,0)",room,host,cash!=null,bank!=null,cash,bank);
    }
    @Test void cachedSourceIsRefreshedAndTriggerOwnedFieldsSurviveJpaUpdate() throws Exception {
        var id=create(true);var room=room();
        var independent=new TransactionTemplate(transactions);
        independent.setPropagationBehavior(org.springframework.transaction.TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        new TransactionTemplate(transactions).executeWithoutResult(tx->{
            var cached=entities.find(FundingSource.class,id);
            assertEquals(0,cached.getPolicyVersion());assertFalse(cached.isHistoryLocked());
            independent.executeWithoutResult(other->{policy(room,null,id);history("bank_transfers",id);});
            var current=repository.find(host,id,true).orElseThrow();
            assertEquals(1,current.source().getPolicyVersion());assertTrue(current.used());
            assertTrue(cached.isHistoryLocked());
            repository.update(host,id,current.source().getVersion(),"Updated through JPA",current.source().getBankDetails());
            assertEquals(1,cached.getVersion());assertEquals(1,cached.getPolicyVersion());assertTrue(cached.isHistoryLocked());
        });
        assertEquals(1,jdbc.queryForObject("select policy_version from funding_sources where id=?",Long.class,id));
        assertTrue(jdbc.queryForObject("select history_locked from funding_sources where id=?",Boolean.class,id));
    }
    @Test void hostProjectionSeesRevokedSessionEvenWhenSessionEntityIsCached() {
        var sessionId=jdbc.queryForObject("select id from auth_sessions where account_id=?",UUID.class,account);
        var independent=new TransactionTemplate(transactions);
        independent.setPropagationBehavior(org.springframework.transaction.TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        new TransactionTemplate(transactions).executeWithoutResult(tx->{
            entities.find(vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.AuthSession.class,sessionId);
            assertEquals(host,authSessions.findValidHostId(sessionId,account,clock.instant()).orElseThrow());
            independent.executeWithoutResult(other->jdbc.update("update auth_sessions set revoked_at=? where id=?",Timestamp.from(Instant.now()),sessionId));
            assertTrue(authSessions.findValidHostId(sessionId,account,clock.instant()).isEmpty());
        });
    }
    @Test void renamedSourceUsesDatabaseNormalizedKeyAndListOrder() throws Exception {
        var id=create(false);create(true);
        write(patch(BASE+"/"+id),"{\"name\":\"Á Quỹ\",\"version\":0}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.version").value(1));
        assertEquals("á quỹ",jdbc.queryForObject("select name_key from funding_sources where id=?",String.class,id));
        var expected=jdbc.queryForList("select id from funding_sources where host_id=? order by name_key,id",UUID.class,host);
        var response=mvc.perform(get(BASE).cookie(cookie)).andExpect(status().isOk()).andReturn();
        var actual=new ArrayList<UUID>();data(response).forEach(s->actual.add(UUID.fromString(s.get("id").asText())));
        assertEquals(expected,actual);
    }
    @Test void migrationAndBothPolicyRolesAreRealAndUnchangedAfterDeactivation() throws Exception {
        assertEquals(1,jdbc.queryForObject("select count(*) from flyway_schema_history where success and version='19'",Integer.class));
        UUID cash=create(false),bank=create(true);policy(room(),cash,bank);policy(room(),cash,null);
        assertEquals(2,impact(cash).get("totalRooms").asInt());assertEquals("CASH",impact(cash).get("affectedRooms").get(0).get("defaultRole").asText());
        assertEquals(1,impact(bank).get("totalRooms").asInt());assertEquals("BANK",impact(bank).get("affectedRooms").get(0).get("defaultRole").asText());
        var before=jdbc.queryForList("select * from room_payment_policies order by room_id");
        deactivate(cash,impact(cash)).andExpect(status().isOk());
        assertEquals(before,jdbc.queryForList("select * from room_payment_policies order by room_id"));
    }
    @Test void changedOrRemovedThenReaddedPolicyInvalidatesConfirmation() throws Exception {
        var cash=create(false);var preview=impact(cash);var room=room();policy(room,cash,null);
        deactivate(cash,preview).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("FUNDING_IMPACT_CHANGED"));
        var token=impact(cash);jdbc.update("delete from room_payment_policies where room_id=?",room);policy(room,cash,null);
        deactivate(cash,token).andExpect(status().isConflict());
        assertTrue(jdbc.queryForObject("select active from funding_sources where id=?",Boolean.class,cash));
    }
    @ParameterizedTest @ValueSource(strings={"payments","cash_entries","bank_transfers"})
    void databasePermanentlyLocksBankIdentityAndHistoricalReferences(String table) throws Exception {
        var id=create(true);history(table,id);
        assertThrows(DataIntegrityViolationException.class,()->jdbc.update("update funding_sources set account_holder='Changed' where id=?",id));
        assertThrows(DataIntegrityViolationException.class,()->jdbc.update("update funding_sources set type='CASH' where id=?",id));
        assertThrows(DataIntegrityViolationException.class,()->jdbc.update("delete from "+table));
        assertThrows(DataIntegrityViolationException.class,()->jdbc.update("delete from funding_sources where id=?",id));
        assertThrows(DataIntegrityViolationException.class,()->jdbc.update("update "+table+" set amount=999"));
    }
    @Test void simultaneousCreatesAndUpdatesCannotLoseUniquenessOrVersion() throws Exception {
        var body="{\"name\":\"Race\",\"type\":\"CASH\"}";
        assertEquals(List.of(201,409),race(()->write(post(BASE),body).andReturn().getResponse().getStatus(),()->write(post(BASE),body).andReturn().getResponse().getStatus()));
        var id=create(false);
        assertEquals(List.of(200,409),race(
                ()->write(patch(BASE+"/"+id),"{\"name\":\"First\",\"version\":0}").andReturn().getResponse().getStatus(),
                ()->write(patch(BASE+"/"+id),"{\"name\":\"Second\",\"version\":0}").andReturn().getResponse().getStatus()));
    }
    @Test void databaseEnforcesScopeTypeAndActiveForNewUse() throws Exception {
        UUID cash=create(false),bank=create(true);var room=room();
        assertThrows(DataIntegrityViolationException.class,()->policy(room,bank,cash));
        var other=host(account("HOST"));
        assertThrows(DataIntegrityViolationException.class,()->jdbc.update("insert into payments(id,host_id,source_id,amount,method,status,paid_at) values(?,?,?,1,'CASH','PENDING',?)",UUID.randomUUID(),other,cash,Timestamp.from(Instant.now())));
        deactivate(cash,impact(cash)).andExpect(status().isOk());
        assertThrows(DataIntegrityViolationException.class,()->policy(room,cash,null));
        assertThrows(DataIntegrityViolationException.class,()->jdbc.update("insert into payments(id,host_id,source_id,amount,method,status,paid_at) values(?,?,?,1,'CASH','PENDING',?)",UUID.randomUUID(),host,cash,Timestamp.from(Instant.now())));
    }
    @ParameterizedTest @ValueSource(strings={"payments","cash_entries","bank_transfers"})
    void firstTransactionCommittedWhileEditorWaitsLocksAllBankFields(String table) throws Exception {
        var id=create(true);var inserted=new CountDownLatch(1);var release=new CountDownLatch(1);
        try(var pool=Executors.newFixedThreadPool(2)) {
            var transaction=pool.submit(()->new TransactionTemplate(transactions).executeWithoutResult(tx->{history(table,id);inserted.countDown();await(release);}));
            assertTrue(inserted.await(10,TimeUnit.SECONDS));
            var edit=pool.submit(()->write(patch(BASE+"/"+id),"{\"name\":\"Must not save\",\"bankDetails\":"+BANK+",\"version\":0}").andReturn().getResponse().getStatus());
            awaitSourceLock();
            release.countDown();transaction.get(15,TimeUnit.SECONDS);assertEquals(409,edit.get(15,TimeUnit.SECONDS));
            assertEquals("Ngân hàng",jdbc.queryForObject("select name from funding_sources where id=?",String.class,id));
        } finally {release.countDown();}
    }
    @Test void policyWriterCommittedDuringConfirmationIsSeenBeforeDeactivation() throws Exception {
        var id=create(false);var preview=impact(id);var room=room();var inserted=new CountDownLatch(1);var release=new CountDownLatch(1);
        try(var pool=Executors.newFixedThreadPool(2)) {
            var writer=pool.submit(()->new TransactionTemplate(transactions).executeWithoutResult(tx->{policy(room,id,null);inserted.countDown();await(release);}));
            assertTrue(inserted.await(10,TimeUnit.SECONDS));
            var off=pool.submit(()->deactivate(id,preview).andReturn().getResponse().getStatus());
            awaitSourceLock();
            release.countDown();writer.get(15,TimeUnit.SECONDS);assertEquals(409,off.get(15,TimeUnit.SECONDS));
        } finally {release.countDown();}
    }
    static void await(CountDownLatch latch) {try {assertTrue(latch.await(10,TimeUnit.SECONDS));}catch(InterruptedException e) {Thread.currentThread().interrupt();throw new IllegalStateException(e);}}
    void awaitSourceLock() throws InterruptedException {
        long deadline=System.nanoTime()+TimeUnit.SECONDS.toNanos(5);
        do {
            if(Boolean.TRUE.equals(jdbc.queryForObject("""
                select exists(select 1 from pg_stat_activity where datname=current_database()
                  and wait_event_type='Lock' and query ilike '%funding_sources%'
                  and (query ilike '%for update%' or query ilike '%for no key update%'))
                """,Boolean.class))) return;
            TimeUnit.MILLISECONDS.sleep(25);
        } while(System.nanoTime()<deadline);
        fail("Expected the competing editor/status request to actually wait on the source lock");
    }
    List<Integer> race(Callable<Integer> a,Callable<Integer> b) throws Exception {
        try(var pool=Executors.newFixedThreadPool(2)) {
            var start=new CountDownLatch(1);var one=pool.submit(()->{await(start);return a.call();});var two=pool.submit(()->{await(start);return b.call();});start.countDown();
            return java.util.stream.Stream.of(one.get(20,TimeUnit.SECONDS),two.get(20,TimeUnit.SECONDS)).sorted().toList();
        }
    }
}
