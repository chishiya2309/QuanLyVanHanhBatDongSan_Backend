package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.provisional.service;

import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.boot.test.context.*;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DelegatingDataSource;
import org.springframework.http.MediaType;
import org.springframework.test.context.*;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.*;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.ObjectMapper;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.provisional.repository.ProvisionalChargeRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.SessionService;
import javax.sql.DataSource;
import java.lang.reflect.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.sql.*;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties={"spring.flyway.enabled=true","spring.jpa.hibernate.ddl-auto=validate",
        "spring.datasource.driver-class-name=org.postgresql.Driver"})
@AutoConfigureMockMvc
@Import(ProvisionalChargeServiceIntegrationTest.Config.class)
class ProvisionalChargeServiceIntegrationTest {
    static PostgreSQLContainer postgres;
    @DynamicPropertySource static void database(DynamicPropertyRegistry registry) {
        String external=System.getenv("UC39_TEST_JDBC_URL");
        if(external!=null && !external.isBlank()) {
            if(!external.matches("jdbc:postgresql://[^/]+/uc39_test(?:_[A-Za-z0-9]+)?"))
                throw new IllegalArgumentException("UC39 integration database must be named uc39_test or uc39_test_<suffix>");
            registry.add("spring.datasource.url",()->external);
            registry.add("spring.datasource.username",()->System.getenv().getOrDefault("UC39_TEST_DB_USER","uc39_test"));
            registry.add("spring.datasource.password",()->System.getenv().getOrDefault("UC39_TEST_DB_PASSWORD",""));
        } else {
            postgres=new PostgreSQLContainer("postgres:18-alpine");
            postgres.start(); // Missing Docker is a failure, never a skipped integration run.
            registry.add("spring.datasource.url",postgres::getJdbcUrl);
            registry.add("spring.datasource.username",postgres::getUsername);
            registry.add("spring.datasource.password",postgres::getPassword);
        }
    }
    @AfterAll static void stop() { if(postgres!=null) postgres.stop(); }
    @Autowired JdbcTemplate jdbc;
    @Autowired MockMvc mvc;
    @Autowired SessionService sessions;
    @Autowired ObjectMapper json;
    @Autowired TestClock clock;
    @MockitoSpyBean ProvisionalChargeRepository repository;
    UUID host,hostAccount,customer,customerAccount,room,tenancy,contract,period;
    Cookie hostCookie,customerCookie;
    static final LocalDate NOV=LocalDate.parse("2026-11-01"),DEC=LocalDate.parse("2026-12-01");
    static final Instant ORIGIN=Instant.parse("2026-09-01T00:00:00Z");
    @BeforeEach void fixture() {
        reset(repository); clock.now=Instant.parse("2026-11-15T08:00:00Z");
        jdbc.execute("truncate table accounts cascade");
        hostAccount=account("HOST"); host=UUID.randomUUID();
        jdbc.update("insert into hosts(id,account_id,business_name,business_phone,business_email) values(?,?,'Host','+84901234567','host@example.com')",host,hostAccount);
        customerAccount=account("CUSTOMER"); customer=UUID.randomUUID();
        jdbc.update("insert into customers(id,host_id,account_id,full_name) values(?,?,?,'Customer')",customer,host,customerAccount);
        room=room(host); tenancy=tenancy(room,customer,NOV,null,"ACTIVE"); period=period(tenancy,NOV,DEC);
        contract=jdbc.queryForObject("select rental_contract_id from room_tenancies where id=?",UUID.class,tenancy);
        hostCookie=cookie(hostAccount); customerCookie=cookie(customerAccount);
    }
    UUID account(String role) {
        var id=UUID.randomUUID(); var login=id.toString();
        jdbc.update("insert into accounts(id,login_name,login_name_norm,password_hash,role,status,created_at) values(?,?,?,'unused',?,'ACTIVE',?)",
                id,login,login,role,Timestamp.from(clock.instant())); return id;
    }
    UUID room(UUID owner) {
        UUID area=UUID.randomUUID(),building=UUID.randomUUID(),floor=UUID.randomUUID(),id=UUID.randomUUID();
        jdbc.update("insert into areas(id,host_id,name,active,created_at) values(?,?,'Area',true,?)",area,owner,Timestamp.from(ORIGIN));
        jdbc.update("insert into buildings(id,area_id,name,active,created_at) values(?,?,'Building',true,?)",building,area,Timestamp.from(ORIGIN));
        jdbc.update("insert into floors(id,building_id,name,level,created_at) values(?,?,'Floor',1,?)",floor,building,Timestamp.from(ORIGIN));
        jdbc.update("""
            insert into rooms(id,floor_id,code,name,area,default_rent,default_deposit,maintenance,created_at)
            values(?,?,'P101','Room',20,1000000,0,false,?)
            """,id,floor,Timestamp.from(ORIGIN)); return id;
    }
    UUID tenancy(UUID targetRoom,UUID renter,LocalDate from,LocalDate to,String status) {
        UUID c=UUID.randomUUID(),t=UUID.randomUUID();
        jdbc.update("insert into contracts(id,host_id,customer_id,contract_number,contract_type,created_at,updated_at) values(?,?,?,?,'RENTAL',?,?)",
                c,host,renter,c.toString(),Timestamp.from(ORIGIN),Timestamp.from(ORIGIN));
        jdbc.update("insert into rental_contracts(id,start_date,end_date,status) values(?,?,?,?)",c,from,from.plusYears(1),status);
        jdbc.update("insert into room_tenancies(id,rental_contract_id,room_id,from_date,to_date,rent) values(?,?,?,?,?,1000000)",t,c,targetRoom,from,to);
        return t;
    }
    UUID period(UUID t,LocalDate from,LocalDate to) {
        var id=UUID.randomUUID();
        jdbc.update("insert into billing_periods(id,tenancy_id,from_date,to_date,cycle_start,cycle_end,status) values(?,?,?,?,?,?,'OPEN')",
                id,t,from,to,from,to); return id;
    }
    record ServiceRef(UUID config,UUID catalog,UUID roomRevision,UUID catalogRevision) {}
    ServiceRef service(String method,Long price) { return service(method,price,"Service"); }
    ServiceRef service(String method,Long price,String name) {
        UUID catalog=UUID.randomUUID(),config=UUID.randomUUID(),cr=UUID.randomUUID(),rr=UUID.randomUUID();
        jdbc.update("""
            insert into catalog_services(id,host_id,name,unit,method,active,pricing_status,price_initialized_at,created_at,updated_at)
            values(?,?,?,'unit',?,true,'CONFIGURED',?,?,?)
            """,catalog,host,name,method,Timestamp.from(ORIGIN),Timestamp.from(ORIGIN),Timestamp.from(ORIGIN));
        jdbc.update("""
            insert into room_service_configs(id,room_id,service_id,applied_at,default_quantity,initialized_at,created_at,updated_at,application_source)
            values(?,?,?,?,99,?,?,?,'ROOM_PRIVATE')
            """,config,room,catalog,Timestamp.from(ORIGIN),Timestamp.from(ORIGIN),Timestamp.from(ORIGIN),Timestamp.from(ORIGIN));
        jdbc.update("insert into service_price_revisions(id,service_id,effective_from,unit_price,prorate,enabled) values(?,?,?,?,true,true)",
                cr,catalog,Timestamp.from(ORIGIN),price==null?100L:price);
        jdbc.update("insert into service_price_revisions(id,room_service_config_id,effective_from,enabled) values(?,?,?,true)",rr,config,Timestamp.from(ORIGIN));
        return new ServiceRef(config,catalog,rr,cr);
    }
    UUID reading(ServiceRef s) {
        UUID req=UUID.randomUUID(),id=UUID.randomUUID();
        jdbc.update("""
            insert into period_meter_requirements(id,period_id,room_service_id,initial_period,basis_at,room_revision_id,service_name,unit,method)
            values(?,?,?,true,?,?,'Service','kWh','METERED')
            """,req,period,s.config(),Timestamp.from(NOV.atStartOfDay(ZoneId.of("Asia/Ho_Chi_Minh")).toInstant()),s.roomRevision());
        jdbc.update("""
            insert into meter_readings(id,requirement_id,period_id,room_service_id,start_index,end_index,source,recorded_by,recorded_at)
            values(?,?,?,?,120.25,185.50,'HOST_CONFIRMED',?,?)
            """,id,req,period,s.config(),hostAccount,Timestamp.from(clock.instant())); return id;
    }
    void usage(ServiceRef s,String quantity,Long manual) {
        jdbc.update("insert into service_usages(id,period_id,room_service_id,quantity,manual_amount,recorded_by,recorded_at) values(?,?,?,?,?,?,?)",
                UUID.randomUUID(),period,s.config(),quantity==null?null:new java.math.BigDecimal(quantity),manual,hostAccount,Timestamp.from(clock.instant()));
    }
    void adjustment(String type,String name,long amount) {
        jdbc.update("insert into period_adjustments(id,period_id,type,description,amount,recorded_by,recorded_at) values(?,?,?,?,?,?,?)",
                UUID.randomUUID(),period,type,name,amount,hostAccount,Timestamp.from(clock.instant()));
    }
    Cookie cookie(UUID account) { return new Cookie("crm_access",sessions.create(account).accessToken()); }
    String path(String role) { return "/api/v1/provisional-charges/"+role+"/periods"; }
    ResultActions detail(Cookie cookie) throws Exception { return mvc.perform(get(path("host")+"/"+period).cookie(cookie)); }
    String etag() throws Exception { return detail(hostCookie).andExpect(status().isOk()).andReturn().getResponse().getHeader("ETag"); }

