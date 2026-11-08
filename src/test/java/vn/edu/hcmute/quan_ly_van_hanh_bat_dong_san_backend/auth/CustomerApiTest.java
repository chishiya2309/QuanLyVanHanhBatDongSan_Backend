package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.auth;

import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.*;
import org.springframework.test.web.servlet.*;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AccountRole;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.CustomerFailure;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.*;
import java.time.Duration;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.CustomerMessages.*;
import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.CustomerRoutes.BASE;

@SpringBootTest(properties = "uc21.api-tests=true")
@AutoConfigureMockMvc
@Import(AuthTestConfiguration.class)
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class CustomerApiTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate jdbc;
    @Autowired AccountRepository accounts;
    @Autowired HostRepository hosts;
    @Autowired PasswordEncoder encoder;
    @Autowired MutableClock clock;
    @Autowired HostAccountCreator creator;
    @Autowired CustomerService customers;
    @Autowired PlatformTransactionManager transactions;
    @MockitoBean ProfileImageStorageService images;
    @MockitoSpyBean CustomerRepository customerRepository;
    String hash;
    int hostNumber;
    static final String PASSWORD = "customer-password-123";

    @BeforeAll void password() { hash = encoder.encode(PASSWORD); }
    @BeforeEach void clean() {
        clock.reset(); hostNumber = 0;
        for (var table : List.of("service_price_revisions", "room_service_configs", "building_service_configs", "catalog_services",
                "asset_condition_records", "asset_placements", "assets", "room_state_records", "rooms", "floors",
                "property_activity_records", "buildings", "areas", "password_reset_tokens", "admin_profiles",
                "refresh_token_history", "auth_sessions", "external_identities", "pending_external_logins",
                "vehicles", "customers", "hosts", "accounts")) jdbc.update("delete from " + table);
    }
    @AfterEach void clearIdentity() { SecurityContextHolder.clearContext(); }

    @Test void minimalProfileIsIndependentAndReturnsLocation() throws Exception {
        Cookie cookie = login(host("owner"));
        var result = createResult(cookie, Map.of("fullName", "  Nguyễn Văn An  "))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.data.fullName").value("Nguyễn Văn An"))
                .andExpect(jsonPath("$.data.version").value(0)).andExpect(jsonPath("$.data.identityNo").isEmpty())
                .andExpect(header().string("Cache-Control", "no-store")).andReturn();
        UUID id = id(result);
        assertTrue(result.getResponse().getHeader("Location").endsWith(BASE + "/" + id));
        assertNull(jdbc.queryForObject("select account_id from customers where id=?", Object.class, id));
        assertEquals(0, jdbc.queryForObject("select count(*) from vehicles", Integer.class));
        detail(cookie, id).andExpect(status().isOk()).andExpect(jsonPath("$.data.id").value(id.toString()));
        listVehicles(cookie, id).andExpect(status().isOk()).andExpect(jsonPath("$.data.vehicles").isEmpty())
                .andExpect(jsonPath("$.data.customerVersion").value(0));
    }

    @Test void identityNormalizationUniquenessAndContactDuplicates() throws Exception {
        Cookie cookie = login(host("owner"));
        Map<String,Object> body = new HashMap<>(Map.of("fullName","First","phone","0901","email","a@example.test",
                "identityType","PASSPORT","identityNo","  ab1234  ","birthDate","2000-02-29"));
        UUID first = id(createResult(cookie, body).andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.identityNo").value("AB1234")).andReturn());
        body.put("fullName", "Second"); body.put("identityNo", "AB1234");
        createResult(cookie, body).andExpect(status().isConflict()).andExpect(jsonPath("$.fieldErrors.identityNo").exists());
        body.put("identityType", "CCCD");
        createResult(cookie, body).andExpect(status().isCreated());
        body.remove("identityType"); body.remove("identityNo");
        createResult(cookie, body).andExpect(status().isCreated());
        createResult(login(host("other")), Map.of("fullName","Third","identityType","PASSPORT","identityNo","ab1234"))
                .andExpect(status().isCreated());
        write(put(BASE+"/"+first), cookie, Map.of("fullName","First","identityType","PASSPORT","identityNo"," ab1234 ","version",0))
                .andExpect(status().isOk());
        assertEquals(4, jdbc.queryForObject("select count(*) from customers", Integer.class));
    }

    @Test void replacementClearsOptionalFieldsPreservesRelationsAndNoopVersion() throws Exception {
        Account owner = host("owner"); Cookie cookie = login(owner);
        UUID id = id(createResult(cookie, Map.of("fullName","Before","phone","0901","email","a@example.test",
                "identityType","CCCD","identityNo","123","address","old","note","old")).andReturn());
        UUID vehicle = vehicle(cookie, id, "CAR", "same");
        Account tenant = accounts.saveAndFlush(new Account("tenant",hash,AccountRole.CUSTOMER));
        jdbc.update("update customers set account_id=? where id=?",tenant.getId(),id);
        write(put(BASE+"/"+id),cookie,Map.of("fullName","After","version",0)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.version").value(1)).andExpect(jsonPath("$.data.phone").isEmpty())
                .andExpect(jsonPath("$.data.identityType").isEmpty()).andExpect(jsonPath("$.data.identityNo").isEmpty());
        assertEquals(tenant.getId(),jdbc.queryForObject("select account_id from customers where id=?",UUID.class,id));
        assertEquals(id,jdbc.queryForObject("select customer_id from vehicles where id=?",UUID.class,vehicle));
        write(put(BASE+"/"+id),cookie,Map.of("fullName"," After ","version",1)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.version").value(1));
        write(put(BASE+"/"+id),cookie,Map.of("fullName","After","version",0)).andExpect(status().isConflict());
        mvc.perform(get("/api/v1/profile").cookie(login(tenant))).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.fullName").value("After"));
    }

    @ParameterizedTest
    @CsvSource({
        "'{}',fullName",
        "'{\"fullName\":\"  \"}',fullName",
        "'{\"fullName\":12}',fullName",
        "'{\"fullName\":\"A\",\"email\":\"invalid\"}',email",
        "'{\"fullName\":\"A\",\"identityType\":\"CCCD\"}',identityNo",
        "'{\"fullName\":\"A\",\"identityNo\":\"123\"}',identityType",
        "'{\"fullName\":\"A\",\"identityType\":\"OTHER\"}',identityType",
        "'{\"fullName\":\"A\",\"birthDate\":\"2001-02-29\"}',birthDate",
        "'{\"fullName\":\"A\",\"birthDate\":\"2020-01-01T00:00:00\"}',birthDate",
        "'{\"fullName\":\"A\",\"birthDate\":123}',birthDate",
        "'{\"fullName\":\"A\",\"hostId\":\"fake\"}',hostId",
        "'{\"fullName\":\"A\",\"id\":\"fake\"}',id",
        "'{\"fullName\":\"A\",\"accountId\":null}',accountId",
        "'{\"fullName\":\"A\",\"version\":0}',version"
    })
    void invalidProfileNeverPersists(String body, String field) throws Exception {
        Cookie cookie = login(host("owner"));
        writeRaw(post(BASE),cookie,body).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(INVALID_DATA)).andExpect(jsonPath("$.fieldErrors."+field).exists());
        assertEquals(0, jdbc.queryForObject("select count(*) from customers", Integer.class));
    }

    @ParameterizedTest @ValueSource(strings={"fullName","phone","email","identityNo"})
    void boundedProfileFieldsAreValidated(String field) throws Exception {
        Cookie cookie = login(host("owner"));
        var body = new HashMap<String,Object>(Map.of("fullName","A"));
        body.put(field,"a".repeat(256));
        createResult(cookie,body).andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors."+field).exists());
    }

    @Test void listIsScopedPaginatedStableAndEscapesWildcards() throws Exception {
        Cookie cookie=login(host("owner"));
        for (var name:List.of("An","An","Bình","literal %_!")) createResult(cookie,Map.of("fullName",name)).andExpect(status().isCreated());
        createResult(cookie,Map.of("fullName","Contact","phone","090123","identityType","PASSPORT","identityNo","ab123")).andExpect(status().isCreated());
        createResult(login(host("other")),Map.of("fullName","An")).andExpect(status().isCreated());
        mvc.perform(get(BASE).cookie(cookie).param("page","0").param("size","2")).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(5)).andExpect(jsonPath("$.data.totalPages").value(3))
                .andExpect(jsonPath("$.data.content[0].fullName").value("An")).andExpect(jsonPath("$.data.content[1].fullName").value("An"));
        for(var q:List.of("bÌNH","090123","ab123","%_!"))
            mvc.perform(get(BASE).cookie(cookie).param("q",q)).andExpect(status().isOk()).andExpect(jsonPath("$.data.totalElements").value(1));
        for(var page:List.of("100","2147483647"))
            mvc.perform(get(BASE).cookie(cookie).param("page",page).param("size","100")).andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.content").isEmpty()).andExpect(jsonPath("$.data.totalElements").value(5))
                    .andExpect(jsonPath("$.data.first").value(false)).andExpect(jsonPath("$.data.last").value(true));
        mvc.perform(get(BASE).cookie(cookie).param("q","  ")).andExpect(status().isOk()).andExpect(jsonPath("$.data.totalElements").value(5));
        mvc.perform(get(BASE).cookie(cookie).param("page","2147483647").param("size","1"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.content").isEmpty()).andExpect(jsonPath("$.data.last").value(true));
    }

    @ParameterizedTest @CsvSource({"page,-1","page,no","size,0","size,101","size,1.5"})
    void invalidQueryHasFieldError(String field,String value) throws Exception {
        mvc.perform(get(BASE).cookie(login(host("owner"))).param(field,value)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors."+field).exists());
    }

    @ParameterizedTest @ValueSource(strings={"MOTORBIKE","CAR","BICYCLE","OTHER"})
    void vehicleTypesRequiredPlateAndIndependentVersions(String type) throws Exception {
        Cookie cookie=login(host("owner")); UUID customer=create(cookie,"Owner");
        UUID vehicle=vehicle(cookie,customer,type,"  59A-123  ");
        UUID other=vehicle(cookie,customer,"CAR","59A-123");
        detail(cookie,customer).andExpect(status().isOk()).andExpect(jsonPath("$.data.version").value(0));
        vehicleDetail(cookie,customer,vehicle).andExpect(status().isOk()).andExpect(jsonPath("$.data.plateNumber").value("59A-123"));
        updateVehicle(cookie,customer,vehicle,"New",0,0).andExpect(status().isOk()).andExpect(jsonPath("$.data.version").value(1));
        updateVehicle(cookie,customer,vehicle,"New",1,0).andExpect(status().isOk()).andExpect(jsonPath("$.data.version").value(1));
        updateVehicle(cookie,customer,vehicle,"Old",0,0).andExpect(status().isConflict()).andExpect(jsonPath("$.fieldErrors.version").exists());
        updateVehicle(cookie,customer,other,"Other",0,0).andExpect(status().isOk());
        write(put(BASE+"/"+customer),cookie,Map.of("fullName","Changed","version",0)).andExpect(status().isOk());
        updateVehicle(cookie,customer,vehicle,"Old",0,0).andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value(STALE)).andExpect(jsonPath("$.fieldErrors.customerVersion").exists());
        write(post(BASE+"/"+customer+"/vehicles"),cookie,Map.of("type","CAR","plateNumber","New","customerVersion",0))
                .andExpect(status().isConflict());
    }

    @ParameterizedTest @ValueSource(strings={
        "{}","{\"type\":\"BICYCLE\",\"customerVersion\":0}",
        "{\"type\":\"BOAT\",\"plateNumber\":\"A\",\"customerVersion\":0}",
        "{\"type\":1,\"plateNumber\":\"A\",\"customerVersion\":0}",
        "{\"type\":\"CAR\",\"plateNumber\":\" \",\"customerVersion\":0}",
        "{\"type\":\"CAR\",\"plateNumber\":\"A\",\"customerVersion\":\"0\"}",
        "{\"type\":\"CAR\",\"plateNumber\":\"A\",\"customerVersion\":0.0}",
        "{\"type\":\"CAR\",\"plateNumber\":\"A\",\"customerVersion\":-1}",
        "{\"type\":\"CAR\",\"plateNumber\":\"A\",\"customerVersion\":0,\"customerId\":\"fake\"}"
    })
    void invalidVehicleNeverPersists(String body) throws Exception {
        Cookie cookie=login(host("owner")); UUID id=create(cookie,"Owner");
        writeRaw(post(BASE+"/"+id+"/vehicles"),cookie,body).andExpect(status().isBadRequest());
        assertEquals(0,jdbc.queryForObject("select count(*) from vehicles",Integer.class));
    }

    @Test void ownershipIsCheckedForEveryRouteAndNeverUpserts() throws Exception {
        Cookie owner=login(host("owner")), foreign=login(host("other"));
        UUID own=create(owner,"Own"), other=create(foreign,"Other"), foreignVehicle=vehicle(foreign,other,"CAR","Same");
        for(var customer:List.of(other,UUID.randomUUID())) {
            detail(owner,customer).andExpect(status().isNotFound()).andExpect(jsonPath("$.message").value(NOT_FOUND));
            listVehicles(owner,customer).andExpect(status().isNotFound());
            write(put(BASE+"/"+customer),owner,Map.of("fullName","Probe","version",0)).andExpect(status().isNotFound());
            write(post(BASE+"/"+customer+"/vehicles"),owner,Map.of("type","CAR","plateNumber","A","customerVersion",0)).andExpect(status().isNotFound());
            vehicleDetail(owner,customer,foreignVehicle).andExpect(status().isNotFound()).andExpect(jsonPath("$.message").value(VEHICLE_NOT_FOUND));
            updateVehicle(owner,customer,foreignVehicle,"X",0,0).andExpect(status().isNotFound()).andExpect(jsonPath("$.message").value(VEHICLE_NOT_FOUND));
        }
        for(var vehicle:List.of(foreignVehicle,UUID.randomUUID())) {
            vehicleDetail(owner,own,vehicle).andExpect(status().isNotFound()).andExpect(jsonPath("$.message").value(VEHICLE_NOT_FOUND));
            updateVehicle(owner,own,vehicle,"Same",0,0).andExpect(status().isNotFound());
        }
        assertEquals(1,jdbc.queryForObject("select count(*) from vehicles",Integer.class));
    }

    @ParameterizedTest @EnumSource(value=AccountRole.class,names={"ADMIN","CUSTOMER"})
    void nonHostsAreRejectedByApiAndDirectService(AccountRole role) throws Exception {
        Account owner=host("owner");
        Account actor=accounts.saveAndFlush(new Account("actor",hash,role));
        if(role==AccountRole.CUSTOMER) jdbc.update("insert into customers(id,full_name,host_id,account_id) values(?,?,?,?)",
                UUID.randomUUID(),"Tenant",hosts.findByAccountId(owner.getId()).orElseThrow().getId(),actor.getId());
        Cookie cookie=login(actor);
        for(var route:List.of(get(BASE),get(BASE+"/bad"),post(BASE),put(BASE+"/bad"),
                get(BASE+"/bad/vehicles"),get(BASE+"/bad/vehicles/bad"),post(BASE+"/bad/vehicles"),put(BASE+"/bad/vehicles/bad")))
            writeRaw(route,cookie,"{}").andExpect(status().isForbidden()).andExpect(jsonPath("$.message").value(FORBIDDEN))
                    .andExpect(header().string("Cache-Control","no-store"));
        SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                new SessionIdentity(UUID.randomUUID(),new Principal(actor.getId(),role,null,null),"actor"),null,List.of()));
        assertEquals(403,assertThrows(CustomerFailure.class,()->customers.list(new CustomerSearchQuery(0,20,null))).getStatus().value());
    }

    @Test void invalidSessionsCsrfAndDirectInvocationAreEnforced() throws Exception {
        mvc.perform(get(BASE)).andExpect(status().isUnauthorized()).andExpect(header().string("Cache-Control","no-store"));
        writeRaw(post(BASE),null,"{}").andExpect(status().isUnauthorized());
        Account owner=host("owner"); Cookie cookie=login(owner); UUID customer=create(cookie,"A");
        mvc.perform(post(BASE).cookie(cookie).contentType(MediaType.APPLICATION_JSON).content("{}")).andExpect(status().isForbidden());
        identify(owner);
        assertNotNull(customers.get(customer));
        jdbc.update("update auth_sessions set revoked_at=? where account_id=?",java.sql.Timestamp.from(clock.instant()),owner.getId());
        assertEquals(401,assertThrows(CustomerFailure.class,()->customers.get(customer)).getStatus().value());
        detail(cookie,customer).andExpect(status().isUnauthorized());
        cookie=login(owner); clock.advance(Duration.ofMinutes(16)); detail(cookie,customer).andExpect(status().isUnauthorized());
    }

    @Test void readFailureIs500NotEmptyAndDoesNotExposeInternalDetails() throws Exception {
        Cookie cookie=login(host("owner"));
        doThrow(new IllegalStateException("private SQL")).when(customerRepository).search(any(),any(),any());
        mvc.perform(get(BASE).cookie(cookie)).andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.message").value(LIST_FAILURE)).andExpect(jsonPath("$.fieldErrors").isEmpty())
                .andExpect(header().string("Cache-Control","no-store"));
    }

    @ParameterizedTest @ValueSource(strings={"null","-1","0.0","\"0\"","9223372036854775808"})
    void updateRejectsInvalidVersionTypesAndRanges(String version) throws Exception {
        Cookie cookie=login(host("owner")); UUID customer=create(cookie,"A"),vehicle=vehicle(cookie,customer,"CAR","A");
        writeRaw(put(BASE+"/"+customer),cookie,"{\"fullName\":\"B\",\"version\":"+version+"}")
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors.version").exists());
        writeRaw(put(BASE+"/"+customer+"/vehicles/"+vehicle),cookie,
                "{\"type\":\"CAR\",\"plateNumber\":\"B\",\"customerVersion\":0,\"version\":"+version+"}")
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors.version").exists());
        detail(cookie,customer).andExpect(status().isOk()).andExpect(jsonPath("$.data.version").value(0));
    }

    @Test void longQueryPlateMalformedIdsAndVehicleNoteReplacement() throws Exception {
        Cookie cookie=login(host("owner")); UUID customer=create(cookie,"A");
        mvc.perform(get(BASE).cookie(cookie).param("q","a".repeat(201))).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.q").exists());
        mvc.perform(get(BASE+"/invalid").cookie(cookie)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.customerId").exists());
        mvc.perform(get(BASE+"/"+customer+"/vehicles/invalid").cookie(cookie)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.vehicleId").exists());
        write(post(BASE+"/"+customer+"/vehicles"),cookie,Map.of("type","CAR","plateNumber","A".repeat(256),"customerVersion",0))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors.plateNumber").exists());
        UUID vehicle=id(write(post(BASE+"/"+customer+"/vehicles"),cookie,
                Map.of("type","CAR","plateNumber","A","note","Before","customerVersion",0)).andExpect(status().isCreated()).andReturn());
        updateVehicle(cookie,customer,vehicle,"A",0,0).andExpect(status().isOk()).andExpect(jsonPath("$.data.note").isEmpty());
        write(put(BASE+"/"+customer),cookie,Map.of("fullName","A")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.version").exists());
    }

    @Test void openApiDocumentsAllEightOperationsAndErrorSchema() throws Exception {
        var document=json.readTree(mvc.perform(get("/v3/api-docs")).andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        var paths=document.get("paths");
        for(var operation:List.of(new String[]{BASE,"get"},new String[]{BASE,"post"},
                new String[]{BASE+"/{customerId}","get"},new String[]{BASE+"/{customerId}","put"},
                new String[]{BASE+"/{customerId}/vehicles","get"},new String[]{BASE+"/{customerId}/vehicles","post"},
                new String[]{BASE+"/{customerId}/vehicles/{vehicleId}","get"},new String[]{BASE+"/{customerId}/vehicles/{vehicleId}","put"})) {
            var schema=paths.get(operation[0]).get(operation[1]);
            assertNotNull(schema);
            assertTrue(schema.get("responses").get("500").toString().contains("ErrorResponse"));
            assertTrue(schema.get("security").toString().contains("accessCookie"));
            if(!operation[1].equals("get")) assertTrue(schema.get("security").toString().contains("csrfHeader"));
        }
    }

    Account host(String name) {
        int number=++hostNumber;
        return new TransactionTemplate(transactions).execute(s->creator.create(name+"@example.test",name,
                "+8490000"+String.format("%05d",number),hash));
    }
    Cookie login(Account actor) throws Exception {
        return AuthApiTest.cookie(write(post("/api/v1/auth/login"),null,Map.of("loginName",actor.getLoginName(),"password",PASSWORD))
                .andExpect(status().isOk()).andReturn(),"crm_access");
    }
    void identify(Account owner) {
        var hostId=hosts.findByAccountId(owner.getId()).orElseThrow().getId();
        UUID session=jdbc.queryForObject("select id from auth_sessions where account_id=? and revoked_at is null",UUID.class,owner.getId());
        SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                new SessionIdentity(session,new Principal(owner.getId(),AccountRole.HOST,hostId,null),owner.getLoginName()),null,List.of()));
    }
    ResultActions writeRaw(MockHttpServletRequestBuilder route,Cookie cookie,String body) throws Exception {
        var request=CsrfTestClient.protect(mvc,route).contentType(MediaType.APPLICATION_JSON).content(body);
        return mvc.perform(cookie==null?request:request.cookie(cookie));
    }
    ResultActions write(MockHttpServletRequestBuilder route,Cookie cookie,Object body) throws Exception { return writeRaw(route,cookie,json.writeValueAsString(body)); }
    ResultActions createResult(Cookie cookie,Object body) throws Exception { return write(post(BASE),cookie,body); }
    UUID create(Cookie cookie,String name) throws Exception { return id(createResult(cookie,Map.of("fullName",name)).andExpect(status().isCreated()).andReturn()); }
    ResultActions detail(Cookie cookie,UUID id) throws Exception { return mvc.perform(get(BASE+"/"+id).cookie(cookie)); }
    ResultActions listVehicles(Cookie cookie,UUID id) throws Exception { return mvc.perform(get(BASE+"/"+id+"/vehicles").cookie(cookie)); }
    ResultActions vehicleDetail(Cookie cookie,UUID customer,UUID vehicle) throws Exception { return mvc.perform(get(BASE+"/"+customer+"/vehicles/"+vehicle).cookie(cookie)); }
    UUID vehicle(Cookie cookie,UUID customer,String type,String plate) throws Exception {
        var result=write(post(BASE+"/"+customer+"/vehicles"),cookie,Map.of("type",type,"plateNumber",plate,"customerVersion",0)).andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.customerVersion").value(0)).andExpect(header().string("Cache-Control","no-store")).andReturn();
        assertTrue(result.getResponse().getHeader("Location").endsWith(BASE+"/"+customer+"/vehicles/"+id(result)));
        return id(result);
    }
    ResultActions updateVehicle(Cookie cookie,UUID customer,UUID vehicle,String plate,long version,long customerVersion) throws Exception {
        return write(put(BASE+"/"+customer+"/vehicles/"+vehicle),cookie,Map.of("type","CAR","plateNumber",plate,"version",version,"customerVersion",customerVersion));
    }
    JsonNode data(MvcResult result) throws Exception { return json.readTree(result.getResponse().getContentAsString()).get("data"); }
    UUID id(MvcResult result) throws Exception { return UUID.fromString(data(result).get("id").asText()); }
}

