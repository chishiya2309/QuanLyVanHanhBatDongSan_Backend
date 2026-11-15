package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.auth;
import jakarta.servlet.http.Cookie;
import jakarta.persistence.EntityManagerFactory;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.*;
import org.springframework.test.web.servlet.ResultActions;
import javax.sql.DataSource;
import java.util.*;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.CustomerRoutes.BASE;
import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.CustomerMessages.*;

@SpringBootTest(properties={"spring.flyway.enabled=true","spring.jpa.hibernate.ddl-auto=validate",
        "spring.datasource.driver-class-name=org.postgresql.Driver","uc21.postgres-tests=true"})
class PostgresCustomerIT extends CustomerApiTest {
    @Autowired DataSource dataSource;
    @Autowired EntityManagerFactory entityManagerFactory;
    @DynamicPropertySource static void database(DynamicPropertyRegistry registry) { PostgresAuthIT.database(registry); }
    @AfterAll static void stopContainer() { PostgresAuthIT.stopContainer(); }
    @BeforeEach void clearFaultsBefore() { clearFaults(); }
    @AfterEach void clearFaults() {
        for(var table:List.of("customers","vehicles")) jdbc.execute("DROP TRIGGER IF EXISTS uc21_test_failure ON "+table);
        jdbc.execute("DROP FUNCTION IF EXISTS uc21_test_failure()");
    }
    @Test void migrationsAndMappingsWork() {
        assertEquals(List.of("1","2","3","4","5","6","7","8","9","10","11","11.1","12","13","14","15","16"),jdbc.queryForList(
                "select version from flyway_schema_history where success order by installed_rank",String.class));
    }
    @Test void competingProfileWritesHaveOneWinner() throws Exception {
        Cookie cookie=login(host("owner")); UUID id=create(cookie,"Before");
        assertEquals(List.of(200,409),race(
                ()->write(put(BASE+"/"+id),cookie,Map.of("fullName","First","version",0)).andReturn().getResponse().getStatus(),
                ()->write(put(BASE+"/"+id),cookie,Map.of("fullName","Second","version",0)).andReturn().getResponse().getStatus()));
        assertEquals(1L,jdbc.queryForObject("select version from customers where id=?",Long.class,id));
    }
    @Test void sameVehicleConflictsWhileDifferentVehiclesRemainIndependent() throws Exception {
        Cookie cookie=login(host("owner")); UUID customer=create(cookie,"A"),a=vehicle(cookie,customer,"CAR","A"),b=vehicle(cookie,customer,"CAR","B");
        assertEquals(List.of(200,409),race(
                ()->updateVehicle(cookie,customer,a,"X",0,0).andReturn().getResponse().getStatus(),
                ()->updateVehicle(cookie,customer,a,"Y",0,0).andReturn().getResponse().getStatus()));
        assertEquals(List.of(200,200),race(
                ()->updateVehicle(cookie,customer,a,"Z",1,0).andReturn().getResponse().getStatus(),
                ()->updateVehicle(cookie,customer,b,"W",0,0).andReturn().getResponse().getStatus()));
        assertEquals(0L,jdbc.queryForObject("select version from customers where id=?",Long.class,customer));
    }
    @Test void concurrentAddsDoNotInvalidateProfileVersion() throws Exception {
        Cookie cookie=login(host("owner")); UUID customer=create(cookie,"A");
        Callable<Integer> add=()->write(post(BASE+"/"+customer+"/vehicles"),cookie,Map.of("type","CAR","plateNumber","same","customerVersion",0)).andReturn().getResponse().getStatus();
        assertEquals(List.of(201,201),race(add,add));
        assertEquals(0L,jdbc.queryForObject("select version from customers where id=?",Long.class,customer));
        write(put(BASE+"/"+customer),cookie,Map.of("fullName","B","version",0)).andExpect(status().isOk());
    }
    @Test void concurrentDuplicateCreatesAndDatabaseConstraintHaveOneWinner() throws Exception {
        var owner=host("owner"); Cookie cookie=login(owner);
        var body=Map.of("fullName","A","identityType","PASSPORT","identityNo"," ab123 ");
        Callable<Integer> create=()->createResult(cookie,body).andReturn().getResponse().getStatus();
        assertEquals(List.of(201,409),race(create,create));
        UUID host=hosts.findByAccountId(owner.getId()).orElseThrow().getId();
        assertThrows(DataIntegrityViolationException.class,()->jdbc.update(
                "insert into customers(id,host_id,full_name,identity_type,identity_no) values(?,?,'Duplicate','PASSPORT','AB123')",UUID.randomUUID(),host));
        assertEquals(1,jdbc.queryForObject("select count(*) from customers",Integer.class));
    }
    @Test void concurrentUpdatesToDuplicateIdentityRollBackTheLoser() throws Exception {
        Cookie cookie=login(host("owner")); UUID a=create(cookie,"A"),b=create(cookie,"B");
        var body=Map.of("fullName","Changed","identityType","CCCD","identityNo","123","version",0);
        assertEquals(List.of(200,409),race(
                ()->write(put(BASE+"/"+a),cookie,body).andReturn().getResponse().getStatus(),
                ()->write(put(BASE+"/"+b),cookie,body).andReturn().getResponse().getStatus()));
        assertEquals(1,jdbc.queryForObject("select count(*) from customers where version=1 and identity_no='123'",Integer.class));
        assertEquals(1,jdbc.queryForObject("select count(*) from customers where version=0 and identity_no is null",Integer.class));
    }
    @ParameterizedTest @CsvSource({"customerCreate,false","customerCreate,true","customerUpdate,false","customerUpdate,true",
            "vehicleCreate,false","vehicleCreate,true","vehicleUpdate,false","vehicleUpdate,true"})
    void flushAndDeferredCommitFailuresRollBackOnlyTheCurrentRequest(String operation,boolean deferred) throws Exception {
        Cookie cookie=login(host("owner")); UUID customer=create(cookie,"Original"),vehicle=vehicle(cookie,customer,"CAR","Original");
        var beforeCustomer=jdbc.queryForMap("select * from customers where id=?",customer);
        var beforeVehicle=jdbc.queryForMap("select * from vehicles where id=?",vehicle);
        boolean isVehicle=operation.startsWith("vehicle"),create=operation.endsWith("Create");
        String table=isVehicle?"vehicles":"customers",event=create?"INSERT":"UPDATE";
        jdbc.execute("CREATE FUNCTION uc21_test_failure() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN RAISE EXCEPTION 'uc21 injected failure' USING ERRCODE='23514'; END; $$");
        jdbc.execute("CREATE "+(deferred?"CONSTRAINT ":"")+"TRIGGER uc21_test_failure "+(deferred?"AFTER ":"BEFORE ")+event+" ON "+table
                +(deferred?" DEFERRABLE INITIALLY DEFERRED":"")+" FOR EACH ROW EXECUTE FUNCTION uc21_test_failure()");
        ResultActions result;
        if(operation.equals("customerCreate")) result=createResult(cookie,Map.of("fullName","New"));
        else if(operation.equals("customerUpdate")) result=write(put(BASE+"/"+customer),cookie,Map.of("fullName","New","version",0));
        else if(operation.equals("vehicleCreate")) result=write(post(BASE+"/"+customer+"/vehicles"),cookie,Map.of("type","CAR","plateNumber","New","customerVersion",0));
        else result=updateVehicle(cookie,customer,vehicle,"New",0,0);
        result.andExpect(status().isInternalServerError()).andExpect(jsonPath("$.message").value(
                isVehicle?(create?VEHICLE_CREATE_FAILURE:VEHICLE_UPDATE_FAILURE):(create?CREATE_FAILURE:UPDATE_FAILURE)))
                .andExpect(jsonPath("$.fieldErrors").isEmpty()).andExpect(header().string("Cache-Control","no-store"));
        assertEquals(beforeCustomer,jdbc.queryForMap("select * from customers where id=?",customer));
        assertEquals(beforeVehicle,jdbc.queryForMap("select * from vehicles where id=?",vehicle));
        assertEquals(1,jdbc.queryForObject("select count(*) from customers",Integer.class));
        assertEquals(1,jdbc.queryForObject("select count(*) from vehicles",Integer.class));
    }
    @Test void customerListDoesNotFetchVehicleCollections() throws Exception {
        Cookie cookie=login(host("owner")); UUID customer=create(cookie,"A"); vehicle(cookie,customer,"CAR","A");
        var stats=entityManagerFactory.unwrap(org.hibernate.SessionFactory.class).getStatistics();
        stats.setStatisticsEnabled(true); stats.clear();
        try {
            mvc.perform(get(BASE).cookie(cookie)).andExpect(status().isOk());
            assertEquals(0,stats.getCollectionFetchCount());
            assertEquals(0,stats.getEntityInsertCount()); assertEquals(0,stats.getEntityDeleteCount());
            assertEquals(0L,jdbc.queryForObject("select version from customers where id=?",Long.class,customer));
        } finally { stats.setStatisticsEnabled(false); }
    }
    @ParameterizedTest @ValueSource(strings={"valid","duplicate","incomplete","blank","vehicle"})
    void upgradesNormalizeWithJvmRulesOrRejectViolationsAtomically(String scenario) throws Exception {
        String schema="uc21_upgrade_"+UUID.randomUUID().toString().replace("-","");
        jdbc.execute("create schema "+schema);
        try {
            Flyway.configure().dataSource(dataSource).schemas(schema).defaultSchema(schema).target("10").load().migrate();
            UUID account=UUID.randomUUID(),host=UUID.randomUUID(),customer=UUID.randomUUID();
            jdbc.update("insert into "+schema+".accounts(id,login_name,login_name_norm,password_hash,role,status,created_at) values(?,'legacy','legacy','hash','HOST','ACTIVE',now())",account);
            jdbc.update("insert into "+schema+".hosts(id,account_id,business_name,business_phone,business_email) values(?,?,'Legacy','+84999999999','legacy@example.test')",host,account);
            String original=scenario.equals("incomplete")?null:"  abß123  ";
            jdbc.update("insert into "+schema+".customers(id,host_id,full_name,identity_type,identity_no,note) values(?,?,?,'PASSPORT',?,'Preserved')",
                    customer,host,scenario.equals("blank")?"   ":"Legacy",original);
            if(scenario.equals("duplicate")) jdbc.update("insert into "+schema+".customers(id,host_id,full_name,identity_type,identity_no) values(?,?,'Second','PASSPORT','ABSS123')",UUID.randomUUID(),host);
            if(scenario.equals("vehicle")) jdbc.update("insert into "+schema+".vehicles(id,customer_id,type,plate_number) values(?,?,'BOAT','X')",UUID.randomUUID(),customer);
            var upgrade=Flyway.configure().dataSource(dataSource).schemas(schema).defaultSchema(schema).load();
            if(scenario.equals("valid")) {
                upgrade.migrate();
                assertEquals("ABSS123",jdbc.queryForObject("select identity_no from "+schema+".customers where id=?",String.class,customer));
                assertEquals(0L,jdbc.queryForObject("select version from "+schema+".customers where id=?",Long.class,customer));
                assertEquals("Preserved",jdbc.queryForObject("select note from "+schema+".customers where id=?",String.class,customer));
                upgrade.migrate();
            } else {
                assertThrows(org.flywaydb.core.api.FlywayException.class,upgrade::migrate);
                assertEquals(original,jdbc.queryForObject("select identity_no from "+schema+".customers where id=?",String.class,customer));
                assertEquals(0,jdbc.queryForObject("select count(*) from information_schema.columns where table_schema=? and table_name='customers' and column_name='version'",Integer.class,schema));
            }
        } finally { jdbc.execute("drop schema "+schema+" cascade"); }
    }
    private List<Integer> race(Callable<Integer> first,Callable<Integer> second) throws Exception {
        try(var pool=Executors.newFixedThreadPool(2)) {
            var gate=new CountDownLatch(1);
            var one=pool.submit(()->{gate.await();return first.call();});
            var two=pool.submit(()->{gate.await();return second.call();});
            gate.countDown();
            return List.of(one.get(30,TimeUnit.SECONDS),two.get(30,TimeUnit.SECONDS)).stream().sorted().toList();
        }
    }
}

