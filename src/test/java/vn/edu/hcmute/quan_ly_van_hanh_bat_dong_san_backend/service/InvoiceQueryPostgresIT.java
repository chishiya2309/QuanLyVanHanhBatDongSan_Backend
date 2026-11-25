package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service;

import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
    "spring.flyway.enabled=true",
    "spring.jpa.hibernate.ddl-auto=validate",
    "spring.datasource.driver-class-name=org.postgresql.Driver",
    "app.notifications.invoice-outbox-cron=-"
})
@AutoConfigureMockMvc
@Import(InvoiceQueryPostgresIT.TestConfig.class)
class InvoiceQueryPostgresIT {
    private static PostgreSQLContainer postgres;
    private static final Instant ORIGIN = Instant.parse("2026-09-01T00:00:00Z");
    private static final LocalDate NOV = LocalDate.parse("2026-11-01");
    private static final LocalDate DEC = LocalDate.parse("2026-12-01");

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        String external = System.getenv("UC52_TEST_JDBC_URL");
        if (external != null && !external.isBlank()) {
            if (!external.matches("jdbc:postgresql://(?:127\\.0\\.0\\.1|localhost)(?::[0-9]+)?/uc52_test(?:_[A-Za-z0-9]+)?")) {
                throw new IllegalArgumentException("UC52 integration database must be named uc52_test or uc52_test_<suffix>");
            }
            registry.add("spring.datasource.url", () -> external);
            registry.add("spring.datasource.username", () -> System.getenv().getOrDefault("UC52_TEST_DB_USER", "uc52_test"));
            registry.add("spring.datasource.password", () -> System.getenv().getOrDefault("UC52_TEST_DB_PASSWORD", ""));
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
    @Autowired TestClock clock;

    UUID hostId, hostAccount, customerId, customerAccount, otherCustomerId, otherCustomerAccount;
    UUID areaId, building1Id, building2Id, room1Id, room2Id;
    UUID cashSourceId, bankSourceId;
    Cookie hostCookie, customerCookie, otherCustomerCookie;

    @BeforeEach
    void fixture() {
        clock.now = Instant.parse("2026-11-15T08:00:00Z");
        jdbc.execute("truncate table security_audit_logs, accounts cascade");

        hostAccount = createAccount("HOST");
        hostId = UUID.randomUUID();
        jdbc.update("""
            insert into hosts(id, account_id, business_name, business_phone, business_email)
            values (?, ?, 'Nhà Trọ Minh Tâm', '+84901234567', 'host@example.com')
            """, hostId, hostAccount);

        customerAccount = createAccount("CUSTOMER");
        customerId = UUID.randomUUID();
        jdbc.update("""
            insert into customers(id, host_id, account_id, full_name, phone, email)
            values (?, ?, ?, 'Nguyễn Văn A', '+84909998877', 'a@example.com')
            """, customerId, hostId, customerAccount);

        otherCustomerAccount = createAccount("CUSTOMER");
        otherCustomerId = UUID.randomUUID();
        jdbc.update("""
            insert into customers(id, host_id, account_id, full_name, phone, email)
            values (?, ?, ?, 'Trần Thị B', '+84908887766', 'b@example.com')
            """, otherCustomerId, hostId, otherCustomerAccount);

        areaId = UUID.randomUUID();
        jdbc.update("insert into areas(id, host_id, name, active, created_at) values (?, ?, 'Khu A', true, ?)",
            areaId, hostId, Timestamp.from(ORIGIN));

        building1Id = createBuilding(areaId, "Tòa Alpha");
        building2Id = createBuilding(areaId, "Tòa Beta");
        room1Id = createRoom(building1Id, "P101", "Phòng 101");
        room2Id = createRoom(building2Id, "P202", "Phòng 202");

        cashSourceId = createFundingSource(hostId, "Quỹ tiền mặt", "CASH", null, null, null);
        bankSourceId = createFundingSource(hostId, "Tài khoản MB", "BANK", "MB", "0123456789", "NGUYEN VAN CHU");

        hostCookie = cookie(hostAccount);
        customerCookie = cookie(customerAccount);
        otherCustomerCookie = cookie(otherCustomerAccount);
    }

    @Test
    void flywayV33ValidateSchemaHostPaginationMultiCriteriaFiltersAndSummary() throws Exception {
        assertEquals(1, jdbc.queryForObject(
            "select count(*) from flyway_schema_history where success and version='33'", Integer.class));

        UUID t1 = createTenancy(hostId, room1Id, customerId, LocalDate.of(2025, 1, 1), null, "ACTIVE", 2_000_000L);
        UUID t2 = createTenancy(hostId, room2Id, otherCustomerId, LocalDate.of(2025, 1, 1), LocalDate.of(2026, 12, 31), "TERMINATED", 1_500_000L);

        // Seed 23 ISSUED + 2 DRAFT = 25 invoices across 2 buildings
        for (int i = 0; i < 20; i++) {
            LocalDate from = LocalDate.of(2025, 1, 1).plusMonths(i);
            UUID p = createPeriod(t1, from, from.plusMonths(1));
            LocalDate due = i < 2 ? LocalDate.of(2026, 11, 10) : LocalDate.of(2026, 11, 25); // 2 overdue (5 days)
            UUID inv = insertIssuedInvoice(p, "INV-A-" + String.format("%03d", i), due, 2_000_000L, "REF-A-" + i,
                "Nguyễn Văn A", "HDT-A", "ACTIVE", "P101", "Tòa Alpha");
            if (i == 0) {
                insertPayment(inv, hostId, cashSourceId, new BigDecimal("2000000"), "CASH", "CONFIRMED", null); // PAID
            } else if (i == 1) {
                insertPayment(inv, hostId, cashSourceId, new BigDecimal("500000"), "CASH", "CONFIRMED", null); // PARTIALLY_PAID + OVERDUE
            }
        }
        for (int i = 0; i < 3; i++) {
            LocalDate from = LocalDate.of(2026, 8, 1).plusMonths(i);
            UUID p = createPeriod(t2, from, from.plusMonths(1));
            insertIssuedInvoice(p, "INV-B-" + i, LocalDate.of(2026, 11, 20), 1_500_000L, "REF-B-" + i,
                "Trần Thị B", "HDT-B", "TERMINATED", "P202", "Tòa Beta");
        }
        // 2 DRAFT invoices (must NOT be counted in summary totals)
        UUID pDraft1 = createPeriod(t1, LocalDate.of(2026, 11, 1), LocalDate.of(2026, 12, 1));
        UUID pDraft2 = createPeriod(t2, LocalDate.of(2026, 11, 1), LocalDate.of(2026, 12, 1));
        insertDraftInvoice(pDraft1, LocalDate.of(2026, 11, 25));
        insertDraftInvoice(pDraft2, LocalDate.of(2026, 11, 25));

        // Page 0 -> 20 items, hasNext=true, summary excludes DRAFT
        var page0 = getData(mvc.perform(get("/api/v1/invoices/host?page=0").cookie(hostCookie))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.items.length()").value(20))
            .andExpect(jsonPath("$.data.hasNext").value(true))
            .andExpect(jsonPath("$.data.summary.issuedCount").value(23))
            .andExpect(jsonPath("$.data.summary.overdueCount").value(1))
            .andExpect(jsonPath("$.data.summary.totalReceivable").value(44_500_000))
            .andExpect(jsonPath("$.data.summary.totalPaid").value(2_500_000))
            .andExpect(jsonPath("$.data.summary.totalRemaining").value(42_000_000)));
        assertNotNull(page0);

        // Page 1 -> 5 remaining items, hasNext=false
        mvc.perform(get("/api/v1/invoices/host?page=1").cookie(hostCookie))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.items.length()").value(5))
            .andExpect(jsonPath("$.data.hasNext").value(false));

        // Filters: building2Id + lifecycle=ISSUED + q="Trần Thị B"
        mvc.perform(get("/api/v1/invoices/host")
                .param("buildingId", building2Id.toString())
                .param("lifecycle", "ISSUED")
                .param("q", "Trần Thị B")
                .cookie(hostCookie))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.items.length()").value(3))
            .andExpect(jsonPath("$.data.summary.issuedCount").value(3))
            .andExpect(jsonPath("$.data.summary.totalReceivable").value(4_500_000));

        // Filter: overdue=true -> 1 invoice with overdue_days = 5
        mvc.perform(get("/api/v1/invoices/host?overdue=true").cookie(hostCookie))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.items.length()").value(1))
            .andExpect(jsonPath("$.data.items[0].overdue_days").value(5))
            .andExpect(jsonPath("$.data.items[0].payment_status").value("PARTIALLY_PAID"));

        // Filter: month=2026-10 + roomId=room2Id
        mvc.perform(get("/api/v1/invoices/host")
                .param("roomId", room2Id.toString())
                .param("month", "2026-10")
                .cookie(hostCookie))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.items.length()").value(1));

        // Host locations
        mvc.perform(get("/api/v1/invoices/host/locations").cookie(hostCookie))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.length()").value(2));
    }

    @Test
    void customerPortalFiltersLocationsTerminatedContractAndSecurityAuditE1aE1b() throws Exception {
        UUID tCust = createTenancy(hostId, room1Id, customerId, LocalDate.of(2026, 9, 1), LocalDate.of(2026, 10, 31), "TERMINATED", 1_800_000L);
        UUID pDraftOnly = createPeriod(tCust, LocalDate.of(2026, 10, 1), LocalDate.of(2026, 10, 31));
        UUID draftId = insertDraftInvoice(pDraftOnly, LocalDate.of(2026, 11, 20));

        // 1b: Customer has only DRAFT -> must see empty list + 1b message
        mvc.perform(get("/api/v1/invoices/customer").cookie(customerCookie))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.items.length()").value(0))
            .andExpect(jsonPath("$.data.emptyMessage").value("Bạn chưa có hóa đơn nào được phát hành"));

        // E1b: Customer accessing DRAFT detail -> 404 without security_audit_logs
        mvc.perform(get("/api/v1/invoices/customer/" + draftId).cookie(customerCookie))
            .andExpect(status().isNotFound());
        assertEquals(0, jdbc.queryForObject("select count(*) from security_audit_logs", Integer.class));

        // Create ISSUED invoice on TERMINATED contract + ISSUED invoice for otherCustomer
        UUID pIssued = createPeriod(tCust, LocalDate.of(2026, 9, 1), LocalDate.of(2026, 10, 1));
        insertIssuedInvoice(pIssued, "INV-CUST-1", LocalDate.of(2026, 11, 25), 1_800_000L, "REF-C1",
            "Nguyễn Văn A", "HDT-TERM", "TERMINATED", "P101", "Tòa Alpha");

        UUID tOther = createTenancy(hostId, room2Id, otherCustomerId, LocalDate.of(2026, 9, 1), null, "ACTIVE", 2_500_000L);
        UUID pOther = createPeriod(tOther, LocalDate.of(2026, 9, 1), LocalDate.of(2026, 10, 1));
        UUID otherInv = insertIssuedInvoice(pOther, "INV-OTHER-1", LocalDate.of(2026, 11, 25), 2_500_000L, "REF-O1",
            "Trần Thị B", "HDT-O1", "ACTIVE", "P202", "Tòa Beta");

        // Customer list sees TERMINATED contract's ISSUED invoice, ignores lifecycle=DRAFT filter
        mvc.perform(get("/api/v1/invoices/customer?lifecycle=DRAFT&debtOnly=true").cookie(customerCookie))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.items.length()").value(1))
            .andExpect(jsonPath("$.data.items[0].number").value("INV-CUST-1"))
            .andExpect(jsonPath("$.data.items[0].rental_status").value("TERMINATED"));

        // 4a: Customer filters to non-matching month -> sees 4a message
        mvc.perform(get("/api/v1/invoices/customer?month=2025-01").cookie(customerCookie))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.items.length()").value(0))
            .andExpect(jsonPath("$.data.emptyMessage").value("Không tìm thấy hóa đơn nào phù hợp với điều kiện tìm kiếm"));

        // Customer locations
        mvc.perform(get("/api/v1/invoices/customer/locations").cookie(customerCookie))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.length()").value(1))
            .andExpect(jsonPath("$.data[0].room_code").value("P101"));

        // E1a: Customer tries to view otherCustomer's ISSUED invoice -> 403 + security_audit_logs persisted
        mvc.perform(get("/api/v1/invoices/customer/" + otherInv).cookie(customerCookie))
            .andExpect(status().isForbidden());
        assertEquals(1, jdbc.queryForObject(
            "select count(*) from security_audit_logs where resource_id=? and event_type='INVOICE_ACCESS_DENIED' and customer_id=?",
            Integer.class, otherInv, customerId));
    }

    @Test
    void detailThreeBlocksPaymentsVoidedCancelReasonPendingTransfersAndUc43VietQr() throws Exception {
        UUID t = createTenancy(hostId, room1Id, customerId, LocalDate.of(2026, 1, 1), null, "ACTIVE", 1_000_000L);
        UUID p1 = createPeriod(t, NOV, DEC);
        UUID draftId = createDraft(p1, LocalDate.of(2026, 11, 25));

        // 5a: Host can inspect DRAFT detail with calculation lines and transfer status DRAFT
        mvc.perform(get("/api/v1/invoices/host/" + draftId).cookie(hostCookie))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.invoice.lifecycle").value("DRAFT"))
            .andExpect(jsonPath("$.data.lines.length()").value(1))
            .andExpect(jsonPath("$.data.transfer.status").value("DRAFT"));

        // Test ISSUED detail with READY VietQR, CONFIRMED + VOIDED payments, and NEEDS_REVIEW pending transfer
        UUID p2 = createPeriod(t, LocalDate.of(2026, 10, 1), LocalDate.of(2026, 11, 1));
        UUID readyInv = insertIssuedInvoiceWithInstructions(p2, "INV-READY", LocalDate.of(2026, 11, 10), 2_000_000L,
            "REFREADY", "MB", "0123456789", "NGUYEN VAN CHU", true, true);
        insertPayment(readyInv, hostId, cashSourceId, new BigDecimal("500000"), "CASH", "CONFIRMED", null);
        insertPayment(readyInv, hostId, cashSourceId, new BigDecimal("500000"), "CASH", "VOIDED", "Nhập nhầm số tiền");
        insertPendingBankTransfer(hostId, bankSourceId, "REFREADY", new BigDecimal("1500000"), "NEEDS_REVIEW");

        var readyData = getData(mvc.perform(get("/api/v1/invoices/customer/" + readyInv).cookie(customerCookie))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.invoice.payment_status").value("PARTIALLY_PAID"))
            .andExpect(jsonPath("$.data.invoice.remaining").value(1_500_000))
            .andExpect(jsonPath("$.data.invoice.is_overdue").value(true))
            .andExpect(jsonPath("$.data.invoice.overdue_days").value(5))
            .andExpect(jsonPath("$.data.missingSnapshot").value(false))
            .andExpect(jsonPath("$.data.lines.length()").value(1))
            .andExpect(jsonPath("$.data.payments.length()").value(2))
            .andExpect(jsonPath("$.data.pendingTransfers.length()").value(1))
            .andExpect(jsonPath("$.data.transfer.status").value("READY"))
            .andExpect(jsonPath("$.data.transfer.reference").value("REFREADY")));
        assertFalse(readyData.at("/transfer/png").asText().isBlank());
        boolean foundCancelReason = false;
        for (JsonNode p : readyData.path("payments")) {
            if ("VOIDED".equals(p.path("status").asText())) {
                assertEquals("Nhập nhầm số tiền", p.path("cancel_reason").asText());
                foundCancelReason = true;
            }
        }
        assertTrue(foundCancelReason);

        // 11a: 0 VND invoice -> PAID & SETTLED
        UUID pZero = createPeriod(t, LocalDate.of(2026, 8, 1), LocalDate.of(2026, 9, 1));
        UUID zeroInv = insertIssuedInvoiceWithInstructions(pZero, "INV-ZERO", LocalDate.of(2026, 11, 25), 0L,
            "REF-ZERO", "MB", "0123456789", "NGUYEN VAN CHU", true, true);
        mvc.perform(get("/api/v1/invoices/customer/" + zeroInv).cookie(customerCookie))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.invoice.payment_status").value("PAID"))
            .andExpect(jsonPath("$.data.invoice.remaining").value(0))
            .andExpect(jsonPath("$.data.transfer.status").value("SETTLED"));

        // CASH_ONLY
        UUID pCash = createPeriod(t, LocalDate.of(2026, 7, 1), LocalDate.of(2026, 8, 1));
        UUID cashOnlyInv = insertIssuedInvoiceWithInstructions(pCash, "INV-CASH", LocalDate.of(2026, 11, 25), 1_000_000L,
            "REF-CASH", null, null, null, true, false);
        mvc.perform(get("/api/v1/invoices/customer/" + cashOnlyInv).cookie(customerCookie))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.transfer.status").value("CASH_ONLY"));

        // QR_UNAVAILABLE preserving manual transfer details
        UUID pUnavail = createPeriod(t, LocalDate.of(2026, 6, 1), LocalDate.of(2026, 7, 1));
        UUID unavailInv = insertIssuedInvoiceWithInstructions(pUnavail, "INV-NOQR", LocalDate.of(2026, 11, 25), 1_000_000L,
            "REF-NOQR", "UNKNOWN_BANK", "99887766", "NGUYEN VAN CHU", true, true);
        mvc.perform(get("/api/v1/invoices/customer/" + unavailInv).cookie(customerCookie))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.transfer.status").value("QR_UNAVAILABLE"))
            .andExpect(jsonPath("$.data.transfer.accountNumber").value("99887766"))
            .andExpect(jsonPath("$.data.transfer.reference").value("REF-NOQR"));

        // E1c: ISSUED without snapshot -> missingSnapshot = true
        UUID pMissing = createPeriod(t, LocalDate.of(2026, 5, 1), LocalDate.of(2026, 6, 1));
        UUID missingSnapInv = UUID.randomUUID();
        jdbc.update("""
            insert into invoices(id, period_id, number, due_date, issued_at, issued_by, lifecycle, payment_reference)
            values (?, ?, 'INV-NOSNAP', ?, ?, ?, 'ISSUED', 'REF-NOSNAP')
            """, missingSnapInv, pMissing, LocalDate.of(2026, 11, 25), Timestamp.from(clock.instant()), hostAccount);
        mvc.perform(get("/api/v1/invoices/host/" + missingSnapInv).cookie(hostCookie))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.missingSnapshot").value(true));
    }

    @Test
    @EnabledIfSystemProperty(named = "uc52.benchmark", matches = "true")
    void benchmarkThousandInvoicesUnderSla() throws Exception {
        UUID t = createTenancy(hostId, room1Id, customerId, LocalDate.of(2020, 1, 1), null, "ACTIVE", 2_000_000L);
        List<Object[]> periodBatch = new ArrayList<>(1050);
        List<Object[]> invoiceBatch = new ArrayList<>(1050);
        UUID firstInvoiceId = null;

        for (int i = 0; i < 1050; i++) {
            UUID pId = UUID.randomUUID();
            LocalDate from = LocalDate.of(2020, 1, 1).plusDays(i);
            periodBatch.add(new Object[]{pId, t, from, from.plusDays(1), from, from.plusDays(1)});

            UUID invId = UUID.randomUUID();
            if (i == 0) firstInvoiceId = invId;
            String ref = "BENCH" + i;
            String snap = snapshotJson(invId, "INV-B-" + i, 2_000_000L, "MB", "0123456789", "NGUYEN VAN CHU", true, true);
            invoiceBatch.add(new Object[]{invId, pId, "INV-B-" + i, LocalDate.of(2026, 11, 25),
                Timestamp.from(clock.instant()), hostAccount, ref, snap});
        }

        jdbc.batchUpdate("""
            insert into billing_periods(id, tenancy_id, from_date, to_date, cycle_start, cycle_end, status)
            values (?, ?, ?, ?, ?, ?, 'SEALED')
            """, periodBatch);
        jdbc.batchUpdate("""
            insert into invoices(id, period_id, number, due_date, issued_at, issued_by, lifecycle, payment_reference, issued_snapshot)
            values (?, ?, ?, ?, ?, ?, 'ISSUED', ?, cast(? as jsonb))
            """, invoiceBatch);

        // Warm up
        for (int w = 0; w < 2; w++) {
            mvc.perform(get("/api/v1/invoices/host?page=0").cookie(hostCookie)).andExpect(status().isOk());
            mvc.perform(get("/api/v1/invoices/customer/" + firstInvoiceId).cookie(customerCookie)).andExpect(status().isOk());
        }

        long t0 = System.nanoTime();
        mvc.perform(get("/api/v1/invoices/host?page=0").cookie(hostCookie))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.items.length()").value(20));
        long listMs = (System.nanoTime() - t0) / 1_000_000;

        long t1 = System.nanoTime();
        mvc.perform(get("/api/v1/invoices/customer/" + firstInvoiceId).cookie(customerCookie))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.transfer.status").value("READY"));
        long detailMs = (System.nanoTime() - t1) / 1_000_000;

        System.out.println("UC52 Benchmark (1050 invoices): list20=" + listMs + "ms, detailWithQr=" + detailMs + "ms");
        assertTrue(listMs < 500, "Host 20-row list exceeded 500ms: " + listMs + "ms");
        assertTrue(detailMs < 300, "Detail + VietQR exceeded 300ms: " + detailMs + "ms");
    }

    private UUID createAccount(String role) {
        UUID id = UUID.randomUUID();
        String login = id.toString();
        jdbc.update("""
            insert into accounts(id, login_name, login_name_norm, password_hash, role, status, created_at)
            values (?, ?, ?, 'unused', ?, 'ACTIVE', ?)
            """, id, login, login, role, Timestamp.from(clock.instant()));
        return id;
    }

    private UUID createBuilding(UUID area, String name) {
        UUID b = UUID.randomUUID();
        jdbc.update("insert into buildings(id, area_id, name, address, active, created_at) values (?, ?, ?, '123 Lê Lợi', true, ?)",
            b, area, name, Timestamp.from(ORIGIN));
        return b;
    }

    private UUID createRoom(UUID building, String code, String name) {
        UUID floor = UUID.randomUUID(), id = UUID.randomUUID();
        jdbc.update("insert into floors(id, building_id, name, level, created_at) values (?, ?, 'Tầng 1', 1, ?)",
            floor, building, Timestamp.from(ORIGIN));
        jdbc.update("""
            insert into rooms(id, floor_id, code, name, area, default_rent, default_deposit, maintenance, created_at)
            values (?, ?, ?, ?, 25, 1000000, 0, false, ?)
            """, id, floor, code, name, Timestamp.from(ORIGIN));
        return id;
    }

    private UUID createTenancy(UUID ownerId, UUID targetRoom, UUID renterId, LocalDate from, LocalDate to, String status, long rent) {
        UUID c = UUID.randomUUID(), t = UUID.randomUUID();
        jdbc.update("""
            insert into contracts(id, host_id, customer_id, contract_number, contract_type, created_at, updated_at)
            values (?, ?, ?, ?, 'RENTAL', ?, ?)
            """, c, ownerId, renterId, "HDT-" + c.toString().substring(0, 8), Timestamp.from(ORIGIN), Timestamp.from(ORIGIN));
        jdbc.update("insert into rental_contracts(id, start_date, end_date, status, payment_term_days) values (?, ?, ?, ?, 5)",
            c, from, from.plusYears(1), status);
        jdbc.update("insert into room_tenancies(id, rental_contract_id, room_id, from_date, to_date, rent) values (?, ?, ?, ?, ?, ?)",
            t, c, targetRoom, from, to, rent);
        return t;
    }

    private UUID createPeriod(UUID targetTenancy, LocalDate from, LocalDate to) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
            insert into billing_periods(id, tenancy_id, from_date, to_date, cycle_start, cycle_end, status)
            values (?, ?, ?, ?, ?, ?, 'OPEN')
            """, id, targetTenancy, from, to, from, to);
        return id;
    }

    private UUID createFundingSource(UUID ownerId, String name, String type, String bankCode, String accNo, String holder) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
            insert into funding_sources(id, host_id, name, name_key, type, bank_code, account_number, account_holder, active)
            values (?, ?, ?, ?, ?, ?, ?, ?, true)
            """, id, ownerId, name, name.toLowerCase(Locale.ROOT) + "-" + id, type, bankCode, accNo, holder);
        return id;
    }

    private UUID insertDraftInvoice(UUID periodId, LocalDate dueDate) {
        UUID id = UUID.randomUUID();
        jdbc.update("insert into invoices(id, period_id, due_date, lifecycle) values (?, ?, ?, 'DRAFT')",
            id, periodId, dueDate);
        return id;
    }

    private UUID insertIssuedInvoice(UUID periodId, String number, LocalDate dueDate, long total, String ref,
                                     String customerName, String contractNumber, String rentalStatus,
                                     String roomCode, String buildingName) {
        UUID id = UUID.randomUUID();
        jdbc.update("update billing_periods set status='SEALED' where id=?", periodId);
        String snap = """
            {
              "invoiceId": "%s",
              "invoiceNumber": "%s",
              "total": %d,
              "subtotal": %d,
              "lines": [{"name": "Tiền phòng", "quantity": 1, "unitPrice": %d, "amount": %d, "basis": "Cố định"}],
              "customer": {"fullName": "%s"},
              "contract": {"contractNumber": "%s", "rentalStatus": "%s"},
              "roomCode": "%s",
              "buildingName": "%s"
            }
            """.formatted(id, number, total, total, total, total, customerName, contractNumber, rentalStatus, roomCode, buildingName);
        jdbc.update("""
            insert into invoices(id, period_id, number, due_date, issued_at, issued_by, lifecycle, payment_reference, issued_snapshot)
            values (?, ?, ?, ?, ?, ?, 'ISSUED', ?, cast(? as jsonb))
            """, id, periodId, number, dueDate, Timestamp.from(clock.instant()), hostAccount, ref, snap);
        return id;
    }

    private UUID insertIssuedInvoiceWithInstructions(UUID periodId, String number, LocalDate dueDate, long total, String ref,
                                                     String bankCode, String accNo, String holder, boolean allowCash, boolean allowTransfer) {
        UUID id = UUID.randomUUID();
        jdbc.update("update billing_periods set status='SEALED' where id=?", periodId);
        String snap = snapshotJson(id, number, total, bankCode, accNo, holder, allowCash, allowTransfer);
        jdbc.update("""
            insert into invoices(id, period_id, number, due_date, issued_at, issued_by, lifecycle, payment_reference, issued_snapshot)
            values (?, ?, ?, ?, ?, ?, 'ISSUED', ?, cast(? as jsonb))
            """, id, periodId, number, dueDate, Timestamp.from(clock.instant()), hostAccount, ref, snap);
        return id;
    }

    private String snapshotJson(UUID id, String number, long total, String bankCode, String accNo, String holder,
                                boolean allowCash, boolean allowTransfer) {
        String bankBin = "MB".equals(bankCode) ? "\"970422\"" : "null";
        String bankBlock = allowTransfer && bankCode != null
            ? "\"bankRecipient\": {\"bankCode\": \"%s\", \"bankName\": \"%s\", \"accountNumber\": \"%s\", \"accountHolder\": \"%s\"}"
                .formatted(bankCode, bankCode, accNo, holder)
            : "\"bankRecipient\": null";
        return """
            {
              "invoiceId": "%s",
              "invoiceNumber": "%s",
              "total": %d,
              "subtotal": %d,
              "bankBin": %s,
              "lines": [{"name": "Tiền phòng", "quantity": 1, "unitPrice": %d, "amount": %d, "basis": "Cố định"}],
              "instructions": {"policyVersion": 1, "allowCash": %s, "allowTransfer": %s, %s},
              "customer": {"fullName": "Nguyễn Văn A"},
              "contract": {"contractNumber": "HD-001", "rentalStatus": "ACTIVE"},
              "roomCode": "P101",
              "buildingName": "Tòa Alpha"
            }
            """.formatted(id, number, total, total, bankBin, total, total, allowCash, allowTransfer, bankBlock);
    }

    private void insertPayment(UUID invoiceId, UUID ownerId, UUID sourceId, BigDecimal amount, String method, String status, String cancelReason) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
            insert into payments(id, invoice_id, host_id, source_id, paid_at, amount, method, status, cancel_reason)
            values (?, ?, ?, ?, ?, ?, ?, ?, ?)
            """, id, invoiceId, ownerId, sourceId, Timestamp.from(clock.instant()), amount, method, status, cancelReason);
    }

    private void insertPendingBankTransfer(UUID ownerId, UUID sourceId, String content, BigDecimal amount, String status) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
            insert into bank_transfers(id, host_id, source_id, external_id, provider, direction, amount, content, occurred_at, received_at, status)
            values (?, ?, ?, ?, 'BANK_HUB', 'IN', ?, ?, ?, ?, ?)
            """, id, ownerId, sourceId, "EXT-" + id, amount, content, Timestamp.from(clock.instant()), Timestamp.from(clock.instant()), status);
    }

    private UUID createDraft(UUID targetPeriod, LocalDate dueDate) throws Exception {
        var csrf = mvc.perform(get("/api/v1/auth/csrf").cookie(hostCookie)).andExpect(status().isOk()).andReturn();
        String token = json.readTree(csrf.getResponse().getContentAsString()).at("/data/token").asText();
        var res = mvc.perform(post("/api/v1/invoices/host/drafts")
                .cookie(hostCookie, csrf.getResponse().getCookie("crm_csrf"))
                .header("X-CSRF-TOKEN", token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("periodId", targetPeriod, "dueDate", dueDate.toString(), "confirmPastDue", true))))
            .andExpect(status().isOk()).andReturn();
        return UUID.fromString(json.readTree(res.getResponse().getContentAsString()).at("/data/invoiceId").asText());
    }

    private Cookie cookie(UUID accountId) {
        return new Cookie("crm_access", sessions.create(accountId).accessToken());
    }

    private JsonNode getData(ResultActions actions) throws Exception {
        return json.readTree(actions.andReturn().getResponse().getContentAsString()).path("data");
    }

    static class TestClock extends Clock {
        volatile Instant now = Instant.parse("2026-11-15T08:00:00Z");
        @Override public ZoneId getZone() { return ZoneId.of("Asia/Ho_Chi_Minh"); }
        @Override public Clock withZone(ZoneId zone) { return this; }
        @Override public Instant instant() { return now; }
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class TestConfig {
        @Bean @Primary
        TestClock testClock() {
            return new TestClock();
        }
    }
}