    @Test void migrationsValidateAndHostListsMultiplePeriodsIncludingOldTenancy() throws Exception {
        assertEquals(1,jdbc.queryForObject("select count(*) from flyway_schema_history where success and version='24'",Integer.class));
        var old=tenancy(room,customer,LocalDate.parse("2026-08-01"),LocalDate.parse("2026-10-01"),"TERMINATED");
        period(old,LocalDate.parse("2026-09-01"),LocalDate.parse("2026-10-01"));
        mvc.perform(get(path("host")).cookie(hostCookie)).andExpect(status().isOk()).andExpect(jsonPath("$.data.length()").value(2));
        mvc.perform(get(path("customer")).cookie(customerCookie)).andExpect(status().isOk()).andExpect(jsonPath("$.data.length()").value(1));
    }

    @Test void oldDraftRequiresExplicitRecalculationAndPreservesManualLines() throws Exception {
        UUID id = UUID.randomUUID();
        jdbc.update("insert into invoices(id,period_id,lifecycle,due_date) values(?,?,'DRAFT',?)",
            id, period, LocalDate.parse("2026-11-20"));
        String path = "/api/v1/invoices/host/" + id;
        String recalc = path + "/draft/recalculation";
        mvc.perform(get(path).cookie(hostCookie)).andExpect(status().isOk())
            .andExpect(jsonPath("$.data.invoice.requiresRecalculation").value(true))
            .andExpect(jsonPath("$.data.invoice.canIssue").value(false));
        invoicePost(path + "/issue", Map.of("dueDate","2026-11-20")).andExpect(status().isConflict());

        var initial = invoicePreview(recalc);
        assertNull(jdbc.queryForObject("select draft_calculation::text from invoices where id=?", String.class, id));
        adjustment("FEE", "Phụ phí của kỳ", 20);
        invoicePost(recalc, confirmation(initial)).andExpect(status().isConflict());
        var refreshed = invoicePreview(recalc);
        invoicePost(recalc, confirmation(refreshed)).andExpect(status().isOk())
            .andExpect(jsonPath("$.data.calculation.total").value(1_000_020));
        assertEquals(LocalDate.parse("2026-11-20"), jdbc.queryForObject("select due_date from invoices where id=?", LocalDate.class, id));

        var csrf = mvc.perform(get("/api/v1/auth/csrf").cookie(hostCookie)).andExpect(status().isOk()).andReturn();
        String token = json.readTree(csrf.getResponse().getContentAsString()).at("/data/token").asText();
        mvc.perform(patch(path + "/draft").cookie(hostCookie, csrf.getResponse().getCookie("crm_csrf"))
            .header("X-CSRF-Token", token).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(Map.of(
                "version", 1, "reason", "Phí phát sinh", "manualLines", List.of(Map.of(
                    "name", "Phí xem xét", "kind", "FEE", "amount", 5, "reason", "Theo thỏa thuận"))))))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.calculation.total").value(1_000_025));
        for (int i = 0; i < 2; i++) {
            var preview = invoicePreview(recalc);
            assertEquals(0, preview.path("changes").size());
            invoicePost(recalc, confirmation(preview)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.calculation.manualLines.length()").value(1))
                .andExpect(jsonPath("$.data.calculation.total").value(1_000_025));
        }
        assertEquals(4, jdbc.queryForObject("select count(*) from invoice_draft_history where invoice_id=?", Integer.class, id));
    }

    @Test void batchUsesPaymentTermsKeepsSuccessAndAllowsDraftRecreation() throws Exception {
        var cash = UUID.randomUUID();
        jdbc.update("insert into funding_sources(id,host_id,name,name_key,type) values(?,?,'Cash','cash','CASH')", cash, host);
        jdbc.update("insert into room_payment_policies(room_id,host_id,allow_cash,allow_transfer,cash_default_id) values(?,?,true,false,?)",
            room, host, cash);
        jdbc.update("update rental_contracts set payment_term_days=0 where id=?", contract);
        String base = "/api/v1/invoices/host";
        mvc.perform(get(base + "/drafts/periods/" + period).cookie(hostCookie))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.scheduledBillingDate").value("2026-11-30"))
            .andExpect(jsonPath("$.data.suggestedDueDate").value("2026-11-30"));
        var batch = invoicePost(base + "/drafts/batch", Map.of("periodIds", List.of(period, UUID.randomUUID(), period)))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.counts.READY").value(1))
            .andExpect(jsonPath("$.data.counts.FAILED").value(1)).andExpect(jsonPath("$.data.counts.EXISTS").value(1))
            .andReturn();
        UUID id = UUID.fromString(json.readTree(batch.getResponse().getContentAsString()).at("/data/items/0/invoiceId").asText());
        jdbc.update("update rental_contracts set payment_term_days=7 where id=?", contract);
        assertEquals(LocalDate.parse("2026-11-30"), jdbc.queryForObject("select due_date from invoices where id=?", LocalDate.class, id));
        var csrf = mvc.perform(get("/api/v1/auth/csrf").cookie(hostCookie)).andExpect(status().isOk()).andReturn();
        String token = json.readTree(csrf.getResponse().getContentAsString()).at("/data/token").asText();
        mvc.perform(delete(base + "/" + id + "/draft").param("version", "1")
            .cookie(hostCookie, csrf.getResponse().getCookie("crm_csrf")).header("X-CSRF-Token", token))
            .andExpect(status().isOk());
        invoicePost(base + "/drafts", Map.of("periodId", period)).andExpect(status().isOk());
        assertEquals(LocalDate.parse("2026-12-07"),
            jdbc.queryForObject("select due_date from invoices where period_id=?", LocalDate.class, period));
    }

