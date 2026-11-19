package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller;

import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.*;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.auth.AuthTestConfiguration;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.*;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.FundingRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.PaymentInstructions;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.PaymentInstructionsFactory;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.PaymentPolicyFailure;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.PaymentPolicyStore;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.RoomPaymentPolicy;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties="uc40.api-tests=true") @AutoConfigureMockMvc
@Import(AuthTestConfiguration.class)
public class PaymentPolicyApiTest {
    @Autowired protected MockMvc mvc;
    @Autowired protected JdbcTemplate jdbc;
    @Autowired protected ObjectMapper json;
    @Autowired protected SessionService sessions;
    @MockitoBean ProfileImageStorageService images;
    @MockitoSpyBean protected FundingRepository repository;
    @MockitoSpyBean protected PaymentPolicyStore policyStore;
    @Autowired protected PaymentInstructionsFactory instructions;
    @Autowired protected org.springframework.security.oauth2.jwt.JwtDecoder decoder;
    @Autowired protected org.springframework.transaction.PlatformTransactionManager transactions;
    protected UUID host,account;
    protected Cookie cookie;
    protected static final String BASE="/api/v1/funding-sources";
    protected static final String BANK="{\"bankCode\":\"VCB\",\"accountNumber\":\"00123456\",\"accountHolder\":\"Nguyễn Văn An\"}";

    @BeforeEach void fixture() throws Exception {
        reset(repository, policyStore);
        if(postgres()) jdbc.execute("truncate accounts cascade");
        else {
            for(String table:List.of("room_payment_policies","payments","cash_entries","bank_transfers","funding_sources",
                    "rooms","floors","buildings","areas","auth_sessions","customers","hosts","accounts")) jdbc.update("delete from "+table);
            if(jdbc.queryForObject("select count(*) from supported_banks",Integer.class)==0)
                for(String code:List.of("VCB","MB")) jdbc.update("insert into supported_banks(bank_code,name,reference_url) values(?,?,?)",code,code,"https://api.vietqr.io/v2/banks");
        }
        account=account("HOST"); host=host(account);cookie=cookie(account);
    }
    protected boolean postgres() throws Exception {try(var c=jdbc.getDataSource().getConnection()) {return c.getMetaData().getDatabaseProductName().equals("PostgreSQL");}}
    protected UUID account(String role) {
        var id=UUID.randomUUID();String login=id.toString();
        jdbc.update("insert into accounts(id,login_name,login_name_norm,password_hash,role,status,created_at) values(?,?,?,'unused',?,'ACTIVE',?)",
                id,login,login,role,Timestamp.from(Instant.now()));return id;
    }
    protected UUID host(UUID actor) {
        var id=UUID.randomUUID();jdbc.update("insert into hosts(id,account_id,business_name,business_phone,business_email) values(?,?,'Host',?,?)",
                id,actor,String.format("+849%08d",Math.floorMod(actor.hashCode(),100_000_000)),actor+"@example.com");return id;
    }
    protected Cookie cookie(UUID actor) {return new Cookie("crm_access",sessions.create(actor).accessToken());}
    protected ResultActions write(MockHttpServletRequestBuilder route,String body) throws Exception {return write(route,body,cookie);}
    protected ResultActions write(MockHttpServletRequestBuilder route,String body,Cookie actor) throws Exception {
        var csrf=mvc.perform(get("/api/v1/auth/csrf")).andExpect(status().isOk()).andReturn();
        var node=data(csrf);var csrfCookie=csrf.getResponse().getCookie("crm_csrf");
        return mvc.perform(route.cookie(actor,csrfCookie).header("X-CSRF-TOKEN",node.get("token").asText()).contentType(MediaType.APPLICATION_JSON).content(body));
    }
    protected JsonNode data(MvcResult result) throws Exception {return json.readTree(result.getResponse().getContentAsString()).get("data");}
    protected UUID create(boolean bank) throws Exception {return create(bank,bank?"Ngân hàng":"Quỹ tiền mặt",cookie);}
    protected UUID create(boolean bank,String name,Cookie actor) throws Exception {
        String body="{\"name\":\""+name+"\",\"type\":\""+(bank?"BANK":"CASH")+"\""+(bank?",\"bankDetails\":"+BANK:"")+"}";
        return UUID.fromString(data(write(post(BASE),body,actor).andExpect(status().isCreated()).andReturn()).get("id").asText());
    }
    protected JsonNode impact(UUID id) throws Exception {return data(mvc.perform(get(BASE+"/"+id+"/deactivation-impact").cookie(cookie)).andExpect(status().isOk()).andReturn());}
    protected ResultActions deactivate(UUID id,JsonNode impact) throws Exception {
        return write(patch(BASE+"/"+id+"/status"),json.writeValueAsString(Map.of("active",false,"confirmed",true,"version",impact.get("version").asLong(),"confirmationToken",impact.get("confirmationToken").asText())));
    }
    protected void history(String table,UUID source) {
        var id=UUID.randomUUID();var now=Timestamp.from(Instant.now());
        if(table.equals("payments")) jdbc.update("insert into payments(id,host_id,source_id,amount,method,status,paid_at) values(?,?,?,100,'BANK_TRANSFER','VOIDED',?)",id,host,source,now);
        if(table.equals("cash_entries")) jdbc.update("insert into cash_entries(id,host_id,source_id,amount,direction,origin,affects_profit,occurred_at,recorded_at) values(?,?,?,100,'OUT','REVERSAL',false,?,?)",id,host,source,now,now);
        if(table.equals("bank_transfers")) jdbc.update("insert into bank_transfers(id,host_id,source_id,amount,external_id,provider,direction,status,occurred_at,received_at) values(?,?,?,100,?,'test','OUT','NEEDS_REVIEW',?,?)",id,host,source,id.toString(),now,now);
    }

