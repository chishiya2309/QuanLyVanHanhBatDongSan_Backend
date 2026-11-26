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

    @Test
    void financeCombinesConfirmedLedgerAndTracesHistoricalCorrections() throws Exception {
        UUID second = source("second");
        postPayment(invoice, "first", 200, 1000, cash).andExpect(status().isCreated());
        postPayment(invoice, "second", 200, 800, cash).andExpect(status().isCreated());
        postPayment(invoice, "first", 200, 1000, cash).andExpect(status().isCreated());
        var manual = confirmed("/manual", "manual", Map.of("sourceId", cash, "amount", 100,
                "method", "CASH", "occurredAt", "2025-01-05T17:00:00Z", "category", "MAINTENANCE", "roomId", room));
        assertEquals(manual, confirmed("/manual", "manual", Map.of("sourceId", cash, "amount", 100,
                "method", "CASH", "occurredAt", "2025-01-05T17:00:00Z", "category", "MAINTENANCE", "roomId", room)));
        confirmLedger("/manual", "manual", Map.of("sourceId", cash, "amount", 110, "method", "CASH",
                "occurredAt", PAID_AT, "category", "MAINTENANCE")).andExpect(status().isConflict());
        var reversal = confirmed("/" + manual + "/corrections", "fix",
                Map.of("replacementAmount", 80, "reason", "Nhập sai số tiền"));
        confirmed("/transfers", "move", Map.of("fromSourceId", cash, "toSourceId", second, "amount", 30,
                "method", "CASH", "occurredAt", "2025-01-06T03:00:00Z"));

        finance("2025-01-01", "2025-01-31")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.granularity").value("DAY"))
                .andExpect(jsonPath("$.data.totalIn").value(400))
                .andExpect(jsonPath("$.data.totalOut").value(80))
                .andExpect(jsonPath("$.data.cashFlow").value(320))
                .andExpect(jsonPath("$.data.byDay.length()").value(31))
                .andExpect(jsonPath("$.data.byDay[4].totalOut").value(0))
                .andExpect(jsonPath("$.data.byDay[5].totalOut").value(80))
                .andExpect(jsonPath("$.data.byDay[5].transferOut").value(30))
                .andExpect(jsonPath("$.data.byMonth[0].cashFlow").value(320));
        finance("2025-01-01", "2025-02-01").andExpect(status().isOk())
                .andExpect(jsonPath("$.data.granularity").value("MONTH"))
                .andExpect(jsonPath("$.data.byMonth[1].cashFlow").value(0));
        mvc.perform(get("/api/v1/reports/finance").cookie(hostCookie)
                        .param("fromDate", "2025-01-01").param("toDate", "2025-01-31")
                        .param("sourceId", cash.toString()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.transferOut").value(30))
                .andExpect(jsonPath("$.data.transferIn").value(0));
        mvc.perform(get("/api/v1/reports/finance").cookie(hostCookie)
                        .param("fromDate", "2025-01-01").param("toDate", "2025-01-31")
                        .param("roomId", room.toString()).param("sourceId", cash.toString())
                        .param("transactionCategory", "BUSINESS_REVENUE", "MAINTENANCE"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.cashFlow").value(320))
                .andExpect(jsonPath("$.data.transferOut").value(0));
        mvc.perform(get("/api/v1/cash-ledger").cookie(hostCookie)
                        .param("fromDate", "2025-01-06").param("toDate", "2025-01-06")
                        .param("dimension", "category").param("groupKey", "MAINTENANCE").param("size", "2"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.totalElements").value(3))
                .andExpect(jsonPath("$.data.items.length()").value(2));
        mvc.perform(get("/api/v1/cash-ledger").cookie(hostCookie)
                        .param("fromDate", "2025-01-06").param("toDate", "2025-01-06")
                        .param("dimension", "category").param("groupKey", "MAINTENANCE"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[?(@.id == '%s')].adjustments[*]", manual)
                        .value(org.hamcrest.Matchers.hasItem(reversal.toString())));
        assertEquals(290, balance(cash));
        assertEquals(30, balance(second));
        finance("2025-02-02", "2025-02-03").andExpect(status().isOk())
                .andExpect(jsonPath("$.data.byMonth").isEmpty())
                .andExpect(jsonPath("$.data.totalIn").value(0));
        finance("2025-02-03", "2025-02-02").andExpect(status().isBadRequest());

        confirmed("/manual", "actual-refund", Map.of("sourceId", cash, "amount", 25, "method", "CASH",
                "occurredAt", "2025-02-03T00:00:00Z", "category", "REFUND"));
        finance("2025-02-03", "2025-02-03").andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalIn").value(0))
                .andExpect(jsonPath("$.data.totalOut").value(25));
        finance("2025-01-01", "2025-01-31").andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalOut").value(80));
    }

    @Test
    void profitLossReconcilesAcrossPagesAndSeparatesUnidentifiedCash() throws Exception {
        postPayment(invoice, "part-a", 200, 1000, cash).andExpect(status().isCreated());
        postPayment(invoice, "part-b", 200, 800, cash).andExpect(status().isCreated());
        postPayment(invoice, "part-a", 200, 1000, cash).andExpect(status().isCreated());
        var manual = profitLossCash("expense", "MAINTENANCE", 100, "Bảo trì", room);
        confirmed("/" + manual + "/corrections", "uc74-fix", Map.of("replacementAmount", 80, "reason", "Sửa số tiền"));
        profitLossCash("common", "OPERATING_EXPENSE", 20, "Chi phí chung chưa phân bổ", null);
        profitLossCash("rent", "RENT", 50, "Thu ngoài hóa đơn", room);
        profitLossCash("rent-refund", "REFUND", 25, "Hoàn tiền thuê", room);
        profitLossCash("overpayment", "REFUND", 10, "Hoàn thanh toán thừa", room);
        profitLossCash("wrong-transfer", "REFUND", 5, "Hoàn chuyển nhầm", null);
        var unknownRefund = profitLossCash("refund-unknown", "REFUND", 7, "Hoàn tiền", null);
        profitLossCash("other-in", "OTHER_IN", 30, "Mô tả: tiền thuê", null);
        profitLossCash("other-out", "OTHER_OUT", 11, "Mô tả: chi vận hành", null);

        profitLoss("", "2025-01-31").andExpect(status().isOk())
                .andExpect(jsonPath("$.data.revenue").value(450))
                .andExpect(jsonPath("$.data.expense").value(100))
                .andExpect(jsonPath("$.data.profit").value(350))
                .andExpect(jsonPath("$.data.profitMargin").value(77.78))
                .andExpect(jsonPath("$.data.granularity").value("DAY"))
                .andExpect(jsonPath("$.data.byPeriod.length()").value(31))
                .andExpect(jsonPath("$.data.byBuilding[0].directExpense").value(80))
                .andExpect(jsonPath("$.data.byRoom[0].directContribution").value(370))
                .andExpect(jsonPath("$.data.unallocated.expense").value(20))
                .andExpect(jsonPath("$.data.provisional").value(true))
                .andExpect(jsonPath("$.data.unknown.count").value(6))
                .andExpect(jsonPath("$.data.unknown.totalIn").value(30))
                .andExpect(jsonPath("$.data.unknown.totalOut").value(58));
        profitLoss("", "2025-02-01").andExpect(status().isOk())
                .andExpect(jsonPath("$.data.granularity").value("MONTH"))
                .andExpect(jsonPath("$.data.byPeriod[1].partial").value(true))
                .andExpect(jsonPath("$.data.byPeriod[1].totals.profit").value(0));
        profitLoss("/details", "2025-01-31", "metric", "UNKNOWN", "size", "2", "page", "1")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(6))
                .andExpect(jsonPath("$.data.totalContribution").value(88))
                .andExpect(jsonPath("$.data.entries.length()").value(2));
        profitLoss("/details", "2025-01-31", "size", "2", "page", "1").andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalContribution").value(350))
                .andExpect(jsonPath("$.data.totalElements").value(7));
        profitLoss("", "2025-01-31", "roomId", room.toString()).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.directContribution").value(370));
        finance("2025-01-01", "2025-01-31").andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalIn").value(480))
                .andExpect(jsonPath("$.data.totalOut").value(158));
        mvc.perform(get("/api/v1/cash-ledger").cookie(hostCookie).param("fromDate", "2025-01-01")
                        .param("toDate", "2025-01-31").param("transactionCategory", "REFUND"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.totalElements").value(4));
        mvc.perform(get("/api/v1/cash-ledger").cookie(hostCookie).param("fromDate", "2025-01-01")
                        .param("toDate", "2025-01-31").param("entryId", unknownRefund.toString()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.totalElements").value(1))
                .andExpect(jsonPath("$.data.items[0].id").value(unknownRefund.toString()));
    }

    @Test
    void expenseBreakdownReconcilesWithProfitLossAndLedgerAcrossPeriodsAndPages() throws Exception {
        var maintenance = profitLossCash("uc75-expense", "MAINTENANCE", 100, "Bảo trì", room);
        confirmed("/" + maintenance + "/corrections", "uc75-fix",
                Map.of("replacementAmount", 80, "reason", "Sửa số tiền"));
        profitLossCash("uc75-common", "OPERATING_EXPENSE", 20, "Chi phí chung", null);
        profitLossCash("uc75-unknown", "REFUND", 7, "Hoàn tiền", null);

        profitLoss("", "2025-01-31").andExpect(status().isOk())
                .andExpect(jsonPath("$.data.expense").value(100));
        var report = get("/api/v1/reports/expense-breakdown").cookie(hostCookie)
                .param("fromDate", "2025-01-01").param("toDate", "2025-01-31")
                .param("periodType", "MONTH");
        mvc.perform(report).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.current.totalNetExpense").value(100))
                .andExpect(jsonPath("$.data.current.totalExpenseDeductions").value(0))
                .andExpect(jsonPath("$.data.current.unknown.totalOut").value(7))
                .andExpect(jsonPath("$.data.current.expenseWithoutProperty").value(20))
                .andExpect(jsonPath("$.data.deductionRecognitionSupported").value(false))
                .andExpect(jsonPath("$.data.categories[0].code").value("MAINTENANCE"))
                .andExpect(jsonPath("$.data.categories[0].ratio").value(80.0))
                .andExpect(jsonPath("$.data.categories[0].currentDrillDown.financialImpact").value("OPERATING_EXPENSE"));
        mvc.perform(report.param("roomId", room.toString())).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.current.totalNetExpense").value(80))
                .andExpect(jsonPath("$.data.current.unknown.count").value(0));
        mvc.perform(get("/api/v1/reports/expense-breakdown").cookie(hostCookie)
                        .param("roomId", UUID.randomUUID().toString())).andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/reports/expense-breakdown").cookie(hostCookie)
                        .param("fromDate", "2025-02-01").param("toDate", "2025-02-28").param("periodType", "MONTH"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.current.hasExpenseData").value(false))
                .andExpect(jsonPath("$.data.previous.totalNetExpense").value(100))
                .andExpect(jsonPath("$.data.categories[0].previousDrillDown.toDate").value("2025-01-31"))
                .andExpect(jsonPath("$.data.expenseDelta").value(-100));
        var otherHost = UUID.randomUUID();
        var otherArea = UUID.randomUUID();
        jdbc.update("insert into hosts(id,account_id,business_name,business_phone,business_email) values(?,?,'Other','+84901234568',?)",
                otherHost, account("HOST"), otherHost + "@example.com");
        jdbc.update("insert into areas(id,host_id,name,active,created_at) values(?,?,'Other area',true,now())",
                otherArea, otherHost);
        mvc.perform(get("/api/v1/reports/expense-breakdown").cookie(hostCookie).param("areaId", otherArea.toString()))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/cash-ledger").cookie(hostCookie)
                        .param("fromDate", "2025-01-01").param("toDate", "2025-01-31")
                        .param("financialImpact", "OPERATING_EXPENSE").param("areaId", otherArea.toString()))
                .andExpect(status().isNotFound());
        long contribution = 0;
        for (int page = 0; page < 3; page++) {
            var result = mvc.perform(get("/api/v1/cash-ledger").cookie(hostCookie)
                            .param("fromDate", "2025-01-01").param("toDate", "2025-01-31")
                            .param("financialImpact", "OPERATING_EXPENSE").param("financialCategoryCode", "MAINTENANCE")
                            .param("size", "1").param("page", Integer.toString(page)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.totalElements").value(3))
                    .andExpect(jsonPath("$.data.totalContribution").value(80))
                    .andReturn();
            contribution += json.readTree(result.getResponse().getContentAsString())
                    .path("data").path("items").get(0).path("reportAmount").asLong();
        }
        assertEquals(80L, contribution);
        mvc.perform(get("/api/v1/cash-ledger").cookie(hostCookie)
                        .param("fromDate", "2025-01-01").param("toDate", "2025-01-31")
                        .param("financialImpact", "UNKNOWN"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.totalContribution").value(7));
        mvc.perform(get("/api/v1/cash-ledger").cookie(hostCookie)
                        .param("fromDate", "2025-01-01").param("toDate", "2025-01-31")
                        .param("transactionCategory", "REFUND"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.totalElements").value(1))
                .andExpect(jsonPath("$.data.totalContribution").doesNotExist());
    }

    @Test
    void measuresProfitLossWithTenThousandLedgerRows() throws Exception {
        insertTenThousandExpenses();
        for (int i = 0; i < 5; i++) profitLoss("", "2025-01-31").andExpect(status().isOk());
        long[] samples = new long[30];
        for (int i = 0; i < samples.length; i++) {
            long start = System.nanoTime();
            profitLoss("", "2025-01-31").andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.expense").value(100000))
                    .andExpect(jsonPath("$.data.profitMargin").value(org.hamcrest.Matchers.nullValue()));
            samples[i] = System.nanoTime() - start;
        }
        java.util.Arrays.sort(samples);
        System.out.printf("UC74 local p95 (10,000 rows, 30 sequential MockMvc requests): %.1f ms%n",
                samples[(int) Math.ceil(samples.length * 0.95) - 1] / 1_000_000.0);
    }

    @Test
    void measuresExpenseBreakdownWithTenThousandLedgerRows() throws Exception {
        insertTenThousandExpenses();
        var report = get("/api/v1/reports/expense-breakdown").cookie(hostCookie)
                .param("fromDate", "2025-01-01").param("toDate", "2025-01-31").param("periodType", "MONTH");
        for (int i = 0; i < 5; i++) mvc.perform(report).andExpect(status().isOk());
        long[] samples = new long[30];
        for (int i = 0; i < samples.length; i++) {
            long start = System.nanoTime();
            mvc.perform(report).andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.current.totalNetExpense").value(100000));
            samples[i] = System.nanoTime() - start;
        }
        java.util.Arrays.sort(samples);
        System.out.printf("UC75 local p95 (10,000 rows, 30 sequential MockMvc requests): %.1f ms%n",
                samples[(int) Math.ceil(samples.length * 0.95) - 1] / 1_000_000.0);
    }

    private void insertTenThousandExpenses() {
        jdbc.update("""
            INSERT INTO cash_entries (id,host_id,source_id,amount,direction,origin,affects_profit,
                occurred_at,recorded_at,confirmed_at,category_code)
            SELECT gen_random_uuid(),?,?,10,'OUT','MANUAL',true,
                timestamptz '2025-01-01 00:00:00+07' + n * interval '1 minute',now(),now(),'OPERATING_EXPENSE'
            FROM generate_series(1,10000) n
            """, host, cash);
    }

    @Test
    void profitLossKeepsArchivedPropertyAndSeparatesBuildingCommonExpensesFromRooms() throws Exception {
        var building = jdbc.queryForObject("""
                SELECT f.building_id FROM rooms r JOIN floors f ON f.id=r.floor_id WHERE r.id=?
                """, UUID.class, room);
        profitLossCash("room-only", "REPAIR", 60, "Chi sửa phòng", room);
        confirmed("/manual", "building-common", Map.of("sourceId", cash, "amount", 20,
                "category", "OPERATING_EXPENSE", "occurredAt", PAID_AT, "method", "CASH", "buildingId", building));
        jdbc.update("UPDATE buildings SET active=false WHERE id=?", building);
        profitLoss("", "2025-01-31", "buildingId", building.toString(), "sort", "PROFIT_MARGIN", "order", "ASC")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.profit").value(-80))
                .andExpect(jsonPath("$.data.byBuilding[0].commonExpense").value(20))
                .andExpect(jsonPath("$.data.byBuilding[0].directExpense").value(60))
                .andExpect(jsonPath("$.data.byRoom[0].directContribution").value(-60));
        profitLoss("", "2025-01-31", "roomId", room.toString(), "buildingPage", "1", "groupSize", "1")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.directContribution").value(-60))
                .andExpect(jsonPath("$.data.byBuilding").isEmpty())
                .andExpect(jsonPath("$.data.buildingPagination.totalElements").value(1));
    }

    private UUID profitLossCash(String key, String category, int amount, String note, UUID roomId) throws Exception {
        var body = new java.util.HashMap<String, Object>(Map.of("sourceId", cash, "amount", amount,
                "occurredAt", "2025-01-05T17:00:00Z", "method", "CASH", "category", category, "note", note));
        if (roomId != null) body.put("roomId", roomId);
        return confirmed("/manual", key, body);
    }

    private ResultActions profitLoss(String suffix, String to, String... params) throws Exception {
        var request = get("/api/v1/reports/profit-loss" + suffix).cookie(hostCookie)
                .param("fromDate", "2025-01-01").param("toDate", to);
        for (int i = 0; i < params.length; i += 2) request.param(params[i], params[i + 1]);
        return mvc.perform(request);
    }

    @Test
    void financeRecordsOnlyConfirmedDepositCashAndSerializesRefunds() throws Exception {
        UUID settlement = UUID.randomUUID(), deposit = UUID.randomUUID(), other = source("other");
        jdbc.update("""
                insert into termination_records(id,rental_contract_id,ended_at,deposit_held,deduction_amount,refund_due,reason)
                select ?,rental_contract_id,'2025-01-10',200,100,100,'settled' from room_tenancies where id=?
                """, settlement, tenancy);
        jdbc.update("""
                insert into contracts(id,host_id,customer_id,contract_number,contract_type,created_at,updated_at)
                values(?,?,?,?,'DEPOSIT',now(),now())
                """, deposit, host, customer, deposit.toString());
        jdbc.update("""
                insert into deposit_contracts(id,room_id,amount_required,reserved_from,move_in_date)
                values(?,?,200,'2025-01-01','2025-01-02')
                """, deposit, room);
        finance("2025-01-01", "2025-01-31").andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalOut").value(0));
        confirmed("/deposits/" + deposit + "/receipts", "receive", money(cash, 200));
        var refundPath = "/settlements/" + settlement + "/refunds";
        try (var pool = Executors.newFixedThreadPool(2)) {
            var first = pool.submit(() -> confirmed(refundPath, "partial", money(cash, 60)));
            var retry = pool.submit(() -> confirmed(refundPath, "partial", money(cash, 60)));
            assertEquals(first.get(15, TimeUnit.SECONDS), retry.get(15, TimeUnit.SECONDS));
        }
        confirmLedger(refundPath, "too-much", money(other, 41)).andExpect(status().isConflict());
        try (var pool = Executors.newFixedThreadPool(2)) {
            var first = pool.submit(() -> confirmLedger(refundPath, "last-a", money(other, 40))
                    .andReturn().getResponse().getStatus());
            var second = pool.submit(() -> confirmLedger(refundPath, "last-b", money(other, 40))
                    .andReturn().getResponse().getStatus());
            assertEquals(java.util.List.of(200, 409), java.util.stream.Stream.of(
                    first.get(15, TimeUnit.SECONDS), second.get(15, TimeUnit.SECONDS)).sorted().toList());
        }
        finance("2025-01-01", "2025-01-31").andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalIn").value(200))
                .andExpect(jsonPath("$.data.totalOut").value(100))
                .andExpect(jsonPath("$.data.composition[0].key").value("DEPOSIT"));
        profitLoss("", "2025-01-31").andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("NO_DATA"))
                .andExpect(jsonPath("$.data.expense").value(0))
                .andExpect(jsonPath("$.data.unknown.count").value(0))
                .andExpect(jsonPath("$.data.dataLimitations").isNotEmpty());
        assertEquals(140, balance(cash));
        assertEquals(-40, balance(other));
    }

    @Test
    void financeValidatesAccessAndReturnsAnEmptyDefaultYear() throws Exception {
        UUID outsiderAccount = account("HOST");
        UUID outsider = UUID.randomUUID(), outsideSource = UUID.randomUUID(), outsideArea = UUID.randomUUID();
        jdbc.update("insert into hosts(id,account_id,business_name,business_phone,business_email) values(?,?,'Other','+84901234568',?)",
                outsider, outsiderAccount, outsider + "@example.com");
        jdbc.update("insert into funding_sources(id,host_id,name,name_key,type) values(?,?,'Other','other','CASH')",
                outsideSource, outsider);
        jdbc.update("insert into areas(id,host_id,name,active,created_at) values(?,?,'Other',true,now())", outsideArea, outsider);
        jdbc.update("""
                insert into cash_entries(id,host_id,source_id,amount,direction,origin,affects_profit,occurred_at,recorded_at,confirmed_at)
                values(?,?,?,500,'IN','MANUAL',false,now(),now(),now())
                """, UUID.randomUUID(), outsider, outsideSource);
        mvc.perform(get("/api/v1/reports/finance").cookie(hostCookie)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalIn").value(0)).andExpect(jsonPath("$.data.granularity").value("MONTH"));
        mvc.perform(get("/api/v1/reports/finance").cookie(hostCookie).param("sourceId", outsideSource.toString()))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/reports/finance").cookie(hostCookie).param("areaId", outsideArea.toString()))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/reports/profit-loss").cookie(hostCookie)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("NO_DATA"))
                .andExpect(jsonPath("$.data.byPeriod.length()").value(12))
                .andExpect(jsonPath("$.data.unknown.count").value(0));
        profitLoss("", "2025-01-31", "areaId", outsideArea.toString()).andExpect(status().isNotFound());
        profitLoss("/details", "2025-01-31", "areaId", outsideArea.toString()).andExpect(status().isNotFound());
        UUID anotherArea = UUID.randomUUID();
        jdbc.update("insert into areas(id,host_id,name,active,created_at) values(?,?,'Area2',true,now())", anotherArea, host);
        mvc.perform(get("/api/v1/reports/finance").cookie(hostCookie)
                        .param("roomId", room.toString()).param("areaId", anotherArea.toString()))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/reports/finance").cookie(hostCookie).param("fromDate", "not-a-date"))
                .andExpect(status().isBadRequest());
        confirmLedger("/manual", "foreign", Map.of("sourceId", outsideSource, "amount", 100,
                "method", "CASH", "occurredAt", PAID_AT, "category", "OTHER_IN"))
                .andExpect(status().isNotFound());
    }

    @Test
    void financeReturnsRetryableErrorWhenTheLedgerQueryFails() throws Exception {
        jdbc.execute("alter table cash_categories rename to cash_categories_uc73_test");
        try {
            finance("2025-01-01", "2025-01-31").andExpect(status().isInternalServerError())
                    .andExpect(jsonPath("$.code").value("FINANCE_REPORT_UNAVAILABLE"))
                    .andExpect(jsonPath("$.message")
                            .value("Không thể tải báo cáo thu chi và dòng tiền lúc này. Vui lòng thử lại sau."));
            for (var suffix : java.util.List.of("", "/details")) {
                profitLoss(suffix, "2025-01-31").andExpect(status().isInternalServerError())
                        .andExpect(jsonPath("$.code").value("PROFIT_LOSS_REPORT_UNAVAILABLE"));
            }
        } finally {
            jdbc.execute("alter table cash_categories_uc73_test rename to cash_categories");
        }
    }

    private ResultActions finance(String from, String to) throws Exception {
        return mvc.perform(get("/api/v1/reports/finance").cookie(hostCookie)
                .param("fromDate", from).param("toDate", to));
    }

    private static Map<String, Object> money(UUID source, long amount) {
        return Map.of("sourceId", source, "amount", amount, "method", "CASH", "occurredAt", "2025-01-12T00:00:00Z");
    }

    private UUID confirmed(String path, String key, Object request) throws Exception {
        var response = confirmLedger(path, key, request).andExpect(status().isOk()).andReturn().getResponse();
        return UUID.fromString(json.readTree(response.getContentAsString()).at("/data/entryId").asText());
    }

    private ResultActions confirmLedger(String path, String key, Object request) throws Exception {
        return mvc.perform(post("/api/v1/cash-ledger" + path).cookie(hostCookie, csrfCookie)
                .header("Idempotency-Key", key).header("X-CSRF-TOKEN", csrf).contentType("application/json")
                .content(json.writeValueAsString(request)));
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