    @Test void rentWaiverIsDynamicAuditedAndZeroInvoiceHasNoPaymentRequest() throws Exception {
        String base = "/api/v1/invoices/host";
        String waiver = base + "/drafts/periods/" + period + "/rent-waiver";
        invoiceWrite(put(waiver), Map.of("active", true, "reason", "Hỗ trợ khách thuê")).andExpect(status().isOk());
        invoiceWrite(put(waiver), Map.of("active", true, "reason", "Hỗ trợ khách thuê")).andExpect(status().isOk());
        invoicePost("/api/v1/period-adjustments/discount",
            Map.of("periodId", period, "amount", 1, "description", "Giảm tiền thuê", "rentDiscount", true))
            .andExpect(status().isConflict());
        String id = draftId(period);
        String path = base + "/" + id;
        mvc.perform(get(path).cookie(hostCookie)).andExpect(status().isOk())
            .andExpect(jsonPath("$.data.lines[1].amount").value(-1_000_000))
            .andExpect(jsonPath("$.data.invoice.total").value(0));
        invoiceWrite(put(waiver), Map.of("active", false, "reason", "Điều chỉnh thỏa thuận")).andExpect(status().isOk());
        mvc.perform(get(path).cookie(hostCookie)).andExpect(status().isOk())
            .andExpect(jsonPath("$.data.invoice.isStale").value(true))
            .andExpect(jsonPath("$.data.invoice.total").value(0));
        var preview = invoicePreview(path + "/draft/recalculation");
        assertEquals(1_000_000L, preview.at("/calculation/total").asLong());
        invoiceWrite(put(waiver), Map.of("active", true, "reason", "Khôi phục miễn tiền thuê")).andExpect(status().isOk());
        assertEquals(3, jdbc.queryForObject("select count(*) from period_rent_waiver_events where period_id=?", Integer.class, period));
        invoicePost(path + "/draft/recalculation", confirmation(invoicePreview(path + "/draft/recalculation")))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.calculation.total").value(0));
        invoicePost(path + "/issue", Map.of("dueDate", "2026-11-20")).andExpect(status().isOk())
            .andExpect(jsonPath("$.data.transfer.status").value("SETTLED"))
            .andExpect(jsonPath("$.data.invoice.payment_status").value("PAID"));
        invoiceWrite(put(waiver), Map.of("active", false, "reason", "Quá muộn")).andExpect(status().isConflict());
    }

    @Test void confirmedMeterSegmentsHandleReplacementResetAndLegacyReading() throws Exception {
        var meter = service("METERED", 100L);
        UUID reading = reading(meter);
        String path = "/api/v1/invoices/host/" + draftId(period);
        mvc.perform(get(path).cookie(hostCookie)).andExpect(status().isOk())
            .andExpect(jsonPath("$.data.lines[1].amount").value(6_525));
        String endpoint = "/api/v1/billing-periods/" + period + "/meter-readings/" + meter.config() + "/segments";
        var segments = List.of(
            segment("2026-11-01T00:00:00+07:00", "2026-11-10T08:00:00+07:00", "120.25", "140.25", "INITIAL", ""),
            segment("2026-11-10T08:00:00+07:00", "2026-11-10T17:00:00+07:00", "700", "730", "REPLACEMENT", "Đổi công tơ lần 1"),
            segment("2026-11-10T17:00:00+07:00", "2026-12-01T00:00:00+07:00", "40", "55", "RESET", "Reset đã xác nhận"));
        String version = meterItemVersion();
        invoiceWrite(put(endpoint), Map.of("version", version, "segments", List.of(segments.getFirst(), segments.getFirst())))
            .andExpect(status().isBadRequest());
        invoiceWrite(put(endpoint), Map.of("version", version, "segments", segments)).andExpect(status().isOk())
            .andExpect(jsonPath("$.data.consumption").value(65)).andExpect(jsonPath("$.data.endIndex").value(55));
        mvc.perform(get(endpoint).cookie(hostCookie)).andExpect(status().isOk())
            .andExpect(jsonPath("$.data.length()").value(3))
            .andExpect(jsonPath("$.data[1].confirmedBy").value(hostAccount.toString()));
        mvc.perform(get(path).cookie(hostCookie)).andExpect(status().isOk())
            .andExpect(jsonPath("$.data.invoice.isStale").value(true))
            .andExpect(jsonPath("$.data.lines[1].amount").value(6_525));
        var preview = invoicePreview(path + "/draft/recalculation");
        assertEquals(1_006_500L, preview.at("/calculation/total").asLong());
        invoicePost(path + "/draft/recalculation", confirmation(preview)).andExpect(status().isOk())
            .andExpect(jsonPath("$.data.calculation.total").value(1_006_500));
        UUID nextPeriod = period(tenancy, DEC, DEC.plusMonths(1));
        UUID previousRequirement = jdbc.queryForObject("select requirement_id from meter_readings where id=?", UUID.class, reading);
        jdbc.update("""
            insert into period_meter_requirements(id,period_id,room_service_id,previous_requirement_id,initial_period,
              basis_at,room_revision_id,service_name,unit,method)
            values(?,?,?,?,false,?,?,'Service','kWh','METERED')
            """, UUID.randomUUID(), nextPeriod, meter.config(), previousRequirement,
            Timestamp.from(DEC.atStartOfDay(ZoneId.of("Asia/Ho_Chi_Minh")).toInstant()), meter.roomRevision());
        mvc.perform(get("/api/v1/meter-readings/items").param("periodIds", nextPeriod.toString()).cookie(hostCookie))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.items[0].startIndex").value(55));
    }