    protected UUID building(UUID owner) {
        UUID area=UUID.randomUUID(), building=UUID.randomUUID(); var now=Timestamp.from(Instant.now());
        jdbc.update("insert into areas(id,host_id,name,active,created_at,updated_at) values(?,?,'Area',true,?,?)",area,owner,now,now);
        jdbc.update("insert into buildings(id,area_id,name,active,created_at,updated_at) values(?,?,'Building',true,?,?)",building,area,now,now);
        return building;
    }
    protected UUID room(UUID building, String code) {
        UUID floor=UUID.randomUUID(), room=UUID.randomUUID(); var now=Timestamp.from(Instant.now());
        jdbc.update("insert into floors(id,building_id,name,level,created_at,updated_at) values(?,?,'Floor',?,?,?)",floor,building,jdbc.queryForObject("select coalesce(max(level),0)+1 from floors where building_id=?",Integer.class,building),now,now);
        jdbc.update("insert into rooms(id,floor_id,code,name,area,default_rent,default_deposit,maintenance,created_at,updated_at) values(?,?,?,'Room',20,1000000,0,false,?,?)",room,floor,code,now,now);
        return room;
    }
    protected static String route(UUID room) {return "/api/v1/rooms/"+room+"/payment-policy";}
    protected String configuration(UUID cash, UUID bank, Long version) throws Exception {
        var body=new LinkedHashMap<String,Object>();
        body.put("allowCash",cash!=null);body.put("allowTransfer",bank!=null);
        body.put("cashDefaultId",cash);body.put("bankDefaultId",bank);body.put("version",version);
        return json.writeValueAsString(body);
    }
    protected ResultActions savePolicy(UUID room, UUID cash, UUID bank, Long version) throws Exception {
        return write(put(route(room)),configuration(cash,bank,version));
    }
    protected ResultActions apply(UUID source, boolean all, List<UUID> ids, long version) throws Exception {
        return write(post(route(source)+"/applications"),json.writeValueAsString(Map.of("applyToAll",all,"roomIds",ids,"sourcePolicyVersion",version,"confirmed",true)));
    }
    @Test void getUnconfiguredAndCancellationNeverWrite() throws Exception {
        var room=room(building(host),"101");
        for(int i=0;i<2;i++) mvc.perform(get(route(room)).cookie(cookie)).andExpect(status().isOk())
                .andExpect(header().string("Cache-Control","no-store")).andExpect(jsonPath("$.data.configured").value(false))
                .andExpect(jsonPath("$.data.policy").value(org.hamcrest.Matchers.nullValue()))
                .andExpect(jsonPath("$.data.version").value(org.hamcrest.Matchers.nullValue()));
        assertEquals(0,jdbc.queryForObject("select count(*) from room_payment_policies",Integer.class));
    }
    @Test void createBothThenCashThenBankClearsDisabledDefaultsAndRejectsStaleVersions() throws Exception {
        var room=room(building(host),"101");var cash=create(false);var bank=create(true);
        savePolicy(room,cash,bank,null).andExpect(status().isOk()).andExpect(jsonPath("$.data.version").value(0));
        var cashOnly=json.readTree(configuration(cash,null,0L));((tools.jackson.databind.node.ObjectNode)cashOnly).put("bankDefaultId",bank.toString());
        write(put(route(room)),json.writeValueAsString(cashOnly)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.policy.bankDefault").value(org.hamcrest.Matchers.nullValue())).andExpect(jsonPath("$.data.version").value(1));
        savePolicy(room,null,bank,1L).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.policy.cashDefault").value(org.hamcrest.Matchers.nullValue())).andExpect(jsonPath("$.data.version").value(2));
        savePolicy(room,cash,bank,1L).andExpect(status().isConflict());
        savePolicy(room,cash,bank,null).andExpect(status().isConflict());
        savePolicy(room,cash,bank,2L).andExpect(status().isOk());
        mvc.perform(get(route(room)).cookie(cookie)).andExpect(status().isOk()).andExpect(jsonPath("$.data.policy.cashDefault.id").value(cash.toString()));
    }
    @ParameterizedTest @ValueSource(strings={
        "{}","null","[]",
        "{\"allowCash\":\"true\",\"allowTransfer\":false}",
        "{\"allowCash\":1,\"allowTransfer\":false}",
        "{\"allowCash\":null,\"allowTransfer\":true}",
        "{\"allowCash\":true}",
        "{\"allowCash\":true,\"allowTransfer\":false,\"version\":-1}",
        "{\"allowCash\":true,\"allowTransfer\":false,\"version\":0.5}",
        "{\"allowCash\":true,\"allowTransfer\":false,\"cashDefaultId\":\"bad\"}",
        "{\"allowCash\":true,\"allowTransfer\":false,\"hostId\":\"untrusted\"}"})
    void malformedRequestsNeverWrite(String body) throws Exception {
        var room=room(building(host),"101");
        write(put(route(room)),body).andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors").isNotEmpty());
        assertEquals(0,jdbc.queryForObject("select count(*) from room_payment_policies",Integer.class));
    }
    @Test void methodsAndMissingDefaultsUseExactMessages() throws Exception {
        var room=room(building(host),"101");
        savePolicy(room,null,null,null).andExpect(status().isBadRequest()).andExpect(jsonPath("$.message").value(PaymentPolicyFailure.METHODS_REQUIRED));
        write(put(route(room)),"{\"allowCash\":true,\"allowTransfer\":false}").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(PaymentPolicyFailure.DEFAULT_REQUIRED)).andExpect(jsonPath("$.fieldErrors.cashDefaultId").exists());
        write(put(route(room)),"{\"allowCash\":false,\"allowTransfer\":true}").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.bankDefaultId").exists());
    }
    @Test void wrongTypeMissingInactiveAndForeignSourcesRejectedWithoutOwnerDisclosure() throws Exception {
        var room=room(building(host),"101");var bank=create(true);var cash=create(false);
        savePolicy(room,bank,null,null).andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors.cashDefaultId").value("Nguồn mặc định phải có loại CASH."));
        savePolicy(room,null,cash,null).andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors.bankDefaultId").exists());
        var missing=savePolicy(room,UUID.randomUUID(),null,null).andExpect(status().isBadRequest()).andReturn().getResponse().getContentAsString();
        var other=account("HOST");host(other);var foreign=create(false,"Other",cookie(other));
        var denied=savePolicy(room,foreign,null,null).andExpect(status().isBadRequest()).andReturn();
        assertEquals(json.readTree(missing).get("message"),json.readTree(denied.getResponse().getContentAsString()).get("message"));
        savePolicy(room,cash,null,null).andExpect(status().isOk());deactivate(cash,impact(cash)).andExpect(status().isOk());
        mvc.perform(get(route(room)).cookie(cookie)).andExpect(status().isOk()).andExpect(jsonPath("$.data.policy.cashDefault.active").value(false));
        savePolicy(room,cash,null,0L).andExpect(status().isBadRequest()).andExpect(jsonPath("$.message").value(PaymentPolicyFailure.INACTIVE));
    }
    @Test void securityEnforcesSessionRoleCsrfAndRoomOwnership() throws Exception {
        var room=room(building(host),"101");
        mvc.perform(get(route(room))).andExpect(status().isUnauthorized());
        mvc.perform(put(route(room)).cookie(cookie).contentType(MediaType.APPLICATION_JSON).content("{}")).andExpect(status().isForbidden());
        var admin=cookie(account("ADMIN"));
        mvc.perform(get(route(room)).cookie(admin)).andExpect(status().isForbidden());
        write(post(route(room)+"/applications"),"{}",admin).andExpect(status().isForbidden());
        var other=host(account("HOST"));var foreign=room(building(other),"102");
        mvc.perform(get(route(foreign)).cookie(cookie)).andExpect(status().isNotFound());
        write(put(route(foreign)),"{\"allowCash\":true,\"allowTransfer\":false}").andExpect(status().isNotFound());
        mvc.perform(get(route(foreign)+"/applicable-rooms").cookie(cookie)).andExpect(status().isNotFound());
        jdbc.update("update auth_sessions set revoked_at=? where account_id=?",Timestamp.from(Instant.now()),account);
        mvc.perform(get(route(room)).cookie(cookie)).andExpect(status().isUnauthorized());
    }
    @Test void selectedAndAllTargetsCopySavedPolicyAndPreserveSource() throws Exception {
        var building=building(host);var source=room(building,"101");var one=room(building,"102");var two=room(building,"103");
        var outside=room(building(host),"104");var cash=create(false);var bank=create(true);
        savePolicy(source,cash,bank,null).andExpect(status().isOk());savePolicy(one,cash,null,null).andExpect(status().isOk());
        mvc.perform(get(route(source)+"/applicable-rooms").cookie(cookie)).andExpect(status().isOk()).andExpect(jsonPath("$.data.length()").value(2))
                .andExpect(jsonPath("$.data[0].roomId").value(one.toString())).andExpect(jsonPath("$.data[1].roomId").value(two.toString()));
        apply(source,false,List.of(one,one),0).andExpect(status().isOk()).andExpect(jsonPath("$.data.count").value(1));
        apply(source,true,List.of(),0).andExpect(status().isOk()).andExpect(jsonPath("$.data.count").value(2));
        mvc.perform(get(route(two)).cookie(cookie)).andExpect(status().isOk()).andExpect(jsonPath("$.data.policy.bankDefault.id").value(bank.toString()));
        mvc.perform(get(route(outside)).cookie(cookie)).andExpect(status().isOk()).andExpect(jsonPath("$.data.configured").value(false));
        assertEquals(0,jdbc.queryForObject("select version from room_payment_policies where room_id=?",Long.class,source));
    }
    @ParameterizedTest @ValueSource(strings={
        "{\"applyToAll\":false,\"confirmed\":true,\"sourcePolicyVersion\":0}",
        "{\"applyToAll\":true,\"confirmed\":false,\"sourcePolicyVersion\":0}",
        "{\"applyToAll\":true,\"sourcePolicyVersion\":0}",
        "{\"applyToAll\":true,\"confirmed\":true}",
        "{\"applyToAll\":\"true\",\"confirmed\":true,\"sourcePolicyVersion\":0}",
        "{\"applyToAll\":true,\"confirmed\":true,\"sourcePolicyVersion\":0,\"roomIds\":null}",
        "{\"applyToAll\":true,\"confirmed\":true,\"sourcePolicyVersion\":0,\"allowCash\":true}"})
    void invalidApplicationRequests(String body) throws Exception {
        var source=room(building(host),"101");
        write(post(route(source)+"/applications"),body).andExpect(status().isBadRequest());
        assertEquals(0,jdbc.queryForObject("select count(*) from room_payment_policies",Integer.class));
    }
    @Test void invalidTargetsAndSourceVersionsNeverPartiallyApply() throws Exception {
        var building=building(host);var source=room(building,"101");var valid=room(building,"102");
        var wrongBuilding=room(building(host),"103");var foreign=room(building(host(account("HOST"))),"104");var cash=create(false);var bank=create(true);
        apply(source,false,List.of(valid),0).andExpect(status().isBadRequest());
        savePolicy(source,cash,null,null).andExpect(status().isOk());
        apply(source,false,List.of(),0).andExpect(status().isBadRequest()).andExpect(jsonPath("$.message").value(PaymentPolicyFailure.TARGETS_REQUIRED));
        apply(source,false,List.of(source),0).andExpect(status().isBadRequest());
        apply(source,true,List.of(valid),0).andExpect(status().isBadRequest());
        apply(source,false,List.of(valid,wrongBuilding),0).andExpect(status().isBadRequest());
        apply(source,false,List.of(valid,foreign),0).andExpect(status().isNotFound());
        apply(source,false,List.of(valid,UUID.randomUUID()),0).andExpect(status().isNotFound());
        savePolicy(source,null,bank,0L).andExpect(status().isOk());
        apply(source,false,List.of(valid),0).andExpect(status().isConflict());
        deactivate(bank,impact(bank)).andExpect(status().isOk());
        apply(source,false,List.of(valid),1).andExpect(status().isBadRequest()).andExpect(jsonPath("$.message").value(PaymentPolicyFailure.INACTIVE));
        assertEquals(1,jdbc.queryForObject("select count(*) from room_payment_policies",Integer.class));
    }
    @Test void newPolicyRejectsNonNullVersionAndDisabledMalformedDefaultIsIgnored() throws Exception {
        var room=room(building(host),"101");var cash=create(false);
        savePolicy(room,cash,null,0L).andExpect(status().isConflict());
        var body=(tools.jackson.databind.node.ObjectNode)json.readTree(configuration(cash,null,null));
        body.put("bankDefaultId","stale-client-value");
        write(put(route(room)),json.writeValueAsString(body)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.policy.bankDefault").value(org.hamcrest.Matchers.nullValue()));
    }
    @Test void copyingReplacesInactiveDefaultsOnTargets() throws Exception {
        var b=building(host);var source=room(b,"101");var target=room(b,"102");
        var cash=create(false);var bank=create(true);
        savePolicy(source,cash,null,null).andExpect(status().isOk());savePolicy(target,null,bank,null).andExpect(status().isOk());
        deactivate(bank,impact(bank)).andExpect(status().isOk());
        apply(source,false,List.of(target),0).andExpect(status().isOk());
        mvc.perform(get(route(target)).cookie(cookie)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.policy.cashDefault.id").value(cash.toString()))
                .andExpect(jsonPath("$.data.policy.bankDefault").value(org.hamcrest.Matchers.nullValue()));
    }
    @Test void applyAllWithNoTargetsReturnsZero() throws Exception {
        var source=room(building(host),"101");savePolicy(source,create(false),null,null).andExpect(status().isOk());
        apply(source,true,List.of(),0).andExpect(status().isOk()).andExpect(jsonPath("$.data.count").value(0));
    }
    @Test void storageFailureAfterSecondTargetFlushRollsBackWholeBatch() throws Exception {
        var b=building(host);var source=room(b,"101");var existing=room(b,"102");room(b,"103");
        savePolicy(source,create(false),null,null).andExpect(status().isOk());
        savePolicy(existing,null,create(true),null).andExpect(status().isOk());
        var before=jdbc.queryForList("select * from room_payment_policies order by room_id");
        var writes=new java.util.concurrent.atomic.AtomicInteger();
        doAnswer(invocation->{invocation.callRealMethod();if(writes.incrementAndGet()==2) throw new org.springframework.dao.DataAccessResourceFailureException("secret injected error");return null;})
                .when(policyStore).save(any(),anyBoolean());
        apply(source,true,List.of(),0).andExpect(status().isInternalServerError()).andExpect(jsonPath("$.message").value("Không thể lưu hoặc truy xuất dữ liệu. Vui lòng thử lại sau."));
        assertEquals(before,jdbc.queryForList("select * from room_payment_policies order by room_id"));
    }
    @ParameterizedTest @ValueSource(booleans={false,true})
    void jpaLockFailuresAreConflictAndRollback(boolean pessimistic) throws Exception {
        var room=room(building(host),"101");var cash=create(false);
        doAnswer(invocation->{invocation.callRealMethod();if(pessimistic) throw new org.springframework.dao.PessimisticLockingFailureException("injected");
            throw new org.springframework.orm.ObjectOptimisticLockingFailureException(RoomPaymentPolicy.class,room);})
                .when(policyStore).save(any(),anyBoolean());
        savePolicy(room,cash,null,null).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("PAYMENT_POLICY_VERSION_STALE"));
        assertEquals(0,jdbc.queryForObject("select count(*) from room_payment_policies",Integer.class));
    }
    protected PaymentInstructions snapshot(UUID room) {
        return new org.springframework.transaction.support.TransactionTemplate(transactions).execute(tx->{

            // The API uses the same trusted session principal; obtain it through SessionService.
            var token=cookie.getValue();
            var identity=sessions.authenticate(decoder.decode(token));
            org.springframework.security.core.context.SecurityContextHolder.getContext().setAuthentication(
                org.springframework.security.authentication.UsernamePasswordAuthenticationToken.authenticated(identity,null,
                    List.of(new org.springframework.security.core.authority.SimpleGrantedAuthority("ROLE_HOST"))));
            try{return instructions.create(room);}finally{org.springframework.security.core.context.SecurityContextHolder.clearContext();}
        });
    }
    @Test void snapshotsAreIndependentAndNewSnapshotsReflectCurrentConfiguration() throws Exception {
        var room=room(building(host),"101");var bank=create(true);var cash=create(false);
        savePolicy(room,cash,bank,null).andExpect(status().isOk());
        var old=snapshot(room);assertEquals("00123456",old.bankRecipient().accountNumber());
        write(patch(BASE+"/"+bank),"{\"bankDetails\":{\"bankCode\":\"MB\",\"accountNumber\":\"00987654\",\"accountHolder\":\"New holder\"},\"version\":0}").andExpect(status().isOk());
        var current=snapshot(room);assertEquals("00987654",current.bankRecipient().accountNumber());assertEquals("00123456",old.bankRecipient().accountNumber());
        assertEquals("VCB",old.bankRecipient().bankCode());assertEquals("MB",current.bankRecipient().bankCode());
        savePolicy(room,cash,null,0L).andExpect(status().isOk());
        assertNull(snapshot(room).bankRecipient());assertTrue(old.allowTransfer());assertNotNull(old.bankRecipient());
    }
    @Test void snapshotRequiresCallerTransactionAndValidCurrentPolicy() throws Exception {
        var room=room(building(host),"101");
        assertThrows(org.springframework.transaction.IllegalTransactionStateException.class,()->instructions.create(room));
        assertThrows(PaymentPolicyFailure.class,()->snapshot(room));
        var cash=create(false);savePolicy(room,cash,null,null).andExpect(status().isOk());
        deactivate(cash,impact(cash)).andExpect(status().isOk());
        assertThrows(PaymentPolicyFailure.class,()->snapshot(room));
    }
    @Test void openApiDocumentsFourOperationsExamplesAndSecurity() throws Exception {
        var result=mvc.perform(get("/v3/api-docs")).andExpect(status().isOk()).andReturn();
        var paths=json.readTree(result.getResponse().getContentAsString()).get("paths");
        String path="/api/v1/rooms/{roomId}/payment-policy";
        assertNotNull(paths.get(path).get("get"));
        assertEquals(3,paths.get(path).get("put").get("requestBody").get("content").get("application/json").get("examples").size());
        assertNotNull(paths.get(path+"/applicable-rooms"));assertNotNull(paths.get(path+"/applications").get("post").get("security"));
    }
}
