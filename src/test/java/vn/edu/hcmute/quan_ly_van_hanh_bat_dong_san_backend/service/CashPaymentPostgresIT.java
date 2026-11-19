package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service;

import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.ObjectMapper;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.notification.PaymentNotifications;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.SessionService;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {"spring.flyway.enabled=true", "spring.jpa.hibernate.ddl-auto=validate",
    "spring.datasource.driver-class-name=org.postgresql.Driver"})
@AutoConfigureMockMvc
class CashPaymentPostgresIT {
    private static PostgreSQLContainer postgres;
    private static final Instant PAID_AT = Instant.parse("2025-01-01T00:00:00Z");

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        String url = System.getenv("UC44_TEST_JDBC_URL");
        if (url != null && !url.isBlank()) {
            if (!url.matches("jdbc:postgresql://(?:127\\.0\\.0\\.1|localhost)(?::[0-9]+)?/uc44_test(?:_[A-Za-z0-9]+)?")) {
                throw new IllegalArgumentException("Use a dedicated local uc44_test database");
            }
            registry.add("spring.datasource.url", () -> url);
            registry.add("spring.datasource.username", () -> System.getenv().getOrDefault("UC44_TEST_DB_USER", "uc44_test"));
            registry.add("spring.datasource.password", () -> System.getenv().getOrDefault("UC44_TEST_DB_PASSWORD", ""));
        } else {
            postgres = new PostgreSQLContainer("postgres:18-alpine");
            postgres.start();
            registry.add("spring.datasource.url", postgres::getJdbcUrl);
            registry.add("spring.datasource.username", postgres::getUsername);
            registry.add("spring.datasource.password", postgres::getPassword);
        }
    }

    @AfterAll
    static void stopContainer() {
        if (postgres != null) postgres.stop();
    }

    @Autowired JdbcTemplate jdbc;
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired SessionService sessions;
    @Autowired PaymentNotifications notifications;
    @Autowired InvoiceCashLedger ledger;
    @Autowired TransactionTemplate transactions;
    UUID host, room, customer, invoice, cash, tenancy;
    Cookie hostCookie, csrfCookie;
    String csrf;

    @BeforeEach
    void fixture() throws Exception {
        jdbc.execute("truncate table accounts cascade");
        UUID hostAccount = account("HOST");
        host = UUID.randomUUID();
        jdbc.update("insert into hosts(id,account_id,business_name,business_phone,business_email) values(?,?,'Host','+84901234567',?)",
            host, hostAccount, host + "@example.com");
        customer = UUID.randomUUID();
        jdbc.update("insert into customers(id,host_id,full_name) values(?,?,'Tenant')", customer, host);
        UUID area = UUID.randomUUID(), building = UUID.randomUUID(), floor = UUID.randomUUID();
        room = UUID.randomUUID();
        jdbc.update("insert into areas(id,host_id,name,active,created_at) values(?,?,'Area',true,now())", area, host);
        jdbc.update("insert into buildings(id,area_id,name,active,created_at) values(?,?,'Building',true,now())", building, area);
        jdbc.update("insert into floors(id,building_id,name,level,created_at) values(?,?,'Floor',1,now())", floor, building);
        jdbc.update("""
            insert into rooms(id,floor_id,code,name,area,default_rent,default_deposit,maintenance,created_at)
            values(?,?,'P101','Room',20,1000,0,false,now())
            """, room, floor);
        UUID contract = UUID.randomUUID();
        tenancy = UUID.randomUUID();
        jdbc.update("""
            insert into contracts(id,host_id,customer_id,contract_number,contract_type,created_at,updated_at)
            values(?,?,?,?,'RENTAL',now(),now())
            """, contract, host, customer, contract.toString());
        jdbc.update("insert into rental_contracts(id,start_date,end_date,status) values(?,'2025-01-01','2027-01-01','ACTIVE')", contract);
        jdbc.update("insert into room_tenancies(id,rental_contract_id,room_id,from_date,rent) values(?,?,?,'2025-01-01',1000)",
            tenancy, contract, room);
        invoice = invoice("2025-01-01", "2025-02-01");
        cash = source("cash");
        jdbc.update("insert into room_payment_policies(room_id,host_id,allow_cash,allow_transfer,cash_default_id) values(?,?,true,false,?)",
            room, host, cash);
        hostCookie = cookie(hostAccount);
        var response = mvc.perform(get("/api/v1/auth/csrf").cookie(hostCookie)).andExpect(status().isOk()).andReturn().getResponse();
        csrfCookie = response.getCookie("crm_csrf");
        csrf = json.readTree(response.getContentAsString()).at("/data/token").asText();
    }

    @Test
    void partialThenFullWithRetryAndDeferredDelivery() throws Exception {
        UUID other = source("other");
        mvc.perform(get(path(invoice) + "/cash-payment-context").cookie(hostCookie))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.defaultFundingSourceId").value(cash.toString()));
        var first = postPayment(invoice, "first", 200, 1000, other).andExpect(status().isCreated())
            .andExpect(jsonPath("$.data.paymentStatus").value("PARTIALLY_PAID")).andReturn().getResponse();
        var firstData = json.readTree(first.getContentAsString()).get("data");
        UUID payment = UUID.fromString(firstData.get("paymentId").asText());
        UUID entry = UUID.fromString(firstData.get("cashEntryId").asText());
        assertEquals(entry, transactions.execute(tx -> ledger.record(payment, new InvoiceCashLedger.Scope(null, null, null),
            "duplicate", PAID_AT)));
        assertEquals("Thu thanh toán đợt 1 cho hóa đơn " + invoice,
            jdbc.queryForObject("select note from cash_entries where id=?", String.class, entry));
        postPayment(invoice, "next", 300, 800, cash).andExpect(status().isCreated())
            .andExpect(jsonPath("$.data.remaining").value(500));
        postPayment(invoice, "last", 500, 500, cash).andExpect(status().isCreated())
            .andExpect(jsonPath("$.data.paymentStatus").value("PAID"));
        postPayment(invoice, "first", 200, 1000, other).andExpect(status().isCreated())
            .andExpect(content().json(first.getContentAsString()));
        postPayment(invoice, "first", 201, 1000, other).andExpect(status().isConflict());
        assertEquals(200, balance(other));
        assertEquals(800, balance(cash));
        notifications.dispatchPending();
        assertEquals(0, delivered());
        assertEquals(3, jdbc.queryForObject("select count(*) from notification_delivery_attempts where status='PENDING'", Integer.class));
        UUID linked = account("CUSTOMER");
        jdbc.update("update customers set account_id=? where id=?", linked, customer);
        jdbc.update("update notification_delivery_attempts set status='RUNNING',lease_until=now()-interval '1 minute'");
        notifications.dispatchPending();
        notifications.dispatchPending();
        assertEquals(3, delivered());
        mvc.perform(get("/api/v1/notifications/customer").cookie(cookie(linked)))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.items.length()").value(3));
        UUID unrelated = account("CUSTOMER");
        jdbc.update("insert into customers(id,host_id,account_id,full_name) values(?,?,?,'Other tenant')",
            UUID.randomUUID(), host, unrelated);
        mvc.perform(get("/api/v1/notifications/customer").cookie(cookie(unrelated)))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.items").isEmpty());
        mvc.perform(get(path(invoice) + "/cash-payment-context").cookie(hostCookie)).andExpect(status().isConflict());
        assertThrows(org.springframework.dao.DataIntegrityViolationException.class,
            () -> jdbc.update("update cash_entries set note='changed' where id=?", entry));
    }

    @Test
    void invalidPaymentAndEnqueueFailureDoNotLeaveFinancialRecords() throws Exception {
        postPayment(invoice, "fraction", 1.5, 1000, cash).andExpect(status().isBadRequest());
        postPayment(invoice, "zero", 0, 1000, cash).andExpect(status().isBadRequest());
        postPayment(invoice, "stale", 200, 999, cash).andExpect(status().isConflict());
        postPayment(invoice, "exceeds", 1001, 1000, cash).andExpect(status().isBadRequest());
        jdbc.update("update funding_sources set active=false where id=?", cash);
        postPayment(invoice, "inactive", 200, 1000, cash).andExpect(status().isConflict());
        mvc.perform(get(path(invoice) + "/cash-payment-context").cookie(hostCookie))
            .andExpect(status().isConflict());
        jdbc.update("update funding_sources set active=true where id=?", cash);
        jdbc.execute("""
            alter table notifications add constraint uc44_test_notification_failure
            check (payment_id is null) not valid
            """);
        try {
            postPayment(invoice, "retryable", 200, 1000, cash).andExpect(status().is5xxServerError());
            assertEquals(0, balance(cash));
            assertEquals(0, jdbc.queryForObject("select count(*) from payments where invoice_id=?", Integer.class, invoice));
        } finally {
            jdbc.execute("alter table notifications drop constraint uc44_test_notification_failure");
        }
        postPayment(invoice, "retryable", 200, 1000, cash).andExpect(status().isCreated());
        UUID fallback = source("fallback");
        jdbc.update("update funding_sources set active=false where id=?", cash);
        mvc.perform(get(path(invoice) + "/cash-payment-context").cookie(hostCookie))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.defaultFundingSourceId").isEmpty());
        jdbc.update("update room_payment_policies set allow_cash=false,cash_default_id=null,allow_transfer=true,bank_default_id=? where room_id=?",
            bankSource(), room);
        postPayment(invoice, "blocked-policy", 1000, 1000, fallback).andExpect(status().isConflict());
    }

    @Test
    void concurrentInvoicesAndConflictingUpdatesPreserveBalances() throws Exception {
        UUID otherInvoice = invoice("2025-02-01", "2025-03-01");
        try (var pool = Executors.newFixedThreadPool(2)) {
            var first = pool.submit(() -> httpStatus(invoice, "a", 100, 1000));
            var second = pool.submit(() -> httpStatus(otherInvoice, "b", 200, 1000));
            assertEquals(201, first.get(15, TimeUnit.SECONDS));
            assertEquals(201, second.get(15, TimeUnit.SECONDS));
            var third = pool.submit(() -> httpStatus(invoice, "c", 300, 900));
            var fourth = pool.submit(() -> httpStatus(invoice, "d", 300, 900));
            assertEquals(java.util.List.of(201, 409), java.util.stream.Stream.of(
                third.get(15, TimeUnit.SECONDS), fourth.get(15, TimeUnit.SECONDS)).sorted().toList());
        }
        assertEquals(600, balance(cash));
    }

    @Test
    void sourceDeactivationWinsBeforePaymentAcquiresLockedRow() throws Exception {
        try (var pool = Executors.newSingleThreadExecutor()) {
            var outcome = transactions.execute(tx -> {
                jdbc.update("update funding_sources set active=false where id=?", cash);
                var request = pool.submit(() -> httpStatus(invoice, "deactivation", 200, 1000));
                long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
                while (System.nanoTime() < deadline) {
                    jdbc.execute("select pg_stat_clear_snapshot()");
                    if (Boolean.TRUE.equals(jdbc.queryForObject("""
                        select exists(select 1 from pg_stat_activity where datname=current_database()
                            and pg_backend_pid()=any(pg_blocking_pids(pid)))
                        """, Boolean.class))) return request;
                    java.util.concurrent.locks.LockSupport.parkNanos(TimeUnit.MILLISECONDS.toNanos(20));
                }
                fail("Payment did not wait on the funding source lock");
                return request;
            });
            assertEquals(409, outcome.get(15, TimeUnit.SECONDS));
        }
        assertEquals(0, balance(cash));
    }

    private int httpStatus(UUID id, String key, long amount, long expected) throws Exception {
        return postPayment(id, key, amount, expected, cash).andReturn().getResponse().getStatus();
    }

    private long balance(UUID source) {
        return jdbc.queryForObject("select available_balance from funding_source_balances where source_id=?", Long.class, source);
    }

    private int delivered() {
        return jdbc.queryForObject("select count(*) from notification_receipts where customer_id=? and delivered_at is not null",
            Integer.class, customer);
    }

    private UUID invoice(String from, String to) {
        UUID period = UUID.randomUUID(), id = UUID.randomUUID();
        var start = java.time.LocalDate.parse(from);
        var end = java.time.LocalDate.parse(to);
        jdbc.update("""
            insert into billing_periods(id,tenancy_id,from_date,to_date,cycle_start,cycle_end,status)
            values(?,?,?,?,?,?,'SEALED')
            """, period, tenancy, start, end, start, end);
        jdbc.update("""
            insert into invoices(id,period_id,lifecycle,issued_at,number,payment_reference,issued_snapshot,due_date)
            values(?,?,'ISSUED',now(),?,?,'{"total":1000}'::jsonb,'2025-03-15')
            """, id, period, id.toString(), id.toString().substring(0, 20));
        return id;
    }

    private UUID source(String name) {
        UUID id = UUID.randomUUID();
        jdbc.update("insert into funding_sources(id,host_id,name,name_key,type) values(?,?,?,?,'CASH')", id, host, name, name);
        return id;
    }

    private UUID bankSource() {
        UUID id = UUID.randomUUID();
        jdbc.update("""
            insert into funding_sources(id,host_id,name,name_key,type,bank_code,account_number,account_holder)
            values(?,?,'bank','bank','BANK','VCB','123456789','Test')
            """, id, host);
        return id;
    }

    private UUID account(String role) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
            insert into accounts(id,login_name,login_name_norm,password_hash,role,status,created_at)
            values(?,?,?,'unused',?,'ACTIVE',now())
            """, id, id.toString(), id.toString(), role);
        return id;
    }

    private Cookie cookie(UUID account) {
        return new Cookie("crm_access", sessions.create(account).accessToken());
    }

    private ResultActions postPayment(UUID id, String key, Number amount, long expected, UUID source) throws Exception {
        return mvc.perform(post(path(id) + "/cash-payments").cookie(hostCookie, csrfCookie)
            .header("Idempotency-Key", key).header("X-CSRF-TOKEN", csrf).contentType("application/json")
            .content(json.writeValueAsString(Map.of("amount", amount, "expectedRemaining", expected,
                "fundingSourceId", source, "paidAt", PAID_AT, "note", "cash note"))));
    }

    private static String path(UUID id) {
        return "/api/v1/invoices/host/" + id;
    }
}
