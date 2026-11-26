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
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.FundingSource;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties="uc40.api-tests=true") @AutoConfigureMockMvc
@Import(AuthTestConfiguration.class)
public class FundingSourceApiTest {
    @Autowired protected MockMvc mvc;
    @Autowired protected JdbcTemplate jdbc;
    @Autowired protected ObjectMapper json;
    @Autowired protected SessionService sessions;
    @Autowired org.springframework.core.env.Environment environment;
    @MockitoBean ProfileImageStorageService images;
    @MockitoSpyBean protected FundingRepository repository;
    protected UUID host,account;
    protected Cookie cookie;
    protected static final String BASE="/api/v1/funding-sources";
    protected static final String BANK="{\"bankCode\":\"VCB\",\"accountNumber\":\"00123456\",\"accountHolder\":\"Nguyễn Văn An\"}";

    @BeforeEach void fixture() throws Exception {
        reset(repository);
        if(postgres()) jdbc.execute("truncate accounts cascade");
        else {
            for(String table:List.of("room_payment_policies","payments","cash_entries","bank_transfers","funding_sources",
                    "auth_sessions","customers","hosts","accounts")) jdbc.update("delete from "+table);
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
    @Test void automaticPaymentReflectsWhetherProviderWasConfigured() throws Exception {
        var id = create(true);
        boolean mockEnabled = environment.getProperty("app.uc41.mock.enabled", Boolean.class, false);
        String route = BASE + "/" + id + "/automatic-payment";
        mvc.perform(get(route).cookie(cookie)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.eligibility").value(mockEnabled ? "SUPPORTED" : "UNAVAILABLE"));
        if (!mockEnabled) {
            write(post(route + "/sessions"), "{\"confirmed\":true}")
                    .andExpect(status().isServiceUnavailable())
                    .andExpect(jsonPath("$.code").value("UC41_PROVIDER_UNAVAILABLE"));
        }
    }
    @Test void createsBothTypesWithTrustedDefaultsAndLocation() throws Exception {
        var response=write(post(BASE),"{\"name\":\"  Quỹ thu ngân  \",\"type\":\"CASH\"}").andExpect(status().isCreated())
                .andExpect(header().string("Cache-Control","no-store")).andExpect(jsonPath("$.data.name").value("Quỹ thu ngân"))
                .andExpect(jsonPath("$.data.active").value(true)).andExpect(jsonPath("$.data.hasTransactions").value(false))
                .andExpect(jsonPath("$.data.bankDetails").value(org.hamcrest.Matchers.nullValue())).andReturn();
        assertTrue(response.getResponse().getHeader("Location").endsWith(data(response).get("id").asText()));
        var id=create(true);
        mvc.perform(get(BASE+"/"+id).cookie(cookie)).andExpect(status().isOk()).andExpect(jsonPath("$.data.canEditBankDetails").value(true))
                .andExpect(jsonPath("$.data.bankDetails.accountNumber").value("00123456"));
        assertEquals(host,jdbc.queryForObject("select host_id from funding_sources where id=?",UUID.class,id));
    }
    @Test void listFiltersAndBankCatalogAreScopedReadOnly() throws Exception {
        create(true);var cash=create(false);deactivate(cash,impact(cash)).andExpect(status().isOk());
        var otherAccount=account("HOST");host(otherAccount);create(false,"Other",cookie(otherAccount));
        mvc.perform(get(BASE).cookie(cookie)).andExpect(status().isOk()).andExpect(jsonPath("$.data.length()").value(2));
        mvc.perform(get(BASE).param("type","BANK").param("active","true").cookie(cookie)).andExpect(status().isOk()).andExpect(jsonPath("$.data.length()").value(1));
        mvc.perform(get(BASE).param("active","invalid").cookie(cookie)).andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/banks").cookie(cookie)).andExpect(status().isOk()).andExpect(jsonPath("$.data[0].bankCode").exists());
    }
    @ParameterizedTest @ValueSource(strings={"{\"name\":\"bank\",\"type\":\"BANK\"}",
        "{\"name\":\"cash\",\"type\":\"CASH\",\"bankDetails\":{\"bankCode\":\"VCB\",\"accountNumber\":\"123456\",\"accountHolder\":\"A\"}}",
        "{\"name\":\"bank\",\"type\":\"BANK\",\"bankDetails\":{\"bankCode\":\"NO_BANK\",\"accountNumber\":\"123456\",\"accountHolder\":\"A\"}}"})
    void invalidBankCombinationsDoNotWrite(String body) throws Exception {
        write(post(BASE),body).andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors").isNotEmpty());
        assertEquals(0,jdbc.queryForObject("select count(*) from funding_sources",Integer.class));
    }
    @Test void duplicatesIncludeInactiveSourcesButDifferentHostsAreIndependent() throws Exception {
        var id=create(true);deactivate(id,impact(id)).andExpect(status().isOk());
        write(post(BASE),"{\"name\":\" ngân HÀNG \",\"type\":\"CASH\"}").andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("FUNDING_NAME_DUPLICATE"));
        write(post(BASE),"{\"name\":\"Different\",\"type\":\"BANK\",\"bankDetails\":"+BANK+"}").andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("FUNDING_BANK_ACCOUNT_DUPLICATE"));
        var other=account("HOST");host(other);create(true,"Ngân hàng",cookie(other));
    }
    @Test void updateAllowsBankChangesBeforeHistoryAndDoesNotConflictWithItself() throws Exception {
        var id=create(true);
        write(patch(BASE+"/"+id),"{\"name\":\"Ngân hàng\",\"bankDetails\":"+BANK+",\"version\":0}").andExpect(status().isOk()).andExpect(jsonPath("$.data.version").value(1));
        write(patch(BASE+"/"+id),"{\"bankDetails\":{\"bankCode\":\"MB\",\"accountNumber\":\"00987654\",\"accountHolder\":\"Trần Thị An\"},\"version\":1}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.bankDetails.bankCode").value("MB"));
        write(patch(BASE+"/"+id),"{\"name\":\"Stale\",\"version\":0}").andExpect(status().isConflict());
        write(patch(BASE+"/"+id),"{\"bankDetails\":null,\"version\":2}").andExpect(status().isBadRequest());
        write(patch(BASE+"/"+id),"{\"type\":\"CASH\",\"version\":2}").andExpect(status().isBadRequest());
    }
    @ParameterizedTest @ValueSource(strings={"payments","cash_entries","bank_transfers"})
    void eachHistoryTypeLocksAllBankDetailsAndPreservesHistory(String table) throws Exception {
        var id=create(true);history(table,id);var before=jdbc.queryForList("select * from "+table);
        mvc.perform(get(BASE+"/"+id).cookie(cookie)).andExpect(status().isOk()).andExpect(jsonPath("$.data.hasTransactions").value(true)).andExpect(jsonPath("$.data.canEditBankDetails").value(false));
        write(patch(BASE+"/"+id),"{\"name\":\"Partial must rollback\",\"bankDetails\":"+BANK+",\"version\":0}")
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("FUNDING_BANK_DETAILS_LOCKED"));
        assertEquals("Ngân hàng",jdbc.queryForObject("select name from funding_sources where id=?",String.class,id));
        write(patch(BASE+"/"+id),"{\"name\":\"Đổi tên hợp lệ\",\"version\":0}").andExpect(status().isOk());
        deactivate(id,impact(id)).andExpect(status().isOk());
        write(patch(BASE+"/"+id+"/status"),"{\"active\":true,\"confirmed\":true,\"version\":2}").andExpect(status().isOk());
        assertEquals(before,jdbc.queryForList("select * from "+table));
    }
    @Test void confirmationIsRequiredAndRepeatActivationDoesNotIncrementVersion() throws Exception {
        var id=create(false);var preview=impact(id);
        write(patch(BASE+"/"+id+"/status"),"{\"active\":false,\"confirmed\":true,\"version\":0}").andExpect(status().isBadRequest());
        write(patch(BASE+"/"+id+"/status"),"{\"active\":true,\"confirmed\":false,\"version\":0}").andExpect(status().isBadRequest());
        deactivate(id,preview).andExpect(status().isOk());deactivate(id,preview).andExpect(status().isConflict());
        for(int n=0;n<2;n++) write(patch(BASE+"/"+id+"/status"),"{\"active\":true,\"confirmed\":true,\"version\":"+(n==0?1:2)+"}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.version").value(2));
    }
    @Test void missingAndCrossHostSourcesAreIndistinguishableForAllOperations() throws Exception {
        var other=account("HOST");host(other);var foreign=create(false,"Other",cookie(other));
        for(var id:List.of(foreign,UUID.randomUUID())) {
            mvc.perform(get(BASE+"/"+id).cookie(cookie)).andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("FUNDING_NOT_FOUND"));
            mvc.perform(get(BASE+"/"+id+"/deactivation-impact").cookie(cookie)).andExpect(status().isNotFound());
            write(patch(BASE+"/"+id),"{\"name\":\"x\",\"version\":0}").andExpect(status().isNotFound());
            write(patch(BASE+"/"+id+"/status"),"{\"active\":true,\"confirmed\":true,\"version\":0}").andExpect(status().isNotFound());
        }
    }
    @Test void rejectsUnauthenticatedWrongRoleRevokedSessionAndMissingCsrf() throws Exception {
        mvc.perform(get(BASE)).andExpect(status().isUnauthorized());
        var admin=cookie(account("ADMIN"));mvc.perform(get(BASE).cookie(admin)).andExpect(status().isForbidden());
        var customerAccount=account("CUSTOMER");
        jdbc.update("insert into customers(id,host_id,account_id,full_name) values(?,?,?,'Customer')",UUID.randomUUID(),host,customerAccount);
        mvc.perform(get("/api/v1/banks").cookie(cookie(customerAccount))).andExpect(status().isForbidden());
        mvc.perform(post(BASE).cookie(cookie).contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"x\",\"type\":\"CASH\"}")).andExpect(status().isForbidden());
        jdbc.update("update auth_sessions set revoked_at=? where account_id=?",Timestamp.from(Instant.now()),account);
        mvc.perform(get(BASE).cookie(cookie)).andExpect(status().isUnauthorized());
    }
    @Test void failureAfterWriteRollsBackEverything() throws Exception {
        var id=create(false);
        doAnswer(invocation->{invocation.callRealMethod();throw new org.springframework.dao.DataAccessResourceFailureException("injected failure");})
                .when(repository).update(any(),any(),anyLong(),any(),any());
        write(patch(BASE+"/"+id),"{\"name\":\"Must rollback\",\"version\":0}").andExpect(status().isInternalServerError());
        assertEquals("Quỹ tiền mặt",jdbc.queryForObject("select name from funding_sources where id=?",String.class,id));
        assertEquals(0,jdbc.queryForObject("select version from funding_sources where id=?",Long.class,id));
    }
    @Test void unchangedLowercasePatchStillReturnsIncrementedVersion() throws Exception {
        var id=create(false,"cash",cookie);
        write(patch(BASE+"/"+id),"{\"name\":\"cash\",\"version\":0}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.version").value(1));
        write(patch(BASE+"/"+id),"{\"name\":\"renamed\",\"version\":1}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.version").value(2));
        assertEquals(2,jdbc.queryForObject("select version from funding_sources where id=?",Long.class,id));
    }
    @ParameterizedTest @ValueSource(booleans={false,true})
    void jpaLockFailuresReturnConflictAndRollback(boolean pessimistic) throws Exception {
        var id=create(false);
        doAnswer(invocation->{
            invocation.callRealMethod();
            if(pessimistic) throw new org.springframework.dao.PessimisticLockingFailureException("injected lock failure");
            throw new org.springframework.orm.ObjectOptimisticLockingFailureException(FundingSource.class,id);
        }).when(repository).update(any(),any(),anyLong(),any(),any());
        write(patch(BASE+"/"+id),"{\"name\":\"Must rollback\",\"version\":0}")
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("FUNDING_VERSION_STALE"));
        assertEquals("Quỹ tiền mặt",jdbc.queryForObject("select name from funding_sources where id=?",String.class,id));
        assertEquals(0,jdbc.queryForObject("select version from funding_sources where id=?",Long.class,id));
    }
    @Test void openApiDescribesAllSevenEndpointsAndSecurity() throws Exception {
        var result=mvc.perform(get("/v3/api-docs")).andExpect(status().isOk()).andReturn();
        var paths=json.readTree(result.getResponse().getContentAsString()).get("paths");
        assertNotNull(paths.get(BASE).get("post").get("requestBody"));
        assertNotNull(paths.get(BASE+"/{sourceId}/status").get("patch").get("security"));
        assertNotNull(paths.get(BASE+"/{sourceId}/deactivation-impact"));assertNotNull(paths.get("/api/v1/banks"));
    }
}