    @Test void manualEditsPreserveOtherLinesAndPastDueNeedsConfirmationAtIssuance() throws Exception {
        String base = "/api/v1/invoices/host/";
        var created = invoicePost(base + "drafts", Map.of("periodId", period, "dueDate", "2026-11-10"))
            .andExpect(status().isOk()).andReturn();
        String id = json.readTree(created.getResponse().getContentAsString()).at("/data/invoiceId").asText();
        String path = base + id;
        invoiceWrite(put(base + "drafts/periods/" + period + "/rent-waiver"), Map.of("active", true, "reason", "Hỗ trợ"))
            .andExpect(status().isOk());
        String recalc = path + "/draft/recalculation";
        invoicePost(recalc, confirmation(invoicePreview(recalc))).andExpect(status().isOk());
        var fee = Map.of("name", "Phí", "kind", "FEE", "amount", 5);
        var discount = Map.of("name", "Giảm trừ dịch vụ", "kind", "DISCOUNT", "amount", 5);
        var result = invoiceWrite(patch(path + "/draft"), Map.of("version", 2, "manualLines", List.of(fee, discount),
            "reason", "Bổ sung khoản điều chỉnh")).andExpect(status().isOk()).andReturn();
        var stored = json.readTree(result.getResponse().getContentAsString()).at("/data/calculation/manualLines");
        String feeId = stored.get(0).path("kind").asText().equals("FEE") ? stored.get(0).path("id").asText() : stored.get(1).path("id").asText();
        invoiceWrite(patch(path + "/draft"), Map.of("version", 3, "reason", "Sửa tên",
            "manualLines", List.of(Map.of("id", feeId, "name", "Phí đã kiểm tra", "kind", "FEE", "amount", 5))))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.calculation.manualLines.length()").value(2))
            .andExpect(jsonPath("$.data.calculation.total").value(0));
        invoicePost(path + "/issue", Map.of()).andExpect(status().isBadRequest());
        invoicePost(path + "/issue", Map.of("confirmPastDue", true)).andExpect(status().isOk())
            .andExpect(jsonPath("$.data.invoice.dueDate").value("2026-11-10"));
    }

    @Test void missingMeterReadingCreatesIncompleteDraft() throws Exception {
        service("METERED", 100L);
        String path = "/api/v1/invoices/host/" + draftId(period);
        mvc.perform(get(path).cookie(hostCookie)).andExpect(status().isOk())
            .andExpect(jsonPath("$.data.invoice.calculationStatus").value("INCOMPLETE"))
            .andExpect(jsonPath("$.data.invoice.calculation.subtotal").value(1_000_000))
            .andExpect(jsonPath("$.data.lines[1].basis.meterReadingPath").isString());
        invoicePost(path + "/issue", Map.of("dueDate", "2026-11-20")).andExpect(status().isConflict());
    }

    @Test
    @org.junit.jupiter.api.condition.EnabledIfSystemProperty(named = "uc4849.benchmark", matches = "true")
    void measuresDraftCreationWithLocalPostgres() throws Exception {
        String endpoint = "/api/v1/invoices/host/drafts";
        service("FIXED", 300L);
        jdbc.update("update rental_contracts set payment_term_days=7 where id=?", contract);
        var all = new ArrayList<UUID>();
        LocalDate start = DEC;
        for (int i = 0; i < 125; i++) all.add(period(tenancy, start.plusDays(i), start.plusDays(i + 1)));
        for (int i = 0; i < 5; i++) draftId(all.get(i));

        long[] single = new long[20];
        for (int i = 0; i < single.length; i++) {
            long begin = System.nanoTime();
            draftId(all.get(i + 5));
            single[i] = System.nanoTime() - begin;
        }
        Arrays.sort(single);
        long begin = System.nanoTime();
        invoicePost(endpoint + "/batch", Map.of("periodIds", all.subList(25, 125))).andExpect(status().isOk())
            .andExpect(jsonPath("$.data.items.length()").value(100))
            .andExpect(jsonPath("$.data.counts.FAILED").value(0));
        double batchMs = (System.nanoTime() - begin) / 1_000_000d;
        System.out.printf(Locale.ROOT, "UC48 benchmark: single p95 %.2f ms (n=20), batch-100 %.2f ms%n",
            single[18] / 1_000_000d, batchMs);
    }

    private Map<String, Object> segment(String from, String to, String start, String end, String event, String reason) {
        return Map.of("fromAt", from, "toAt", to, "startIndex", new java.math.BigDecimal(start),
            "endIndex", new java.math.BigDecimal(end), "event", event, "reason", reason);
    }

    private String meterItemVersion() throws Exception {
        var raw = mvc.perform(get("/api/v1/meter-readings/items").param("periodIds", period.toString()).cookie(hostCookie))
            .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return json.readTree(raw).at("/data/items/0/version").asText();
    }

    private String draftId(UUID periodId) throws Exception {
        var raw = invoicePost("/api/v1/invoices/host/drafts", Map.of("periodId", periodId)).andExpect(status().isOk())
            .andReturn().getResponse().getContentAsString();
        return json.readTree(raw).at("/data/invoiceId").asText();
    }

    private tools.jackson.databind.JsonNode invoicePreview(String path) throws Exception {
        return json.readTree(mvc.perform(get(path).cookie(hostCookie)).andExpect(status().isOk())
            .andReturn().getResponse().getContentAsString()).path("data");
    }

    private Map<String, Object> confirmation(tools.jackson.databind.JsonNode preview) {
        return Map.of("version", preview.path("version").asLong(),
            "sourceFingerprint", preview.at("/calculation/sourceFingerprint").asText());
    }

