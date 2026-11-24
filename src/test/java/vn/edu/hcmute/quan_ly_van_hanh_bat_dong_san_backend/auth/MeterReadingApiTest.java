package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.auth;

import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.web.servlet.ResultActions;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.meter.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.Account;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.SessionService;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class MeterReadingApiTest extends ServiceCatalogApiTest {
    @Autowired PeriodRegistrationService registration;
    @Autowired MeterQueries meterQueries;
    @Autowired MeterService meterService;
    @Autowired MeterAccess meterAccess;
    @Autowired JwtDecoder jwtDecoder;
    @Autowired SessionService sessionService;
    static final String METERS="/api/v1/meter-readings";
    record MeterFixture(Account actor,Cookie cookie,UUID room,UUID service,UUID config,UUID tenancy,UUID period) {}

    @Test void firstReadingRequiresConfirmedBaselineAndPreservesExactDecimal() throws Exception {
        var f=make();
        items(f).andExpect(status().isOk()).andExpect(jsonPath("$.data.items[0].initialStartAllowed").value(true));
        save(f,null,"0").andExpect(status().isConflict());
        var saved=save(f,"0.123456789012345678901234567890","1.123456789012345678901234567891")
                .andExpect(status().isCreated()).andExpect(jsonPath("$.data.startSource").value("HOST_CONFIRMED"));
        UUID id=UUID.fromString(data(saved.andReturn()).get("readingId").asText());
        assertEquals(0,new BigDecimal("1.123456789012345678901234567891").compareTo(jdbc.queryForObject("select end_index from meter_readings where id=?",BigDecimal.class,id)));
        progress(f).andExpect(jsonPath("$.data.completed").value(1)).andExpect(jsonPath("$.data.pending").value(0));
    }
    @Test void zeroConsumptionAndZeroIndicesAreValid() throws Exception {
        var f=make();
        save(f,"0","0").andExpect(status().isCreated()).andExpect(jsonPath("$.data.consumption").value(0));
        save(f,"0","1").andExpect(status().isConflict());
        assertEquals(1,jdbc.queryForObject("select count(*) from meter_readings",Integer.class));
    }
    @ParameterizedTest @ValueSource(strings={"null","-1","\"12\"","true","[]","{}"})
    void invalidEndNeverWrites(String raw) throws Exception {
        var f=make();
        write(post(METERS),f.cookie(),"{\"periodId\":\""+f.period()+"\",\"roomServiceId\":\""+f.config()+"\",\"startIndex\":0,\"endIndex\":"+raw+",\"version\":\""+token(f)+"\"}")
                .andExpect(status().isBadRequest());
        progress(f).andExpect(jsonPath("$.data.completed").value(0));
    }
    @Test void unknownAndDuplicateFieldsAndEmptyBatchAreRejected() throws Exception {
        var f=make();
        for(String body:List.of("null","{}","{\"items\":[]}","{\"items\":[{\"endIndex\":0,\"endIndex\":1}]}","{\"items\":[null]}"))
            write(post(METERS+"/batch"),f.cookie(),body).andExpect(status().isBadRequest());
        write(post(METERS),f.cookie(),command(f,"0","1").replace("\"endIndex\":1","\"endIndex\":1,\"consumption\":1")).andExpect(status().isBadRequest());
        assertEquals(0,jdbc.queryForObject("select count(*) from meter_readings",Integer.class));
    }
    @Test void confirmedHandoverSuppliesInitialSourceAndCannotBeOverridden() throws Exception {
        var f=make(); UUID snapshot=snapshot(f,new BigDecimal("20"));
        items(f).andExpect(jsonPath("$.data.items[0].startIndex").value(20)).andExpect(jsonPath("$.data.items[0].sourceId").value(snapshot.toString()));
        save(f,"0","30").andExpect(status().isBadRequest());
        save(f,null,"30").andExpect(status().isCreated()).andExpect(jsonPath("$.data.consumption").value(10));
    }
    @Test void laterHandoverDoesNotReplaceSavedHostBaseline() throws Exception {
        var f=make(); UUID id=UUID.fromString(data(save(f,"0","10").andExpect(status().isCreated()).andReturn()).get("readingId").asText());
        snapshot(f,new BigDecimal("5"));
        items(f).andExpect(jsonPath("$.data.items[0].startIndex").value(0)).andExpect(jsonPath("$.data.items[0].startSource").value("HOST_CONFIRMED"));
        correct(f,id,"11").andExpect(status().isOk()).andExpect(jsonPath("$.data.consumption").value(11));
        progress(f).andExpect(jsonPath("$.data.completed").value(1));
    }
    @Test void missingPreviousReadingIsNotAFirstReading() throws Exception {
        var f=make(); var next=next(f);
        items(next).andExpect(jsonPath("$.data.items[0].blockedReason").value("PREVIOUS_READING_MISSING"))
                .andExpect(jsonPath("$.data.items[0].initialStartAllowed").value(false));
        save(next,"0","2").andExpect(status().isConflict());
    }
    @Test void correctionPropagatesInheritedStartAndRejectsNegativeDependentConsumption() throws Exception {
        var f=make(); var first=data(save(f,"0","10").andExpect(status().isCreated()).andReturn());
        var next=next(f); save(next,null,"20").andExpect(status().isCreated());
        var id=UUID.fromString(first.get("readingId").asText());
        correct(f,id,"15").andExpect(status().isOk());
        items(next).andExpect(jsonPath("$.data.items[0].startIndex").value(15)).andExpect(jsonPath("$.data.items[0].consumption").value(5));
        correct(f,id,"21").andExpect(status().isConflict());
        assertEquals(0,new BigDecimal("15").compareTo(jdbc.queryForObject("select end_index from meter_readings where id=?",BigDecimal.class,id)));
        progress(f).andExpect(jsonPath("$.data.completed").value(1));
    }
    @Test void sealedDependentMakesEntireCorrectionFail() throws Exception {
        var f=make(); UUID id=UUID.fromString(data(save(f,"0","10").andReturn()).get("readingId").asText());
        var n=next(f); save(n,null,"20").andExpect(status().isCreated());
        jdbc.update("update billing_periods set status='SEALED',version=version+1 where id=?",n.period());
        correct(f,id,"12").andExpect(status().isConflict());
        items(f).andExpect(jsonPath("$.data.items[0].endIndex").value(10));
        items(n).andExpect(status().isOk()).andExpect(jsonPath("$.data.items[0].canUpdate").value(false));
    }
    @Test void draftAllowsCorrectionIssuedAndSealedBlockWrites() throws Exception {
        var f=make(); UUID invoice=UUID.randomUUID();
        jdbc.update("insert into invoices(id,period_id,lifecycle,version) values(?,?,'DRAFT',0)",invoice,f.period());
        UUID id=UUID.fromString(data(save(f,"0","10").andExpect(status().isCreated()).andReturn()).get("readingId").asText());
        correct(f,id,"11").andExpect(status().isOk());
        jdbc.update("update invoices set lifecycle='ISSUED',issued_at=?,version=1 where id=?",Timestamp.from(clock.instant()),invoice);
        correct(f,id,"12").andExpect(status().isConflict());
        items(f).andExpect(status().isOk());
    }
    @Test void staleVersionFromSourceOrInvoiceChangesIsRejected() throws Exception {
        var f=make(); String old=token(f);
        snapshot(f,new BigDecimal("1"));
        write(post(METERS),f.cookie(),command(f,null,"2").replace(token(f),old)).andExpect(status().isConflict());
        String current=token(f);
        jdbc.update("insert into invoices(id,period_id,lifecycle,version) values(?,?,'DRAFT',0)",UUID.randomUUID(),f.period());
        write(post(METERS),f.cookie(),command(f,null,"2").replace(token(f),current)).andExpect(status().isConflict());
    }
    @Test void batchSavesValidItemsAndReturnsPerItemErrorsAndDuplicateFailures() throws Exception {
        var f=make(); var n=next(f);
        String good=command(f,"0","1");
        String bad=command(n,null,"2");
        write(post(METERS+"/batch"),f.cookie(),"{\"items\":["+bad+","+good+"]}")
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.outcome").value("PARTIALLY_SAVED"))
            .andExpect(jsonPath("$.data.results[0].code").value("PREVIOUS_READING_MISSING")).andExpect(jsonPath("$.data.results[1].state").value("SAVED"));
        write(post(METERS+"/batch"),f.cookie(),"{\"items\":["+command(n,null,"2")+","+command(n,null,"2")+"]}")
            .andExpect(jsonPath("$.data.outcome").value("NONE_SAVED")).andExpect(jsonPath("$.data.results[0].code").value("DUPLICATE_ITEM"))
            .andExpect(jsonPath("$.data.results[1].code").value("DUPLICATE_ITEM"));
        assertEquals(1,jdbc.queryForObject("select count(*) from meter_readings",Integer.class));
    }
    @Test void invalidBatchValueDoesNotPreventIndependentSave() throws Exception {
        var f=make(); var n=next(f);
        String invalid=command(n,null,"2").replace("\"endIndex\":2","\"endIndex\":\"bad\"");
        write(post(METERS+"/batch"),f.cookie(),"{\"items\":["+invalid+","+command(f,"0","1")+"]}")
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.saved").value(1)).andExpect(jsonPath("$.data.results[0].status").value(400));
    }
    @Test void allServicesAreRequiredAndIndependentBatchItemsKeepTheirVersions() throws Exception {
        var f=make(); var second=secondService(f);
        String first=command(f,"0","10"),other=command(second,"0","20");
        write(post(METERS+"/batch"),f.cookie(),"{\"items\":["+first+","+other+"]}")
            .andExpect(jsonPath("$.data.outcome").value("ALL_SAVED")).andExpect(jsonPath("$.data.saved").value(2));
        progress(f).andExpect(jsonPath("$.data.required").value(1)).andExpect(jsonPath("$.data.completed").value(1));
    }
    @Test void oneMissingServiceKeepsRoomPendingAndFailedSiblingDoesNotEraseSave() throws Exception {
        var f=make(); var second=secondService(f);
        write(post(METERS+"/batch"),f.cookie(),"{\"items\":["+command(f,"0","10")+","+command(second,"30","20")+"]}")
            .andExpect(jsonPath("$.data.outcome").value("PARTIALLY_SAVED")).andExpect(jsonPath("$.data.saved").value(1));
        progress(f).andExpect(jsonPath("$.data.required").value(1)).andExpect(jsonPath("$.data.completed").value(0));
        save(second,"0","20").andExpect(status().isCreated());
        progress(f).andExpect(jsonPath("$.data.completed").value(1));
    }
    @Test void progressCountsAllServicesAndSlicesOnceAndIgnoresPagination() throws Exception {
        var f=make(); var n=next(f);
        save(f,"0","10").andExpect(status().isCreated());
        mvc.perform(get(METERS+"/progress").cookie(f.cookie()).param("periodIds",f.period()+","+n.period()))
            .andExpect(jsonPath("$.data.required").value(1)).andExpect(jsonPath("$.data.completed").value(0)).andExpect(jsonPath("$.data.pending").value(1));
        mvc.perform(get(METERS+"/items").cookie(f.cookie()).param("periodIds",f.period()+","+n.period()).param("size","1"))
            .andExpect(jsonPath("$.data.total").value(2)).andExpect(jsonPath("$.data.items.length()").value(1));
        save(n,null,"20").andExpect(status().isCreated());
        mvc.perform(get(METERS+"/progress").cookie(f.cookie()).param("periodIds",f.period()+","+n.period()))
            .andExpect(jsonPath("$.data.required").value(1)).andExpect(jsonPath("$.data.completed").value(1));
        jdbc.update("update catalog_services set active=false where id=?",f.service());
        progress(f).andExpect(jsonPath("$.data.completed").value(1));
    }
    @Test void emptyPeriodHasZeroProgressAndPeriodSearchNeverWrites() throws Exception {
        var f=make(); authenticate(f);
        var from=LocalDate.of(2026,12,21);
        UUID empty=registration.register(f.tenancy(),from,from.plusMonths(1),from,from.plusMonths(1),List.of());
        mvc.perform(get(METERS+"/progress").cookie(f.cookie()).param("periodIds",empty.toString()))
            .andExpect(jsonPath("$.data.required").value(0)).andExpect(jsonPath("$.data.pending").value(0));
        mvc.perform(get("/api/v1/billing-periods").cookie(f.cookie()).param("fromDate","2026-10-22").param("toDate","2026-10-23"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.total").value(1));
        assertEquals(2,jdbc.queryForObject("select count(*) from billing_periods",Integer.class));
    }
    @Test void scopeAndSessionAreEnforcedEvenOnInternalServices() throws Exception {
        var f=make(); var stranger=login(host("stranger"));
        mvc.perform(get(METERS+"/items").cookie(stranger).param("periodIds",f.period().toString())).andExpect(status().isNotFound());
        mvc.perform(get(METERS+"/progress").param("periodIds",f.period().toString())).andExpect(status().isUnauthorized()).andExpect(header().string("Cache-Control","no-store"));
        mvc.perform(post(METERS).cookie(f.cookie()).contentType("application/json").content(command(f,"0","1"))).andExpect(status().isForbidden());
        authenticate(f);
        assertEquals(1,meterQueries.progress(new MeterDtos.Scope(List.of(f.period()),null,null)).required());
        jdbc.update("update auth_sessions set revoked_at=? where account_id=?",Timestamp.from(clock.instant()),f.actor().getId());
        assertEquals(401,assertThrows(MeterFailure.class,()->meterQueries.progress(new MeterDtos.Scope(List.of(f.period()),null,null))).getStatus().value());
        items(f).andExpect(status().isUnauthorized());
    }
    @Test void updateMissingNeverCreatesAndMissingContextIs400() throws Exception {
        var f=make();
        write(patch(METERS+"/"+UUID.randomUUID()),f.cookie(),"{\"endIndex\":0,\"version\":\""+"a".repeat(64)+"\"}").andExpect(status().isNotFound());
        mvc.perform(get(METERS+"/items").cookie(f.cookie())).andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/billing-periods").cookie(f.cookie()).param("fromDate","2026-11-01").param("toDate","2026-10-01")).andExpect(status().isBadRequest());
        assertEquals(0,jdbc.queryForObject("select count(*) from meter_readings",Integer.class));
    }
    @ParameterizedTest @ValueSource(strings={"ADMIN","CUSTOMER"})
    void otherRolesCannotAccessMeterRoutes(String role) throws Exception {
        var f=make(); var account=accounts.saveAndFlush(new Account("meterRole",hash,
                vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AccountRole.valueOf(role)));
        if(role.equals("CUSTOMER")) jdbc.update("update customers set account_id=? where id=(select customer_id from contracts where id=(select rental_contract_id from room_tenancies where id=?))",account.getId(),f.tenancy());
        var cookie=login(account);
        mvc.perform(get(METERS+"/items").cookie(cookie).param("periodIds",f.period().toString()))
                .andExpect(status().isForbidden()).andExpect(header().string("Cache-Control","no-store"));
        write(post(METERS),cookie,"{}").andExpect(status().isForbidden());
    }
    @Test void registrationRejectsFalseFirstPeriod() throws Exception {
        var f=make(); authenticate(f);
        var from=LocalDate.of(2026,12,21);
        assertThrows(MeterFailure.class,()->registration.register(f.tenancy(),from,from.plusMonths(1),from,from.plusMonths(1),List.of(new PeriodRegistrationService.Requirement(f.config(),null,true))));
        assertEquals(1,jdbc.queryForObject("select count(*) from billing_periods",Integer.class));
    }
    @Test void openApiCombinesCookieAndCsrfAndListsAllRoutes() throws Exception {
        var paths=json.readTree(mvc.perform(get("/v3/api-docs")).andExpect(status().isOk()).andReturn().getResponse().getContentAsString()).get("paths");
        for(var path:List.of("/api/v1/billing-periods",METERS,METERS+"/items",METERS+"/progress",METERS+"/{id}",METERS+"/batch")) assertNotNull(paths.get(path));
        var security=paths.get(METERS).get("post").get("security"); assertEquals(1,security.size());
        assertNotNull(security.get(0).get("accessCookie")); assertNotNull(security.get(0).get("csrfHeader"));
    }

    MeterFixture make() throws Exception {
        var actor=host("meterOwner"); var cookie=login(actor); UUID host=hosts.findByAccountId(actor.getId()).orElseThrow().getId();
        UUID area=UUID.randomUUID(),building=UUID.randomUUID(),floor=UUID.randomUUID(),room=UUID.randomUUID();
        var at=Timestamp.from(clock.instant());
        jdbc.update("insert into areas(id,host_id,name,active,created_at,updated_at) values(?,?,?,true,?,?)",area,host,"Area",at,at);
        jdbc.update("insert into buildings(id,area_id,name,active,created_at,updated_at) values(?,?,?,true,?,?)",building,area,"A",at,at);
        jdbc.update("insert into floors(id,building_id,name,level,created_at,updated_at) values(?,?,?,1,?,?)",floor,building,"1",at,at);
        jdbc.update("insert into rooms(id,floor_id,code,name,area,default_rent,default_deposit,maintenance,created_at,updated_at) values(?,?,'101','Room',20,100,0,false,?,?)",room,floor,at,at);
        UUID service=id(write(post("/api/v1/services"),cookie,json.writeValueAsString(Map.of("name","Meter","unit","kWh","method","METERED","defaultPrice",100))).andExpect(status().isCreated()).andReturn());
        UUID config=UUID.randomUUID();
        jdbc.update("insert into room_service_configs(id,room_id,service_id,applied_at,default_quantity,initialized_at,created_at,updated_at,application_source) values(?,?,?,?,0,?,?,?,'ROOM_PRIVATE')",config,room,service,at,at,at,at);
        jdbc.update("insert into service_price_revisions(id,room_service_config_id,effective_from,enabled) values(?,?,?,true)",UUID.randomUUID(),config,at);
        UUID customer=UUID.randomUUID(),contract=UUID.randomUUID(),tenancy=UUID.randomUUID();
        jdbc.update("insert into customers(id,host_id,full_name) values(?,?,'Tenant')",customer,host);
        jdbc.update("insert into contracts(id,host_id,customer_id,contract_number,contract_type,created_at,updated_at) values(?,?,?,'METER-1','RENTAL',?,?)",contract,host,customer,at,at);
        jdbc.update("insert into rental_contracts(id,start_date,end_date,deposit_required,cycle_months,billing_anchor,status) values(?,'2026-10-21','2027-10-21',0,1,21,'ACTIVE')",contract);
        jdbc.update("insert into room_tenancies(id,rental_contract_id,room_id,from_date,rent,created_at,updated_at) values(?,?,?,'2026-10-21',100,?,?)",tenancy,contract,room,at,at);
        var partial=new MeterFixture(actor,cookie,room,service,config,tenancy,null); authenticate(partial);
        UUID period=registration.register(tenancy,LocalDate.of(2026,10,21),LocalDate.of(2026,11,21),LocalDate.of(2026,10,21),LocalDate.of(2026,11,21),List.of(new PeriodRegistrationService.Requirement(config,null,true)));
        return new MeterFixture(actor,cookie,room,service,config,tenancy,period);
    }
    MeterFixture next(MeterFixture f) {
        authenticate(f); UUID prev=jdbc.queryForObject("select id from period_meter_requirements where period_id=? and room_service_id=?",UUID.class,f.period(),f.config());
        LocalDate start=jdbc.queryForObject("select to_date from billing_periods where id=?",LocalDate.class,f.period());
        UUID period=registration.register(f.tenancy(),start,start.plusMonths(1),start,start.plusMonths(1),List.of(new PeriodRegistrationService.Requirement(f.config(),prev,false)));
        return new MeterFixture(f.actor(),f.cookie(),f.room(),f.service(),f.config(),f.tenancy(),period);
    }
    void authenticate(MeterFixture f) {
        var identity=sessionService.authenticate(jwtDecoder.decode(f.cookie().getValue()));
        SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken.authenticated(identity,null,List.of(new SimpleGrantedAuthority("ROLE_HOST"))));
    }
    MeterFixture secondService(MeterFixture f) throws Exception {
        UUID service=id(write(post("/api/v1/services"),f.cookie(),json.writeValueAsString(Map.of("name","Second Meter","unit","m3","method","METERED","defaultPrice",100))).andExpect(status().isCreated()).andReturn());
        UUID config=UUID.randomUUID(),revision=UUID.randomUUID();var at=Timestamp.from(clock.instant());
        jdbc.update("insert into room_service_configs(id,room_id,service_id,applied_at,default_quantity,initialized_at,created_at,updated_at,application_source) values(?,?,?,?,0,?,?,?,'ROOM_PRIVATE')",config,f.room(),service,at,at,at,at);
        jdbc.update("insert into service_price_revisions(id,room_service_config_id,effective_from,enabled) values(?,?,?,true)",revision,config,at);
        jdbc.update("""
            insert into period_meter_requirements(id,period_id,room_service_id,initial_period,basis_at,room_revision_id,service_name,unit,method,version)
            values(?,?,?,true,?,?,'Second Meter','m3','METERED',0)
            """,UUID.randomUUID(),f.period(),config,at,revision);
        return new MeterFixture(f.actor(),f.cookie(),f.room(),service,config,f.tenancy(),f.period());
    }
    UUID snapshot(MeterFixture f,BigDecimal value) {
        UUID report=UUID.randomUUID(),snapshot=UUID.randomUUID(); var at=Timestamp.from(clock.instant());
        jdbc.update("insert into handover_reports(id,tenancy_id,type,confirmed,occurred_at,recorded_at,version) values(?,?,'MOVE_IN',false,?,?,0)",report,f.tenancy(),at,at);
        jdbc.update("insert into meter_snapshots(id,report_id,room_service_id,index_value,recorded_at) values(?,?,?,?,?)",snapshot,report,f.config(),value,at);
        jdbc.update("update handover_reports set confirmed=true,version=1 where id=?",report);
        return snapshot;
    }
    ResultActions items(MeterFixture f) throws Exception { return mvc.perform(get(METERS+"/items").cookie(f.cookie()).param("periodIds",f.period().toString())); }
    ResultActions progress(MeterFixture f) throws Exception { return mvc.perform(get(METERS+"/progress").cookie(f.cookie()).param("periodIds",f.period().toString())); }
    String token(MeterFixture f) throws Exception {
        for(var item:data(items(f).andExpect(status().isOk()).andReturn()).get("items"))
            if(item.get("roomServiceId").asText().equals(f.config().toString())) return item.get("version").asText();
        throw new AssertionError("Missing fixture requirement");
    }
    String command(MeterFixture f,String start,String end) throws Exception {
        return "{\"periodId\":\""+f.period()+"\",\"roomServiceId\":\""+f.config()+"\",\"endIndex\":"+end+(start==null?"":",\"startIndex\":"+start)+",\"version\":\""+token(f)+"\"}";
    }
    ResultActions save(MeterFixture f,String start,String end) throws Exception { return write(post(METERS),f.cookie(),command(f,start,end)); }
    ResultActions correct(MeterFixture f,UUID id,String end) throws Exception {
        String version=data(mvc.perform(get(METERS+"/"+id).cookie(f.cookie())).andExpect(status().isOk()).andReturn()).get("version").asText();
        return write(patch(METERS+"/"+id),f.cookie(),"{\"endIndex\":"+end+",\"version\":\""+version+"\"}");
    }
}
