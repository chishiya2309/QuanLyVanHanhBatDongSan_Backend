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
import org.springframework.dao.DataAccessException;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.InvoiceNotificationTrigger.Channel;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.InvoiceNotificationTrigger.ChannelAdapter;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.InvoiceNotificationTrigger.DeliveryPayload;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.*;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.locks.LockSupport;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
    "spring.flyway.enabled=true",
    "spring.jpa.hibernate.ddl-auto=validate",
    "spring.datasource.driver-class-name=org.postgresql.Driver",
    "app.notifications.invoice-outbox-cron=-"
})
@AutoConfigureMockMvc
@Import(InvoiceIssuancePostgresIT.TestConfig.class)
class InvoiceIssuancePostgresIT {
    private static PostgreSQLContainer postgres;
    private static final Instant ORIGIN = Instant.parse("2026-09-01T00:00:00Z");
    private static final LocalDate NOV = LocalDate.parse("2026-11-01");
    private static final LocalDate DEC = LocalDate.parse("2026-12-01");

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        String external = System.getenv("UC50_TEST_JDBC_URL");
        if (external != null && !external.isBlank()) {
            if (!external.matches("jdbc:postgresql://(?:127\\.0\\.0\\.1|localhost)(?::[0-9]+)?/uc50_test(?:_[A-Za-z0-9]+)?")) {
                throw new IllegalArgumentException("UC50 integration database must be named uc50_test or uc50_test_<suffix>");
            }
            registry.add("spring.datasource.url", () -> external);
            registry.add("spring.datasource.username", () -> System.getenv().getOrDefault("UC50_TEST_DB_USER", "uc50_test"));
            registry.add("spring.datasource.password", () -> System.getenv().getOrDefault("UC50_TEST_DB_PASSWORD", ""));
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
    @Autowired TestChannelState channelState;
    @Autowired InvoiceNotificationTrigger notificationTrigger;

    UUID hostId, hostAccount, customerId, customerAccount, roomId, tenancyId, contractId, periodId;
    UUID cashSourceId, bankSourceId;
    Cookie hostCookie, customerCookie;

    @BeforeEach
    void fixture() {
        clock.now = Instant.parse("2026-11-15T08:00:00Z");
        channelState.reset();
        jdbc.execute("truncate table accounts cascade");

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
            values (?, ?, ?, 'Nguyễn Văn A', '+84909998877', 'tenant@example.com')
            """, customerId, hostId, customerAccount);

        roomId = createRoom(hostId, "P101", "Phòng 101");
        tenancyId = createTenancy(hostId, roomId, customerId, NOV, null, "ACTIVE", 1_000_000L);
        contractId = jdbc.queryForObject("select rental_contract_id from room_tenancies where id=?", UUID.class, tenancyId);
        periodId = createPeriod(tenancyId, NOV, DEC);

        cashSourceId = createFundingSource(hostId, "Quỹ tiền mặt", "CASH", null, null, null);
        bankSourceId = createFundingSource(hostId, "Tài khoản MB", "BANK", "MB", "0123456789", "NGUYEN VAN CHU");

        hostCookie = cookie(hostAccount);
        customerCookie = cookie(customerAccount);
    }

    @Test
    void flywayV32ValidateSchemaAndHappyPathReviewIssueSealAuditCustomerPortalAndImmutability() throws Exception {
        assertEquals(1, jdbc.queryForObject(
            "select count(*) from flyway_schema_history where success and version='32'", Integer.class));
        jdbc.update("""
            insert into room_payment_policies(room_id, host_id, allow_cash, allow_transfer, cash_default_id, bank_default_id)
            values (?, ?, true, true, ?, ?)
            """, roomId, hostId, cashSourceId, bankSourceId);
        var elec = createService(hostId, roomId, "METERED", 3_500L, "Điện sinh hoạt", "kWh");
        UUID readingId = createReading(periodId, elec, NOV, hostAccount, 100, 120); // 20 * 3500 = 70_000

        UUID draftId = createDraft(periodId, LocalDate.parse("2026-11-25"));
        String base = "/api/v1/invoices/host/" + draftId;

        var reviewJson = getData(mvc.perform(get(base + "/issue-review").cookie(hostCookie))
            .andExpect(status().isOk()));
        assertEquals("DRAFT", reviewJson.path("lifecycle").asText());
        assertTrue(reviewJson.path("canIssue").asBoolean());
        assertFalse(reviewJson.path("requiresConfirmation").asBoolean());
        assertEquals(1_070_000L, reviewJson.path("total").asLong());
        assertEquals(0L, reviewJson.path("paidAmount").asLong());
        assertEquals(1_070_000L, reviewJson.path("expectedRemaining").asLong());
        assertEquals("P101", reviewJson.at("/room/code").asText());
        assertEquals("Nhà Trọ Minh Tâm", reviewJson.at("/host/businessName").asText());
        assertEquals("Nguyễn Văn A", reviewJson.at("/customer/fullName").asText());
        assertEquals(2, reviewJson.path("lines").size());
        assertTrue(reviewJson.path("immutabilityNotice").asText().contains("bất biến"));

        long version = reviewJson.path("version").asLong();
        String fp = reviewJson.path("sourceFingerprint").asText();
        String idemKey = "uc50-happy-" + draftId;

        var issueBody = new HashMap<String, Object>();
        issueBody.put("dueDate", "2026-11-25");
        issueBody.put("version", version);
        issueBody.put("sourceFingerprint", fp);
        issueBody.put("sendNotification", true);

        var issuedRes = invoicePost(base + "/issue", hostCookie, idemKey, issueBody)
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.invoice.lifecycle").value("ISSUED"))
            .andExpect(jsonPath("$.data.invoice.total").value(1_070_000))
            .andExpect(jsonPath("$.data.invoice.payment_status").value("UNPAID"))
            .andExpect(jsonPath("$.data.transfer.status").value("READY"))
            .andExpect(jsonPath("$.data.issuance.issuedBy").value(hostAccount.toString()))
            .andExpect(jsonPath("$.data.issuance.remaining").value(1_070_000))
            .andExpect(jsonPath("$.data.issuance.alreadyIssued").value(false))
            .andExpect(jsonPath("$.data.issuance.replayed").value(false))
            .andExpect(jsonPath("$.data.issuance.notificationRequested").value(true))
            .andReturn();

        var issuedData = json.readTree(issuedRes.getResponse().getContentAsString()).path("data");
        String invoiceNumber = issuedData.at("/issuance/invoiceNumber").asText();
        String paymentRef = issuedData.at("/issuance/paymentReference").asText();
        UUID outboxId = UUID.fromString(issuedData.at("/issuance/notificationOutboxId").asText());
        assertNotNull(invoiceNumber);
        assertFalse(paymentRef.isBlank());
        assertTrue(paymentRef.length() <= 25);

        // Verify DB persistence & period seal & audit history
        assertEquals("SEALED", jdbc.queryForObject("select status from billing_periods where id=?", String.class, periodId));
        assertEquals(hostAccount, jdbc.queryForObject("select issued_by from invoices where id=?", UUID.class, draftId));
        assertEquals(1, jdbc.queryForObject(
            "select count(*) from invoice_draft_history where invoice_id=? and operation='ISSUE' and actor_id=?",
            Integer.class, draftId, hostAccount));
        assertNotNull(jdbc.queryForObject("select issued_snapshot::text from invoices where id=?", String.class, draftId));

        // Verify DB immutability triggers prevent tampering after ISSUED & SEALED
        assertThrows(DataAccessException.class,
            () -> jdbc.update("update invoices set payment_reference='TAMPERED' where id=?", draftId));
        assertThrows(DataAccessException.class,
            () -> jdbc.update("delete from invoices where id=?", draftId));
        assertThrows(DataAccessException.class,
            () -> jdbc.update("update billing_periods set status='OPEN' where id=?", periodId));
        assertThrows(DataAccessException.class,
            () -> jdbc.update("update meter_readings set end_index=999 where id=?", readingId));

        // Verify snapshot immunity when bank account or service price changes afterward
        jdbc.update("update funding_sources set account_number='9999999999' where id=?", bankSourceId);
        jdbc.update("update service_price_revisions set unit_price=9999 where id=?", elec.catalogRevision());

        // Customer Portal visibility & preserved bank snapshot
        mvc.perform(get("/api/v1/invoices/customer").cookie(customerCookie))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.items.length()").value(1))
            .andExpect(jsonPath("$.data.items[0].payment_reference").value(paymentRef));
        mvc.perform(get("/api/v1/invoices/customer/" + draftId).cookie(customerCookie))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.invoice.total").value(1_070_000))
            .andExpect(jsonPath("$.data.transfer.accountNumber").value("0123456789"));

        // Replay with exact same Idempotency-Key + same payload -> replayed = true, no duplicate audit or outbox
        invoicePost(base + "/issue", hostCookie, idemKey, issueBody)
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.issuance.invoiceNumber").value(invoiceNumber))
            .andExpect(jsonPath("$.data.issuance.paymentReference").value(paymentRef))
            .andExpect(jsonPath("$.data.issuance.alreadyIssued").value(true))
            .andExpect(jsonPath("$.data.issuance.replayed").value(true))
            .andExpect(jsonPath("$.data.issuance.notificationOutboxId").value(outboxId.toString()));

        assertEquals(1, jdbc.queryForObject(
            "select count(*) from invoice_draft_history where invoice_id=? and operation='ISSUE'", Integer.class, draftId));
        assertEquals(1, jdbc.queryForObject(
            "select count(*) from invoice_notification_outbox where invoice_id=?", Integer.class, draftId));

        // Reusing Idempotency-Key with a DIFFERENT payload -> 409 conflict (13a)
        var changedBody = new HashMap<>(issueBody);
        changedBody.put("dueDate", "2026-11-30");
        invoicePost(base + "/issue", hostCookie, idemKey, changedBody)
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.code").value("INVOICE_IDEMPOTENCY_CONFLICT"));

        // Second request without Idempotency-Key returns alreadyIssued=true, replayed=false
        invoicePost(base + "/issue", hostCookie, null, Map.of("dueDate", "2026-12-01"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.issuance.alreadyIssued").value(true))
            .andExpect(jsonPath("$.data.issuance.replayed").value(false))
            .andExpect(jsonPath("$.data.issuance.paymentReference").value(paymentRef));

        // Status recovery endpoint works
        mvc.perform(get(base + "/issue-status").cookie(hostCookie))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.invoiceNumber").value(invoiceNumber))
            .andExpect(jsonPath("$.data.paymentReference").value(paymentRef));

        // Already issued review returns 409
        mvc.perform(get(base + "/issue-review").cookie(hostCookie))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.code").value("INVOICE_ALREADY_ISSUED"));
    }

    @Test
    void validationExceptions2cTo2mConcurrency6bAndTerminatedContractAccess1b() throws Exception {
        // Cross-host 403 (2m) & non-existent 404
        UUID otherHostAcc = createAccount("HOST");
        UUID otherHostId = UUID.randomUUID();
        jdbc.update("insert into hosts(id, account_id, business_name, business_phone, business_email) values (?, ?, 'Other', '+84901112233', 'other@ex.com')",
            otherHostId, otherHostAcc);
        Cookie otherHostCookie = cookie(otherHostAcc);

        jdbc.update("""
            insert into room_payment_policies(room_id, host_id, allow_cash, allow_transfer, cash_default_id)
            values (?, ?, true, false, ?)
            """, roomId, hostId, cashSourceId);
        var fixed = createService(hostId, roomId, "FIXED", 50_000L, "Wifi", "tháng");
        UUID draftId = createDraft(periodId, LocalDate.parse("2026-11-25"));
        String base = "/api/v1/invoices/host/" + draftId;

        mvc.perform(get(base + "/issue-review").cookie(otherHostCookie))
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.code").value("INVOICE_ACCESS_DENIED"));
        invoicePost(base + "/issue", otherHostCookie, null, Map.of("dueDate", "2026-11-25"))
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.code").value("INVOICE_ACCESS_DENIED"));
        mvc.perform(get("/api/v1/invoices/host/" + UUID.randomUUID() + "/issue-review").cookie(hostCookie))
            .andExpect(status().isNotFound());

        // 2i: missing dueDate
        UUID period2 = createPeriod(tenancyId, DEC, DEC.plusMonths(1));
        UUID noDueDraft = createDraft(period2, LocalDate.parse("2026-12-25"));
        jdbc.update("update invoices set due_date = null where id = ?", noDueDraft);
        invoicePost("/api/v1/invoices/host/" + noDueDraft + "/issue", hostCookie, null, Map.of())
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.code").value("INVOICE_INVALID_DUE_DATE"));

        // 2e: missing UC49 calculation
        UUID period3 = createPeriod(tenancyId, DEC.plusMonths(1), DEC.plusMonths(2));
        UUID uncalculatedDraft = UUID.randomUUID();
        jdbc.update("insert into invoices(id, period_id, lifecycle, due_date) values (?, ?, 'DRAFT', '2026-12-30')",
            uncalculatedDraft, period3);
        invoicePost("/api/v1/invoices/host/" + uncalculatedDraft + "/issue", hostCookie, null, Map.of("dueDate", "2026-12-30"))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.code").value("INVOICE_RECALCULATION_REQUIRED"));

        // 6b: version mismatch & stale fingerprint mismatch
        var review = getData(mvc.perform(get(base + "/issue-review").cookie(hostCookie)).andExpect(status().isOk()));
        long ver = review.path("version").asLong();
        String fp = review.path("sourceFingerprint").asText();

        invoicePost(base + "/issue", hostCookie, null, Map.of("dueDate", "2026-11-25", "version", ver + 99, "sourceFingerprint", fp))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.code").value("INVOICE_CONCURRENCY_CONFLICT"));
        invoicePost(base + "/issue", hostCookie, null, Map.of("dueDate", "2026-11-25", "version", ver, "sourceFingerprint", "wrong-fp"))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.code").value("INVOICE_STALE_SOURCE"));

        // 2g: real stale source change (service price changed after draft)
        jdbc.update("update service_price_revisions set unit_price=90000 where id=?", fixed.catalogRevision());
        mvc.perform(get(base + "/issue-review").cookie(hostCookie))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.canIssue").value(false));
        invoicePost(base + "/issue", hostCookie, null, Map.of("dueDate", "2026-11-25"))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.code").value("INVOICE_STALE_SOURCE"));

        // 2j: missing payment policy for room with total > 0
        UUID roomNoPolicy = createRoom(hostId, "P102", "Phòng 102");
        UUID tenNoPolicy = createTenancy(hostId, roomNoPolicy, customerId, NOV, DEC, "TERMINATED", 800_000L);
        UUID perTerm = createPeriod(tenNoPolicy, NOV, DEC);
        UUID termDraft = createDraft(perTerm, LocalDate.parse("2026-11-25"));
        invoicePost("/api/v1/invoices/host/" + termDraft + "/issue", hostCookie, null, Map.of("dueDate", "2026-11-25"))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.code").value("INVOICE_NO_PAYMENT_METHOD"));

        // 1b: now configure cash policy on P102 even though contract is TERMINATED -> issuance MUST succeed and old customer retains portal access!
        jdbc.update("""
            insert into room_payment_policies(room_id, host_id, allow_cash, allow_transfer, cash_default_id)
            values (?, ?, true, false, ?)
            """, roomNoPolicy, hostId, cashSourceId);
        invoicePost("/api/v1/invoices/host/" + termDraft + "/issue", hostCookie, null, Map.of("dueDate", "2026-11-25"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.issuance.lifecycle").value("ISSUED"))
            .andExpect(jsonPath("$.data.issuance.total").value(800_000));
        mvc.perform(get("/api/v1/invoices/customer/" + termDraft).cookie(customerCookie))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.invoice.total").value(800_000));
    }

    @Test
    void paymentPoliciesZeroTotalPartialPaymentPastDueAndCashOverride() throws Exception {
        // 1) Past-due 3a + Zero total 11a without any payment policy (created on 2026-11-10, reviewed on 2026-11-15)
        clock.now = Instant.parse("2026-11-10T08:00:00Z");
        hostCookie = cookie(hostAccount);
        UUID pastTenancy = createTenancy(hostId, createRoom(hostId, "P201", "P201"), customerId, NOV, null, "ACTIVE", 1_000_000L);
        UUID pastPeriod = createPeriod(pastTenancy, NOV, DEC);
        invoiceWrite(put("/api/v1/invoices/host/drafts/periods/" + pastPeriod + "/rent-waiver"),
            hostCookie, Map.of("active", true, "reason", "Miễn 100% tiền phòng")).andExpect(status().isOk());
        UUID zeroDraft = createDraft(pastPeriod, LocalDate.parse("2026-11-10"), false);
        clock.now = Instant.parse("2026-11-15T08:00:00Z");
        hostCookie = cookie(hostAccount);
        String zeroBase = "/api/v1/invoices/host/" + zeroDraft;

        var zeroReview = getData(mvc.perform(get(zeroBase + "/issue-review").cookie(hostCookie)).andExpect(status().isOk()));
        assertTrue(zeroReview.path("canIssue").asBoolean());
        assertTrue(zeroReview.path("requiresConfirmation").asBoolean());
        assertTrue(zeroReview.path("pastDue").asBoolean());
        assertEquals(0L, zeroReview.path("total").asLong());

        long ver = zeroReview.path("version").asLong();
        String fp = zeroReview.path("sourceFingerprint").asText();

        // Missing confirmation
        invoicePost(zeroBase + "/issue", hostCookie, null, Map.of("version", ver, "sourceFingerprint", fp))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.code").value("INVOICE_PAST_DUE_CONFIRMATION_REQUIRED"));

        // Confirmed without reason when version provided
        invoicePost(zeroBase + "/issue", hostCookie, null,
            Map.of("version", ver, "sourceFingerprint", fp, "confirmPastDue", true, "pastDueReason", "   "))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.code").value("INVOICE_PAST_DUE_REASON_REQUIRED"));

        // Confirmed with reason -> succeeds as PAID, 0 remaining, SETTLED
        invoicePost(zeroBase + "/issue", hostCookie, "zero-past-due",
            Map.of("version", ver, "sourceFingerprint", fp, "confirmPastDue", true,
                "pastDueReason", "Khách hẹn đối chiếu muộn", "sendNotification", false))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.invoice.payment_status").value("PAID"))
            .andExpect(jsonPath("$.data.transfer.status").value("SETTLED"))
            .andExpect(jsonPath("$.data.issuance.total").value(0))
            .andExpect(jsonPath("$.data.issuance.remaining").value(0))
            .andExpect(jsonPath("$.data.issuance.pastDueConfirmed").value(true))
            .andExpect(jsonPath("$.data.issuance.notificationStatus").value("NOT_REQUESTED"));
        assertEquals("Khách hẹn đối chiếu muộn",
            jdbc.queryForObject("select past_due_reason from invoices where id=?", String.class, zeroDraft));
        assertEquals(0, jdbc.queryForObject("select count(*) from invoice_notification_outbox where invoice_id=?", Integer.class, zeroDraft));

        // 2) Dual payment policy with inactive bank (2b) + Partial pre-confirmed payment (11b)
        jdbc.update("""
            insert into room_payment_policies(room_id, host_id, allow_cash, allow_transfer, cash_default_id, bank_default_id)
            values (?, ?, true, true, ?, ?)
            """, roomId, hostId, cashSourceId, bankSourceId);
        jdbc.update("update funding_sources set active=false where id=?", bankSourceId);
        UUID dualDraft = createDraft(periodId, LocalDate.parse("2026-11-25"));
        // Pre-existing confirmed & pending payments
        jdbc.update("""
            insert into payments(id, host_id, source_id, invoice_id, amount, method, status, paid_at)
            values (?, ?, ?, ?, 300000, 'CASH', 'CONFIRMED', ?),
                   (?, ?, ?, ?, 200000, 'CASH', 'PENDING', ?)
            """, UUID.randomUUID(), hostId, cashSourceId, dualDraft, Timestamp.from(clock.instant()),
            UUID.randomUUID(), hostId, cashSourceId, dualDraft, Timestamp.from(clock.instant()));

        String dualBase = "/api/v1/invoices/host/" + dualDraft;
        var dualReview = getData(mvc.perform(get(dualBase + "/issue-review").cookie(hostCookie)).andExpect(status().isOk()));
        assertTrue(dualReview.path("transferUnavailable").asBoolean());
        assertTrue(dualReview.path("canConfirmCashOnly").asBoolean());
        assertEquals(300_000L, dualReview.path("paidAmount").asLong());
        assertEquals(700_000L, dualReview.path("expectedRemaining").asLong());

        // Without CASH_ONLY_OVERRIDE -> 409
        invoicePost(dualBase + "/issue", hostCookie, null,
            Map.of("dueDate", "2026-11-25", "version", dualReview.path("version").asLong(),
                "sourceFingerprint", dualReview.path("sourceFingerprint").asText()))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.code").value("INVOICE_TRANSFER_UNAVAILABLE_CONFIRM_CASH"));

        // With CASH_ONLY_OVERRIDE -> 200 OK, policy allow_transfer untouched!
        invoicePost(dualBase + "/issue", hostCookie, "dual-override",
            Map.of("dueDate", "2026-11-25", "version", dualReview.path("version").asLong(),
                "sourceFingerprint", dualReview.path("sourceFingerprint").asText(),
                "confirmedPaymentMode", "CASH_ONLY_OVERRIDE"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.issuance.confirmedPaymentMode").value("CASH_ONLY_OVERRIDE"))
            .andExpect(jsonPath("$.data.issuance.paidAmount").value(300_000))
            .andExpect(jsonPath("$.data.issuance.remaining").value(700_000))
            .andExpect(jsonPath("$.data.issuance.paymentStatus").value("PARTIALLY_PAID"))
            .andExpect(jsonPath("$.data.transfer.status").value("CASH_ONLY"));
        assertTrue(Boolean.TRUE.equals(
            jdbc.queryForObject("select allow_transfer from room_payment_policies where room_id=?", Boolean.class, roomId)));
    }

    @Test
    void batchPreviewAndExecutionWithPartialSuccessIdempotencyAndConcurrency() throws Exception {
        UUID room2 = createRoom(hostId, "P202", "P202");
        UUID room3 = createRoom(hostId, "P203", "P203");
        UUID room4 = createRoom(hostId, "P204", "P204");
        for (UUID r : List.of(roomId, room2, room3, room4)) {
            jdbc.update("""
                insert into room_payment_policies(room_id, host_id, allow_cash, allow_transfer, cash_default_id)
                values (?, ?, true, false, ?)
                """, r, hostId, cashSourceId);
        }
        // Draft 1: Eligible
        UUID d1 = createDraft(periodId, LocalDate.parse("2026-11-25"));
        // Draft 2: Past due without prior confirmation (NEEDS_CONFIRMATION on 2026-11-15)
        clock.now = Instant.parse("2026-11-10T08:00:00Z");
        hostCookie = cookie(hostAccount);
        UUID t2 = createTenancy(hostId, room2, customerId, NOV, null, "ACTIVE", 900_000L);
        UUID d2 = createDraft(createPeriod(t2, NOV, DEC), LocalDate.parse("2026-11-10"), false);
        clock.now = Instant.parse("2026-11-15T08:00:00Z");
        hostCookie = cookie(hostAccount);
        // Draft 3: Missing meter reading (INCOMPLETE -> INELIGIBLE)
        UUID t3 = createTenancy(hostId, room3, customerId, NOV, null, "ACTIVE", 800_000L);
        createService(hostId, room3, "METERED", 3_000L, "Nước", "m3");
        UUID d3 = createDraft(createPeriod(t3, NOV, DEC), LocalDate.parse("2026-11-25"));
        // Draft 4: Already ISSUED
        UUID t4 = createTenancy(hostId, room4, customerId, NOV, null, "ACTIVE", 700_000L);
        UUID d4 = createDraft(createPeriod(t4, NOV, DEC), LocalDate.parse("2026-11-25"));
        invoicePost("/api/v1/invoices/host/" + d4 + "/issue", hostCookie, null, Map.of("dueDate", "2026-11-25"))
            .andExpect(status().isOk());

        // Batch Preview
        var previewRes = invoicePost("/api/v1/invoices/host/issue/batch-preview", hostCookie, null,
            Map.of("invoiceIds", List.of(d1, d2, d3, d4))).andExpect(status().isOk()).andReturn();
        var previewData = json.readTree(previewRes.getResponse().getContentAsString()).path("data");
        assertEquals(1, previewData.at("/counts/ELIGIBLE").asInt());
        assertEquals(1, previewData.at("/counts/NEEDS_CONFIRMATION").asInt());
        assertEquals(1, previewData.at("/counts/INELIGIBLE").asInt());
        assertEquals(1, previewData.at("/counts/ALREADY_ISSUED").asInt());

        // Batch Execute with confirmPastDue=true + duplicate d1 in list + Idempotency-Key
        String batchKey = "batch-run-1";
        var batchBody = Map.of(
            "invoiceIds", List.of(d1, d2, d3, d4, d1),
            "confirmPastDue", true,
            "pastDueReason", "Xác nhận hàng loạt",
            "sendNotification", true
        );
        var batchRes = invoicePost("/api/v1/invoices/host/issue/batch", hostCookie, batchKey, batchBody)
            .andExpect(status().isOk()).andReturn();
        var batchData = json.readTree(batchRes.getResponse().getContentAsString()).path("data");
        assertEquals(2, batchData.at("/counts/ISSUED").asInt());
        assertEquals(1, batchData.at("/counts/FAILED").asInt());
        assertEquals(1, batchData.at("/counts/ALREADY_ISSUED").asInt());
        assertEquals(1, batchData.at("/counts/SKIPPED").asInt());
        assertEquals(1_900_000L, batchData.path("totalIssuedAmount").asLong());

        // Verify d1 & d2 committed even though d3 failed!
        assertEquals("ISSUED", jdbc.queryForObject("select lifecycle from invoices where id=?", String.class, d1));
        assertEquals("ISSUED", jdbc.queryForObject("select lifecycle from invoices where id=?", String.class, d2));
        assertEquals("DRAFT", jdbc.queryForObject("select lifecycle from invoices where id=?", String.class, d3));

        // Replay exact same batch with Idempotency-Key -> d1 & d2 replay cleanly as ISSUED
        var replayData = getData(invoicePost("/api/v1/invoices/host/issue/batch", hostCookie, batchKey, batchBody)
            .andExpect(status().isOk()));
        assertEquals(2, replayData.at("/counts/ISSUED").asInt());
        assertEquals(1, jdbc.queryForObject("select count(*) from invoice_notification_outbox where invoice_id=?", Integer.class, d1));

        // Concurrent double POST /issue on fresh draft -> coherent single issue, identical invoiceNumber & paymentReference
        UUID room5 = createRoom(hostId, "P205", "P205");
        jdbc.update("insert into room_payment_policies(room_id, host_id, allow_cash, allow_transfer, cash_default_id) values (?, ?, true, false, ?)",
            room5, hostId, cashSourceId);
        UUID t5 = createTenancy(hostId, room5, customerId, NOV, null, "ACTIVE", 600_000L);
        UUID d5 = createDraft(createPeriod(t5, NOV, DEC), LocalDate.parse("2026-11-25"));
        try (var pool = Executors.newFixedThreadPool(2)) {
            Callable<JsonNode> call = () -> getData(
                invoicePost("/api/v1/invoices/host/" + d5 + "/issue", hostCookie, null, Map.of("dueDate", "2026-11-25"))
                    .andExpect(status().isOk()).andReturn());
            var f1 = pool.submit(call);
            var f2 = pool.submit(call);
            var r1 = f1.get(15, TimeUnit.SECONDS);
            var r2 = f2.get(15, TimeUnit.SECONDS);
            assertEquals(r1.at("/issuance/invoiceNumber").asText(), r2.at("/issuance/invoiceNumber").asText());
            assertEquals(r1.at("/issuance/paymentReference").asText(), r2.at("/issuance/paymentReference").asText());
        }
        assertEquals(1, jdbc.queryForObject("select count(*) from invoice_draft_history where invoice_id=? and operation='ISSUE'", Integer.class, d5));
        assertEquals(1, jdbc.queryForObject("select count(*) from invoice_notification_outbox where invoice_id=?", Integer.class, d5));
    }

    @Test
    void notificationOutboxDecouplingNoChannelAndPerChannelPartialRetry() throws Exception {
        UUID roomNoChannel = createRoom(hostId, "P301", "P301");
        jdbc.update("insert into room_payment_policies(room_id, host_id, allow_cash, allow_transfer, cash_default_id) values (?, ?, true, false, ?)",
            roomNoChannel, hostId, cashSourceId);
        jdbc.update("insert into room_payment_policies(room_id, host_id, allow_cash, allow_transfer, cash_default_id) values (?, ?, true, false, ?)",
            roomId, hostId, cashSourceId);

        // 1) Customer with no account & no email -> invoice ISSUED, outbox marks NO_CHANNEL (15a)
        UUID guestId = UUID.randomUUID();
        jdbc.update("insert into customers(id, host_id, full_name) values (?, ?, 'Khách không tài khoản')", guestId, hostId);
        UUID guestTenancy = createTenancy(hostId, roomNoChannel, guestId, NOV, null, "ACTIVE", 500_000L);
        UUID guestDraft = createDraft(createPeriod(guestTenancy, NOV, DEC), LocalDate.parse("2026-11-25"));
        invoicePost("/api/v1/invoices/host/" + guestDraft + "/issue", hostCookie, "no-channel",
            Map.of("dueDate", "2026-11-25", "sendNotification", true))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.issuance.lifecycle").value("ISSUED"));
        waitForOutboxAttempts(guestDraft, 1);
        assertEquals("NO_CHANNEL", jdbc.queryForObject(
            "select status from invoice_notification_outbox where invoice_id=?", String.class, guestDraft));

        // 2) Simulated EMAIL failure after commit -> invoice remains ISSUED, IN_APP succeeds once, retry delivers EMAIL without duplicating IN_APP (15b, Req 15-16)
        channelState.failEmail.set(true);
        UUID draftId = createDraft(periodId, LocalDate.parse("2026-11-25"));
        invoicePost("/api/v1/invoices/host/" + draftId + "/issue", hostCookie, "partial-retry",
            Map.of("dueDate", "2026-11-25", "sendNotification", true))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.issuance.lifecycle").value("ISSUED"));

        waitForOutboxAttempts(draftId, 1);
        assertEquals("ISSUED", jdbc.queryForObject("select lifecycle from invoices where id=?", String.class, draftId));
        assertEquals("PARTIAL_FAILED", jdbc.queryForObject(
            "select status from invoice_notification_outbox where invoice_id=?", String.class, draftId));
        assertEquals("SUCCEEDED", jdbc.queryForObject(
            "select channel_states->>'IN_APP' from invoice_notification_outbox where invoice_id=?", String.class, draftId));
        assertEquals("FAILED", jdbc.queryForObject(
            "select channel_states->>'EMAIL' from invoice_notification_outbox where invoice_id=?", String.class, draftId));
        assertEquals(1, channelState.inAppCalls.get());
        assertEquals(1, channelState.emailCalls.get());

        // Recover EMAIL and advance TestClock past 30s backoff
        channelState.failEmail.set(false);
        clock.now = clock.now.plusSeconds(45);
        notificationTrigger.dispatchPendingBatch();

        assertEquals("SUCCEEDED", jdbc.queryForObject(
            "select status from invoice_notification_outbox where invoice_id=?", String.class, draftId));
        assertEquals(1, channelState.inAppCalls.get(), "Already succeeded IN_APP must not be resent on retry");
        assertEquals(2, channelState.emailCalls.get(), "Failed EMAIL must be retried");
    }

    @Test
    @EnabledIfSystemProperty(named = "uc50.benchmark", matches = "true")
    void measuresSingleAndBatch100IssuanceLatency() throws Exception {
        jdbc.update("""
            insert into room_payment_policies(room_id, host_id, allow_cash, allow_transfer, cash_default_id, bank_default_id)
            values (?, ?, true, true, ?, ?)
            """, roomId, hostId, cashSourceId, bankSourceId);
        var drafts = new ArrayList<UUID>();
        for (int i = 0; i < 125; i++) {
            LocalDate from = DEC.plusDays(i);
            drafts.add(createDraft(createPeriod(tenancyId, from, from.plusDays(1)), LocalDate.parse("2026-12-30")));
        }
        // Warmup
        for (int i = 0; i < 5; i++) {
            invoicePost("/api/v1/invoices/host/" + drafts.get(i) + "/issue", hostCookie, null,
                Map.of("dueDate", "2026-12-30", "sendNotification", true)).andExpect(status().isOk());
        }

        long[] singleNanos = new long[20];
        for (int i = 0; i < singleNanos.length; i++) {
            UUID id = drafts.get(i + 5);
            long begin = System.nanoTime();
            invoicePost("/api/v1/invoices/host/" + id + "/issue", hostCookie, "bench-single-" + i,
                Map.of("dueDate", "2026-12-30", "sendNotification", true)).andExpect(status().isOk());
            singleNanos[i] = System.nanoTime() - begin;
        }
        Arrays.sort(singleNanos);
        double singleP95Ms = singleNanos[18] / 1_000_000.0;

        long batchBegin = System.nanoTime();
        invoicePost("/api/v1/invoices/host/issue/batch", hostCookie, "bench-batch-100",
            Map.of("invoiceIds", drafts.subList(25, 125), "sendNotification", true))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.counts.ISSUED").value(100))
            .andExpect(jsonPath("$.data.counts.FAILED").value(0));
        double batchMs = (System.nanoTime() - batchBegin) / 1_000_000.0;
        System.out.printf(Locale.ROOT, "UC50 benchmark: single p95 %.2f ms (n=20), batch-100 %.2f ms%n", singleP95Ms, batchMs);
        assertTrue(singleP95Ms < 1000.0, "Single issuance p95 exceeded 1s: " + singleP95Ms);
        assertTrue(batchMs < 5000.0, "Batch-100 issuance exceeded 5s: " + batchMs);
    }

    // --- Helpers ---

    private void waitForOutboxAttempts(UUID invoiceId, int minAttempts) {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (System.nanoTime() < deadline) {
            Integer attempts = jdbc.queryForObject(
                "select attempt_count from invoice_notification_outbox where invoice_id=?", Integer.class, invoiceId);
            String status = jdbc.queryForObject(
                "select status from invoice_notification_outbox where invoice_id=?", String.class, invoiceId);
            if (attempts != null && attempts >= minAttempts && !"PROCESSING".equals(status)) {
                return;
            }
            LockSupport.parkNanos(TimeUnit.MILLISECONDS.toNanos(25));
        }
        fail("Timed out waiting for async outbox dispatch for invoice " + invoiceId);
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

    private UUID createRoom(UUID ownerId, String code, String name) {
        UUID area = UUID.randomUUID(), building = UUID.randomUUID(), floor = UUID.randomUUID(), id = UUID.randomUUID();
        jdbc.update("insert into areas(id, host_id, name, active, created_at) values (?, ?, 'Khu A', true, ?)",
            area, ownerId, Timestamp.from(ORIGIN));
        jdbc.update("insert into buildings(id, area_id, name, address, active, created_at) values (?, ?, 'Chung Cư X', '123 Lê Lợi', true, ?)",
            building, area, Timestamp.from(ORIGIN));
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

    record ServiceRef(UUID config, UUID catalog, UUID roomRevision, UUID catalogRevision) {}

    private ServiceRef createService(UUID ownerId, UUID targetRoom, String method, long price, String name, String unit) {
        UUID catalog = UUID.randomUUID(), config = UUID.randomUUID(), cr = UUID.randomUUID(), rr = UUID.randomUUID();
        jdbc.update("""
            insert into catalog_services(id, host_id, name, unit, method, active, pricing_status, price_initialized_at, created_at, updated_at)
            values (?, ?, ?, ?, ?, true, 'CONFIGURED', ?, ?, ?)
            """, catalog, ownerId, name, unit, method, Timestamp.from(ORIGIN), Timestamp.from(ORIGIN), Timestamp.from(ORIGIN));
        jdbc.update("""
            insert into room_service_configs(id, room_id, service_id, applied_at, default_quantity, initialized_at, created_at, updated_at, application_source)
            values (?, ?, ?, ?, 1, ?, ?, ?, 'ROOM_PRIVATE')
            """, config, targetRoom, catalog, Timestamp.from(ORIGIN), Timestamp.from(ORIGIN), Timestamp.from(ORIGIN), Timestamp.from(ORIGIN));
        jdbc.update("insert into service_price_revisions(id, service_id, effective_from, unit_price, prorate, enabled) values (?, ?, ?, ?, false, true)",
            cr, catalog, Timestamp.from(ORIGIN), price);
        jdbc.update("insert into service_price_revisions(id, room_service_config_id, effective_from, enabled) values (?, ?, ?, true)",
            rr, config, Timestamp.from(ORIGIN));
        return new ServiceRef(config, catalog, rr, cr);
    }

    private UUID createReading(UUID targetPeriod, ServiceRef service, LocalDate fromDate, UUID actorId, long start, long end) {
        UUID req = UUID.randomUUID(), id = UUID.randomUUID();
        jdbc.update("""
            insert into period_meter_requirements(id, period_id, room_service_id, initial_period, basis_at, room_revision_id, service_name, unit, method)
            values (?, ?, ?, true, ?, ?, 'Điện sinh hoạt', 'kWh', 'METERED')
            """, req, targetPeriod, service.config(), Timestamp.from(fromDate.atStartOfDay(ZoneId.of("Asia/Ho_Chi_Minh")).toInstant()),
            service.roomRevision());
        jdbc.update("""
            insert into meter_readings(id, requirement_id, period_id, room_service_id, start_index, end_index, source, recorded_by, recorded_at)
            values (?, ?, ?, ?, ?, ?, 'HOST_CONFIRMED', ?, ?)
            """, id, req, targetPeriod, service.config(), BigDecimal.valueOf(start), BigDecimal.valueOf(end),
            actorId, Timestamp.from(clock.instant()));
        return id;
    }

    private UUID createDraft(UUID targetPeriod, LocalDate dueDate) throws Exception {
        return createDraft(targetPeriod, dueDate, true);
    }

    private UUID createDraft(UUID targetPeriod, LocalDate dueDate, boolean confirmPastDue) throws Exception {
        var res = invoicePost("/api/v1/invoices/host/drafts", hostCookie, null,
            Map.of("periodId", targetPeriod, "dueDate", dueDate.toString(), "confirmPastDue", confirmPastDue))
            .andExpect(status().isOk()).andReturn();
        return UUID.fromString(json.readTree(res.getResponse().getContentAsString()).at("/data/invoiceId").asText());
    }

    private Cookie cookie(UUID accountId) {
        return new Cookie("crm_access", sessions.create(accountId).accessToken());
    }

    private JsonNode getData(ResultActions actions) throws Exception {
        return getData(actions.andReturn());
    }

    private JsonNode getData(MvcResult res) throws Exception {
        return json.readTree(res.getResponse().getContentAsString()).path("data");
    }

    private ResultActions invoicePost(String url, Cookie cookie, String idempotencyKey, Map<String, ?> body) throws Exception {
        var req = post(url);
        if (idempotencyKey != null) {
            req.header("Idempotency-Key", idempotencyKey);
        }
        return invoiceWrite(req, cookie, body);
    }

    private ResultActions invoiceWrite(MockHttpServletRequestBuilder request, Cookie cookie, Map<String, ?> body) throws Exception {
        var csrf = mvc.perform(get("/api/v1/auth/csrf").cookie(cookie)).andExpect(status().isOk()).andReturn();
        String token = json.readTree(csrf.getResponse().getContentAsString()).at("/data/token").asText();
        return mvc.perform(request.cookie(cookie, csrf.getResponse().getCookie("crm_csrf"))
            .header("X-CSRF-TOKEN", token)
            .contentType(MediaType.APPLICATION_JSON)
            .content(json.writeValueAsString(body)));
    }

    static class TestClock extends Clock {
        volatile Instant now = Instant.parse("2026-11-15T08:00:00Z");
        @Override public ZoneId getZone() { return ZoneId.of("Asia/Ho_Chi_Minh"); }
        @Override public Clock withZone(ZoneId zone) { return this; }
        @Override public Instant instant() { return now; }
    }

    static class TestChannelState {
        final AtomicBoolean failEmail = new AtomicBoolean(false);
        final AtomicInteger inAppCalls = new AtomicInteger();
        final AtomicInteger emailCalls = new AtomicInteger();
        void reset() {
            failEmail.set(false);
            inAppCalls.set(0);
            emailCalls.set(0);
        }
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class TestConfig {
        @Bean @Primary
        TestClock testClock() {
            return new TestClock();
        }

        @Bean
        TestChannelState testChannelState() {
            return new TestChannelState();
        }

        @Bean
        ChannelAdapter inAppAdapter(TestChannelState state) {
            return new ChannelAdapter() {
                @Override public Channel channel() { return Channel.IN_APP; }
                @Override public void send(DeliveryPayload payload) {
                    state.inAppCalls.incrementAndGet();
                }
            };
        }

        @Bean
        ChannelAdapter emailAdapter(TestChannelState state) {
            return new ChannelAdapter() {
                @Override public Channel channel() { return Channel.EMAIL; }
                @Override public void send(DeliveryPayload payload) {
                    state.emailCalls.incrementAndGet();
                    if (state.failEmail.get()) {
                        throw new IllegalStateException("Simulated SMTP outage");
                    }
                }
            };
        }
    }
}