    @Test void invoiceIssuanceFreezesChargesAndRecipientAndUsesConfirmedBalance() throws Exception {
        var fixed = service("FIXED", 100L, "Internet");
        var bank = UUID.randomUUID();
        jdbc.update("""
            insert into funding_sources(id,host_id,name,name_key,type,bank_code,account_number,account_holder)
            values(?,?,'Bank','bank','BANK','MB','0123456789','NGUYEN VAN A')
            """, bank, host);
        String base = "/api/v1/invoices";
        String id;
        try (var pool = Executors.newFixedThreadPool(2)) {
            Callable<String> create = () -> json.readTree(invoicePost(base + "/host/drafts", Map.of("periodId", period))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString()).at("/data/invoiceId").asText();
            var first = pool.submit(create);
            var second = pool.submit(create);
            id = first.get(15, TimeUnit.SECONDS);
            assertEquals(id, second.get(15, TimeUnit.SECONDS));
        }
        String hostPath = base + "/host/" + id, customerPath = base + "/customer/" + id;
        mvc.perform(get(customerPath).cookie(customerCookie)).andExpect(status().isNotFound());
        mvc.perform(get(base + "/customer").cookie(customerCookie)).andExpect(jsonPath("$.data.items.length()").value(0));
        mvc.perform(get(hostPath).cookie(hostCookie)).andExpect(status().isOk())
            .andExpect(jsonPath("$.data.lines.length()").value(2)).andExpect(jsonPath("$.data.transfer.status").value("DRAFT"));
        var dueDate = Map.of("dueDate", "2026-11-20");
        invoicePost(hostPath + "/issue", dueDate).andExpect(status().is4xxClientError());
        assertEquals("OPEN", jdbc.queryForObject("select status from billing_periods where id=?", String.class, period));
        jdbc.update("""
            insert into room_payment_policies(room_id,host_id,allow_cash,allow_transfer,bank_default_id) values(?,?,false,true,?)
            """, room, host, bank);
        String reference;
        try (var pool = Executors.newFixedThreadPool(2)) {
            Callable<String> issue = () -> json.readTree(invoicePost(hostPath + "/issue", dueDate).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.invoice.total").value(1_000_100))
                .andExpect(jsonPath("$.data.transfer.status").value("READY"))
                .andReturn().getResponse().getContentAsString()).at("/data/transfer/reference").asText();
            var first = pool.submit(issue);
            var second = pool.submit(issue);
            reference = first.get(15, TimeUnit.SECONDS);
            assertEquals(reference, second.get(15, TimeUnit.SECONDS));
        }
        invoicePost(hostPath + "/issue", Map.of("dueDate", "2026-12-20")).andExpect(status().isOk())
            .andExpect(jsonPath("$.data.transfer.reference").value(reference));
        assertEquals("SEALED", jdbc.queryForObject("select status from billing_periods where id=?", String.class, period));
        jdbc.update("update funding_sources set account_number='9999999999' where id=?", bank);
        jdbc.update("update service_price_revisions set unit_price=500 where id=?", fixed.catalogRevision());
        jdbc.update("update rental_contracts set status='TERMINATED' where id=?", contract);
        for (String state : List.of("CONFIRMED", "PENDING", "VOIDED")) {
            jdbc.update("""
                insert into payments(id,host_id,source_id,invoice_id,amount,method,status,paid_at)
                values(?,?,?,?,500000,'BANK_TRANSFER',?,?)
                """, UUID.randomUUID(), host, bank, UUID.fromString(id), state, Timestamp.from(clock.instant()));
        }
        clock.now = Instant.parse("2026-11-21T00:00:00Z");
        hostCookie = cookie(hostAccount);
        customerCookie = cookie(customerAccount);
        long detailStart = System.nanoTime();
        mvc.perform(get(customerPath).cookie(customerCookie)).andExpect(status().isOk())
            .andExpect(jsonPath("$.data.payments.length()").value(3))
            .andExpect(jsonPath("$.data.invoice.total").value(1_000_100))
            .andExpect(jsonPath("$.data.invoice.payment_status").value("PARTIALLY_PAID"))
            .andExpect(jsonPath("$.data.transfer.amount").value(500_100))
            .andExpect(jsonPath("$.data.transfer.accountNumber").value("0123456789"));
        System.out.println("UC52 detail and UC43 PNG through MockMvc: "
            + TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - detailStart) + " ms");
        mvc.perform(get(base + "/host").cookie(hostCookie).param("month", "2026-11").param("overdue", "true")
                .param("paymentStatus", "PARTIALLY_PAID").param("q", reference))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.items.length()").value(1));
        UUID otherAccount = account("CUSTOMER");
        jdbc.update("insert into customers(id,host_id,account_id,full_name) values(?,?,?,'Other')", UUID.randomUUID(), host, otherAccount);
        mvc.perform(get(customerPath).cookie(cookie(otherAccount))).andExpect(status().isForbidden());
        UUID otherHost = account("HOST");
        jdbc.update("insert into hosts(id,account_id,business_name,business_phone,business_email) values(?,?,'Other','+84901234568','other@example.com')",
            UUID.randomUUID(), otherHost);
        mvc.perform(get(hostPath).cookie(cookie(otherHost))).andExpect(status().isForbidden());
        assertEquals(reference, jdbc.queryForObject("select payment_reference from invoices where id=?", String.class, UUID.fromString(id)));
        assertEquals(3, jdbc.queryForObject("select count(*) from payments where invoice_id=?", Integer.class, UUID.fromString(id)));
        jdbc.update("""
            insert into payments(id,host_id,source_id,invoice_id,amount,method,status,paid_at)
            values(?,?,?,?,500100,'BANK_TRANSFER','CONFIRMED',?)
            """, UUID.randomUUID(), host, bank, UUID.fromString(id), Timestamp.from(clock.instant()));
        mvc.perform(get(customerPath).cookie(customerCookie)).andExpect(status().isOk())
            .andExpect(jsonPath("$.data.invoice.is_overdue").value(false))
            .andExpect(jsonPath("$.data.invoice.payment_status").value("PAID"))
            .andExpect(jsonPath("$.data.transfer.status").value("SETTLED"));
    }

    @Test void invoicePagesStayBoundedAndLegacyInvoicesDoNotExposeTransferDetails() throws Exception {
        jdbc.update("""
            insert into billing_periods(id,tenancy_id,from_date,to_date,cycle_start,cycle_end,status)
            select gen_random_uuid(),?, day::date, day::date+1, day::date, day::date+1,'SEALED'
              from generate_series(date '2026-12-01',date '2028-12-31',interval '1 day') day
            """, tenancy);
        jdbc.update("""
            insert into invoices(id,period_id,lifecycle,issued_at)
            select gen_random_uuid(),id,'ISSUED',? from billing_periods where tenancy_id=? and status='SEALED'
            """, Timestamp.from(clock.instant()), tenancy);
        String path = "/api/v1/invoices/customer";
        mvc.perform(get(path).cookie(customerCookie)).andExpect(status().isOk())
            .andExpect(jsonPath("$.data.items.length()").value(20)).andExpect(jsonPath("$.data.hasNext").value(true));
        MvcResult second;
        String statement;
        long listMs;
        Trace.begin();
        try {
            long begin = System.nanoTime();
            second = mvc.perform(get(path).param("page", "1").cookie(customerCookie)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items.length()").value(20)).andReturn();
            listMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - begin);
            statement = Trace.sql.get().stream().filter(sql -> sql.contains("join lateral")
                && sql.contains("limit 21")).findFirst().orElseThrow();
        } finally {
            Trace.end();
        }
        var plan = jdbc.queryForList("explain (analyze, buffers) " + statement, String.class,
            LocalDate.of(2026, 11, 15), host, customer, 20L);
        assertTrue(plan.getFirst().contains("Limit"));
        System.out.println("UC52 PostgreSQL plan: " + String.join(System.lineSeparator(), plan));
        var id = json.readTree(second.getResponse().getContentAsString()).at("/data/items/0/id").asText();
        mvc.perform(get(path + "/" + id).cookie(customerCookie)).andExpect(status().isOk())
            .andExpect(jsonPath("$.data.missingSnapshot").value(true))
            .andExpect(jsonPath("$.data.transfer.status").value("MISSING_INSTRUCTIONS"))
            .andExpect(jsonPath("$.data.transfer.png").doesNotExist());
        System.out.println("UC52 warmed MockMvc 20-row page with 762 legacy invoices: " + listMs + " ms");
    }

    private ResultActions invoicePost(String url, Map<String, ?> body) throws Exception {
        return invoiceWrite(post(url), body);
    }

    private ResultActions invoiceWrite(org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder request,
                                       Map<String, ?> body) throws Exception {
        var csrf = mvc.perform(get("/api/v1/auth/csrf").cookie(hostCookie)).andExpect(status().isOk()).andReturn();
        String token = json.readTree(csrf.getResponse().getContentAsString()).at("/data/token").asText();
        return mvc.perform(request.cookie(hostCookie, csrf.getResponse().getCookie("crm_csrf"))
            .header("X-CSRF-TOKEN", token).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body)));
    }
    @Test void customerSeesAllOpenPeriodsOfMultipleCurrentRooms() throws Exception {
        period(tenancy,DEC,DEC.plusMonths(1));
        var second=tenancy(room(host),customer,NOV,null,"ACTIVE"); period(second,NOV,DEC);
        mvc.perform(get(path("customer")).cookie(customerCookie)).andExpect(status().isOk()).andExpect(jsonPath("$.data.length()").value(3));
    }
    @Test void currentTenancyIncludesOlderStillOpenPeriodsAndDoesNotUseContractEndDate() throws Exception {
        jdbc.update("update rental_contracts set start_date=?,end_date=? where id=?",LocalDate.parse("2026-01-01"),LocalDate.parse("2026-10-01"),contract);
        jdbc.update("update room_tenancies set from_date=? where id=?",LocalDate.parse("2026-01-01"),tenancy);
        period(tenancy,LocalDate.parse("2026-10-01"),NOV);
        mvc.perform(get(path("customer")).cookie(customerCookie)).andExpect(status().isOk()).andExpect(jsonPath("$.data.length()").value(2));
    }
    @Test void meteredFixedQuantityCustomAndDiscountProduceIndependentItems() throws Exception {
        var meter=service("METERED",3500L,"Electricity"); reading(meter);
        service("FIXED",100L,"Fixed");
        var qty=service("QUANTITY",120000L,"Parking"); usage(qty,"2.5",null);
        var custom=service("CUSTOM",99999L,"Manual"); usage(custom,null,0L);
        adjustment("FEE","Repair",150000); adjustment("DISCOUNT","Support",50000);
        detail(hostCookie).andExpect(status().isOk()).andExpect(jsonPath("$.data.items.length()").value(6))
                .andExpect(jsonPath("$.data.summary.totalAmount").value(628475))
                .andExpect(jsonPath("$.data.summary.status").value("FULL"));
        mvc.perform(get(path("customer")+"/"+period).cookie(customerCookie)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.summary.totalAmount").value(628475));
    }
    @Test void missingInputsDoNotUseDefaultQuantityAndZeroRemainsCalculated() throws Exception {
        service("QUANTITY",100L,"Quantity");
        var custom=service("CUSTOM",100L,"Manual"); usage(custom,null,0L);
        detail(hostCookie).andExpect(status().isOk()).andExpect(jsonPath("$.data.summary.status").value("PARTIAL"))
                .andExpect(jsonPath("$.data.summary.totalAmount").value(0)).andExpect(jsonPath("$.data.summary.missingItemsCount").value(1));
    }
    @Test void priceHistoryMissingAtBasisIsNotReplacedWithCurrentPrice() throws Exception {
        var s=service("FIXED",500L);
        jdbc.update("update service_price_revisions set effective_from=? where id=?",Timestamp.from(Instant.parse("2026-11-02T00:00:00Z")),s.catalogRevision());
        detail(hostCookie).andExpect(status().isOk()).andExpect(jsonPath("$.data.summary.status").value("INSUFFICIENT_DATA"))
                .andExpect(jsonPath("$.data.summary.totalAmount").isEmpty()).andExpect(jsonPath("$.data.items[0].amount").isEmpty());
    }
    @Test void roomOverridesPriceWhileProrateComesFromCatalog() throws Exception {
        var s=service("FIXED",100L);
        jdbc.update("update service_price_revisions set unit_price=0 where id=?",s.roomRevision());
        detail(hostCookie).andExpect(status().isOk()).andExpect(jsonPath("$.data.items[0].pricingSource").value("ROOM"))
                .andExpect(jsonPath("$.data.items[0].unitPrice").value(0)).andExpect(jsonPath("$.data.summary.totalAmount").value(0));
    }
    @Test void buildingPriceAndIndependentFalseProrationAreResolvedFromRealRows() throws Exception {
        var s=service("FIXED",100L);
        var building=jdbc.queryForObject("select f.building_id from rooms r join floors f on f.id=r.floor_id where r.id=?",UUID.class,room);
        var config=UUID.randomUUID();
        jdbc.update("insert into building_service_configs(id,building_id,service_id,default_for_new_room,initialized_at,created_at,updated_at) values(?,?,?,false,?,?,?)",
                config,building,s.catalog(),Timestamp.from(ORIGIN),Timestamp.from(ORIGIN),Timestamp.from(ORIGIN));
        jdbc.update("insert into service_price_revisions(id,building_service_config_id,effective_from,unit_price,prorate,enabled) values(?,?,?,201,false,true)",
                UUID.randomUUID(),config,Timestamp.from(ORIGIN));
        detail(hostCookie).andExpect(status().isOk()).andExpect(jsonPath("$.data.items[0].pricingSource").value("BUILDING"))
                .andExpect(jsonPath("$.data.items[0].unitPrice").value(201)).andExpect(jsonPath("$.data.items[0].prorateFactor").value(1));
    }
    @Test void historicallyEnabledServiceRemainsVisibleWhenCatalogIsNowInactive() throws Exception {
        var s=service("FIXED",100L);
        jdbc.update("update catalog_services set active=false where id=?",s.catalog());
        detail(hostCookie).andExpect(status().isOk()).andExpect(jsonPath("$.data.summary.totalAmount").value(100));
        jdbc.update("update service_price_revisions set enabled=false where id=?",s.roomRevision());
        detail(hostCookie).andExpect(status().isOk()).andExpect(jsonPath("$.data.summary.status").value("EMPTY"));
    }
    @Test void partialPeriodUsesOriginalCycleAndRoundsIndependentLines() throws Exception {
        jdbc.update("truncate billing_periods cascade");
        period=UUID.randomUUID();
        jdbc.update("insert into billing_periods(id,tenancy_id,from_date,to_date,cycle_start,cycle_end,status) values(?,?,?,?,?,?,'OPEN')",
                period,tenancy,LocalDate.parse("2026-11-16"),DEC,NOV,DEC);
        service("FIXED",101L,"A"); service("FIXED",1L,"B");
        detail(hostCookie).andExpect(status().isOk()).andExpect(jsonPath("$.data.summary.totalAmount").value(52))
                .andExpect(jsonPath("$.data.items[0].prorateFactor").value(0.5));
    }
    @Test void periodBeforeTenancyStartIsExcludedAndDirectContextIsRejected() throws Exception {
        jdbc.update("update room_tenancies set from_date=? where id=?",NOV.plusDays(1),tenancy);
        mvc.perform(get(path("customer")).cookie(customerCookie)).andExpect(status().isOk()).andExpect(jsonPath("$.code").value("NO_UNCLOSED_PERIODS"));
        mvc.perform(get(path("customer")+"/"+period).cookie(customerCookie)).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("INVALID_CONTEXT_LINK"));
    }
    @Test void recordedUsageWhoseCurrentMethodWasChangedIsInvalidInsteadOfMissing() throws Exception {
        var s=service("QUANTITY",100L); usage(s,"1",null);
        jdbc.update("update catalog_services set method='CUSTOM' where id=?",s.catalog());
        detail(hostCookie).andExpect(status().isUnprocessableEntity()).andExpect(jsonPath("$.code").value("CALCULATION_OR_SOURCE_DATA_INVALID"));
    }
    @Test void expiredAccessCookieIs401() throws Exception {
        clock.now=clock.now.plus(Duration.ofMinutes(16));
        detail(hostCookie).andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("INVALID_SESSION"));
    }
    @Test void closedAndIssuedPeriodsAreExcludedAndDirectAccessConflicts() throws Exception {
        jdbc.update("insert into invoices(id,period_id,lifecycle,issued_at) values(?,?,'ISSUED',?)",UUID.randomUUID(),period,Timestamp.from(clock.instant()));
        mvc.perform(get(path("host")).cookie(hostCookie)).andExpect(status().isOk()).andExpect(jsonPath("$.code").value("NO_UNCLOSED_PERIODS"));
        detail(hostCookie).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("PERIOD_SEALED_OR_INVOICE_ISSUED"));
        var other=period(tenancy,DEC,DEC.plusMonths(1)); jdbc.update("update billing_periods set status='SEALED' where id=?",other);
        mvc.perform(get(path("customer")).cookie(customerCookie)).andExpect(status().isOk()).andExpect(jsonPath("$.data.length()").value(0));
    }
    @Test void draftInvoiceDoesNotAddAnyChargesAndEmptyPeriodHasNoFakeItems() throws Exception {
        jdbc.update("insert into invoices(id,period_id,lifecycle) values(?,?,'DRAFT')",UUID.randomUUID(),period);
        detail(hostCookie).andExpect(status().isOk()).andExpect(jsonPath("$.code").value("NO_APPLICABLE_CHARGES"))
                .andExpect(jsonPath("$.data.items.length()").value(0)).andExpect(jsonPath("$.data.invoiceStatus").value("DRAFT"));
    }
    @Test void noCurrentTenancyAndFutureContractAreEmptyButDirectOldTenancyIsForbidden() throws Exception {
        jdbc.update("update rental_contracts set status='DRAFT' where id=?",contract);
        mvc.perform(get(path("customer")).cookie(customerCookie)).andExpect(status().isOk()).andExpect(jsonPath("$.code").value("NO_ACTIVE_TENANCY"));
        mvc.perform(get(path("customer")+"/"+period).cookie(customerCookie)).andExpect(status().isForbidden());
        jdbc.update("update rental_contracts set status='ACTIVE',start_date=?,end_date=? where id=?",DEC,DEC.plusYears(1),contract);
        mvc.perform(get(path("customer")).cookie(customerCookie)).andExpect(status().isOk()).andExpect(jsonPath("$.code").value("NO_ACTIVE_TENANCY"));
    }
    @Test void tenancyToDateLosesAccessAtVietnamMidnightAndRejectsMatchingEtag() throws Exception {
        jdbc.update("update room_tenancies set to_date=? where id=?",DEC,tenancy);
        clock.now=Instant.parse("2026-11-30T16:59:59Z"); customerCookie=cookie(customerAccount);
        var response=mvc.perform(get(path("customer")+"/"+period).cookie(customerCookie)).andExpect(status().isOk()).andReturn();
        clock.now=Instant.parse("2026-11-30T17:00:00Z");
        mvc.perform(get(path("customer")+"/"+period).cookie(customerCookie).header("If-None-Match",response.getResponse().getHeader("ETag")))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("TENANCY_TERMINATED_OR_MOVED"));
    }
    @Test void movedCustomerCannotReadOldTenancyEvenWhenRoomIsTheSame() throws Exception {
        jdbc.update("update room_tenancies set to_date=? where id=?",DEC,tenancy);
        var next=tenancy(room,customer,DEC,null,"ACTIVE"); var newPeriod=period(next,DEC,DEC.plusMonths(1));
        clock.now=Instant.parse("2026-12-01T03:00:00Z"); customerCookie=cookie(customerAccount);
        mvc.perform(get(path("customer")).cookie(customerCookie)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1)).andExpect(jsonPath("$.data[0].periodId").value(newPeriod.toString()));
        mvc.perform(get(path("customer")+"/"+period).cookie(customerCookie)).andExpect(status().isForbidden());
    }
    @Test void otherCustomersAndHostsCannotReadAnyDetails() throws Exception {
        var otherAccount=account("CUSTOMER"); var otherCustomer=UUID.randomUUID();
        jdbc.update("insert into customers(id,host_id,account_id,full_name) values(?,?,?,'Other')",otherCustomer,host,otherAccount);
        mvc.perform(get(path("customer")+"/"+period).cookie(cookie(otherAccount))).andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("PERIOD_NOT_FOUND"));
        var otherHostAccount=account("HOST");
        jdbc.update("insert into hosts(id,account_id,business_name,business_phone,business_email) values(?,?,'Other','+84901234568','other@example.com')",UUID.randomUUID(),otherHostAccount);
        detail(cookie(otherHostAccount)).andExpect(status().isNotFound());
    }
    @Test void sessionRoleUuidAndCorsChecksUseRealCookies() throws Exception {
        mvc.perform(get(path("host"))).andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("INVALID_SESSION"));
        mvc.perform(get(path("host")).cookie(new Cookie("crm_access","bad"))).andExpect(status().isUnauthorized());
        mvc.perform(get(path("host")).cookie(customerCookie)).andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
        mvc.perform(get(path("customer")).cookie(hostCookie)).andExpect(status().isForbidden());
        mvc.perform(get(path("host")+"/bad").cookie(hostCookie)).andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("MISSING_CONTEXT_FIELDS"));
        mvc.perform(options(path("host")+"/"+period).header("Origin","http://localhost:3000")
                .header("Access-Control-Request-Method","GET").header("Access-Control-Request-Headers","If-None-Match"))
                .andExpect(status().isOk()).andExpect(header().string("Access-Control-Allow-Headers","If-None-Match"));
        jdbc.update("update auth_sessions set revoked_at=? where account_id=?",Timestamp.from(clock.instant()),hostAccount);
        detail(hostCookie).andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("INVALID_SESSION"));
    }
    @Test void etagUnchangedIs304AndChangedSameCountReadingReturnsFresh200() throws Exception {
        var id=reading(service("METERED",100L)); var before=etag();
        mvc.perform(get(path("host")+"/"+period).cookie(hostCookie).header("If-None-Match",before)).andExpect(status().isNotModified());
        jdbc.update("update meter_readings set end_index=186.5,version=version+1 where id=?",id);
        mvc.perform(get(path("host")+"/"+period).cookie(hostCookie).header("If-None-Match",before)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.summary.totalAmount").value(6625));
        assertNotEquals(before,etag());
    }
    @ParameterizedTest @ValueSource(strings={"reading","price","config","fee","invoice","tenancy"})
    void committedChangesBetweenSnapshotsAreDetected(String kind) throws Exception {
        UUID reading=reading(service("METERED",100L));
        AtomicInteger calls=new AtomicInteger();
        doAnswer(invocation-> {
            var result=invocation.callRealMethod();
            if(calls.incrementAndGet()==1) commit(()-> {
                switch(kind) {
                    case "reading" -> jdbc.update("update meter_readings set end_index=end_index+1,version=version+1 where id=?",reading);
                    case "price" -> jdbc.update("update service_price_revisions set unit_price=200 where service_id is not null");
                    case "config" -> jdbc.update("update catalog_services set name='Changed',version=version+1");
                    case "fee" -> adjustment("FEE","Other fee",10);
                    case "invoice" -> jdbc.update("insert into invoices(id,period_id,lifecycle,issued_at) values(?,?,'ISSUED',?)",UUID.randomUUID(),period,Timestamp.from(clock.instant()));
                    case "tenancy" -> jdbc.update("update rental_contracts set status='TERMINATED' where id=?",contract);
                }
            });
            return result;
        }).when(repository).snapshot(eq(period),any(),any());
        String role=kind.equals("tenancy")?"customer":"host";
        mvc.perform(get(path(role)+"/"+period).cookie(role.equals("host")?hostCookie:customerCookie))
                .andExpect(status().is(kind.equals("tenancy")?403:409))
                .andExpect(jsonPath("$.code").value(kind.equals("tenancy")?"TENANCY_TERMINATED_OR_MOVED":
                        kind.equals("invoice")?"PERIOD_SEALED_OR_INVOICE_ISSUED":"CONTEXT_STALE_CONCURRENCY_CONFLICT"));
    }
    @Test void reloadDatabaseFailureIs500WithStaleFlagAndNoLeakedDetails() throws Exception {
        var token=etag();
        jdbc.execute("alter table service_usages rename to uc39_unavailable_usages");
        try {
            detail(hostCookie).andExpect(status().isInternalServerError()).andExpect(jsonPath("$.code").value("DATA_ACCESS_ERROR"));
            mvc.perform(get(path("host")+"/"+period).cookie(hostCookie).header("If-None-Match",token))
                    .andExpect(status().isInternalServerError()).andExpect(jsonPath("$.code").value("RELOAD_FAILED_KEEPING_STALE"))
                    .andExpect(jsonPath("$.isStale").value(true)).andExpect(jsonPath("$.data").doesNotExist());
        } finally { jdbc.execute("alter table uc39_unavailable_usages rename to service_usages"); }
    }
    @Test void duplicateCustomAndFeeAre422AndNoSourceIsSilentlyDropped() throws Exception {
        usage(service("CUSTOM",100L,"Service"),null,100L); adjustment("FEE"," service ",100);
        detail(hostCookie).andExpect(status().isUnprocessableEntity()).andExpect(jsonPath("$.code").value("CALCULATION_OR_SOURCE_DATA_INVALID"));
    }
    @Test void getSuccessFailureAnd304ExecuteNoDmlAndLeaveAllRowsUntouched() throws Exception {
        service("FIXED",100L); var before=databaseDigest();
        doAnswer(invocation-> {
            assertEquals("on",jdbc.queryForObject("select current_setting('transaction_read_only')",String.class));
            return invocation.callRealMethod();
        }).when(repository).snapshot(eq(period),any(),any());
        Trace.begin();
        try {
            var tag=etag();
            mvc.perform(get(path("host")+"/"+period).cookie(hostCookie).header("If-None-Match",tag)).andExpect(status().isNotModified());
            mvc.perform(get(path("host")+"/bad").cookie(hostCookie)).andExpect(status().isBadRequest());
            mvc.perform(get(path("host")+"/"+UUID.randomUUID()).cookie(hostCookie)).andExpect(status().isNotFound());
            assertTrue(Trace.readOnly.get(),"UC39 must ask JDBC for a read-only transaction");
            assertFalse(Trace.sql.get().isEmpty());
            assertTrue(Trace.sql.get().stream().noneMatch(s->s.matches("(?is).*\\b(insert\\s+into|update\\s+\\w+\\s+set|delete\\s+from|truncate|alter|create)\\b.*")),Trace.sql.get().toString());
        } finally { Trace.end(); }
        assertEquals(before,databaseDigest());
    }
    @Test void openApiPublishesCookieConditionalGetAndErrorContracts() throws Exception {
        mvc.perform(get("/v3/api-docs")).andExpect(status().isOk())
                .andExpect(jsonPath("$.paths['/api/v1/provisional-charges/host/periods/{periodId}'].get.responses['304']").exists())
                .andExpect(jsonPath("$.paths['/api/v1/provisional-charges/customer/periods/{periodId}'].get.responses['422']").exists())
                .andExpect(jsonPath("$.components.securitySchemes.accessCookie.name").value("crm_access"));
    }
    Map<String,String> databaseDigest() throws Exception {
        var result=new TreeMap<String,String>();
        for(String table:List.of("accounts","auth_sessions","contracts","rental_contracts","room_tenancies","room_service_configs","catalog_services",
                "service_price_revisions","billing_periods","invoices","period_meter_requirements","meter_readings","service_usages","period_adjustments")) {
            var data=jdbc.queryForObject("select coalesce(jsonb_agg(to_jsonb(t) order by id)::text,'[]') from "+table+" t",String.class);
            result.put(table,HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(data.getBytes(StandardCharsets.UTF_8))));
        }
        return result;
    }
    void commit(Runnable mutation) throws Exception {
        try(var pool=Executors.newSingleThreadExecutor()) { pool.submit(mutation).get(10,TimeUnit.SECONDS); }
    }
    static class TestClock extends Clock {
        volatile Instant now=Instant.parse("2026-11-15T08:00:00Z");
        public ZoneId getZone(){return ZoneOffset.UTC;}
        public Clock withZone(ZoneId zone){return this;}
        public Instant instant(){return now;}
    }
    @TestConfiguration(proxyBeanMethods=false)
    static class Config {
        @Bean @Primary TestClock testClock() { return new TestClock(); }
        @Bean static BeanPostProcessor traceDataSource() {
            return new BeanPostProcessor() {
                @Override public Object postProcessAfterInitialization(Object bean,String name) {
                    if(!(bean instanceof DataSource source)) return bean;
                    return new DelegatingDataSource(source) {
                        @Override public Connection getConnection() throws SQLException { return Trace.connection(super.getConnection()); }
                        @Override public Connection getConnection(String user,String password) throws SQLException { return Trace.connection(super.getConnection(user,password)); }
                    };
                }
            };
        }
    }
    static class Trace {
        static ThreadLocal<List<String>> sql=new ThreadLocal<>();
        static ThreadLocal<Boolean> readOnly=ThreadLocal.withInitial(()->false);
        static void begin(){sql.set(new ArrayList<>());readOnly.set(false);}
        static void end(){sql.remove();readOnly.remove();}
        static Connection connection(Connection connection) {
            return (Connection)Proxy.newProxyInstance(Connection.class.getClassLoader(),new Class<?>[]{Connection.class},(proxy,method,args)-> {
                if(sql.get()!=null && method.getName().equals("prepareStatement") && args[0] instanceof String statement) sql.get().add(statement);
                if(sql.get()!=null && method.getName().equals("setReadOnly") && Boolean.TRUE.equals(args[0])) readOnly.set(true);
                try {
                    Object result=method.invoke(connection,args);
                    if(result instanceof Statement statement && method.getName().equals("createStatement"))
                        return Proxy.newProxyInstance(Statement.class.getClassLoader(),new Class<?>[]{Statement.class},(sp,sm,sa)-> {
                            if(sql.get()!=null && sa!=null && sa.length>0 && sa[0] instanceof String text) sql.get().add(text);
                            try { return sm.invoke(statement,sa); }
                            catch(InvocationTargetException e){throw e.getCause();}
                        });
                    return result;
                }
                catch(InvocationTargetException e){throw e.getCause();}
            });
        }
    }
}
