package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service;

import jakarta.servlet.http.Cookie;
import org.apache.poi.xwpf.usermodel.*;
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
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.*;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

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
@Import(InvoiceExportPostgresIT.TestConfig.class)
class InvoiceExportPostgresIT {
    private static PostgreSQLContainer postgres;
    private static final Instant ORIGIN = Instant.parse("2026-09-01T00:00:00Z");

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        String external = System.getenv("UC53_TEST_JDBC_URL");
        if (external != null && !external.isBlank()) {
            if (!external.matches("jdbc:postgresql://(?:127\\.0\\.0\\.1|localhost)(?::[0-9]+)?/uc53_test(?:_[A-Za-z0-9]+)?")) {
                throw new IllegalArgumentException("UC53 integration database must be named uc53_test or uc53_test_<suffix>");
            }
            registry.add("spring.datasource.url", () -> external);
            registry.add("spring.datasource.username", () -> System.getenv().getOrDefault("UC53_TEST_DB_USER", "uc53_test"));
            registry.add("spring.datasource.password", () -> System.getenv().getOrDefault("UC53_TEST_DB_PASSWORD", ""));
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
    @Autowired FileStorageService fileStorageService;
    @Autowired TestClock clock;

    UUID hostId, hostAccount, customerId, customerAccount, otherCustomerId, otherCustomerAccount;
    UUID roomId, cashSourceId, templateId, templateVersionId;
    Cookie hostCookie, customerCookie, otherCustomerCookie;

    @BeforeEach
    void fixture() throws Exception {
        clock.now = Instant.parse("2026-11-15T08:00:00Z");
        jdbc.execute("truncate table document_export_audit_logs, security_audit_logs, exported_documents, template_versions, document_templates, accounts cascade");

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

        roomId = createRoom(hostId, "P101", "Phòng 101");
        cashSourceId = createFundingSource(hostId, "Quỹ tiền mặt", "CASH");

        byte[] docxTemplate = buildSampleInvoiceDocxTemplate();
        FileStorageService.StoredFile storedTpl = fileStorageService.store(docxTemplate, "invoice-tpl.docx", "templates/" + hostId);

        templateId = UUID.randomUUID();
        templateVersionId = UUID.randomUUID();
        jdbc.update("""
            insert into document_templates(id, host_id, name, type, is_default, active, created_at, updated_at)
            values (?, ?, 'Mẫu Hóa Đơn Chuẩn', 'INVOICE', true, true, ?, ?)
            """, templateId, hostId, Timestamp.from(ORIGIN), Timestamp.from(ORIGIN));
        jdbc.update("""
            insert into template_versions(id, template_id, version_no, file_url, file_key, file_name, file_size, file_type, detected_variables, created_at)
            values (?, ?, 1, ?, ?, 'invoice-tpl.docx', ?, 'DOCX', '["ma_hoa_don","khach_thue_ten","tong_tien","qr_thanh_toan"]', ?)
            """, templateVersionId, templateId, storedTpl.fileUrl(), storedTpl.fileKey(), storedTpl.fileSize(), Timestamp.from(ORIGIN));

        hostCookie = cookie(hostAccount);
        customerCookie = cookie(customerAccount);
        otherCustomerCookie = cookie(otherCustomerAccount);
    }

    @Test
    void flywayV34ExportSingleCacheReuse5aCustomerPortal1aAndSecurityAuditE1aE1b() throws Exception {
        assertEquals(1, jdbc.queryForObject(
                "select count(*) from flyway_schema_history where success and version='34'", Integer.class));

        UUID tenancy = createTenancy(hostId, roomId, customerId, LocalDate.of(2026, 1, 1), LocalDate.of(2026, 10, 31), "TERMINATED", 2_000_000L);
        UUID pIssued = createPeriod(tenancy, LocalDate.of(2026, 9, 1), LocalDate.of(2026, 10, 1));
        UUID issuedId = insertIssuedInvoice(pIssued, "INV-202609-0001", LocalDate.of(2026, 11, 25), 2_000_000L, "REF9001");

        UUID pDraft = createPeriod(tenancy, LocalDate.of(2026, 10, 1), LocalDate.of(2026, 10, 31));
        UUID draftId = insertDraftInvoice(pDraft, LocalDate.of(2026, 11, 25));

        // 1. Host exports PDF
        JsonNode export1 = postWithCsrf("/api/v1/invoices/host/" + issuedId + "/export", hostCookie, Map.of("format", "PDF"));
        assertFalse(export1.path("reusedFromCache").asBoolean());
        assertEquals("PDF", export1.path("format").asText());
        assertTrue(export1.path("fileName").asText().contains("INV-202609-0001_P101_2026-09.pdf"));
        UUID docId1 = UUID.fromString(export1.path("documentId").asText());

        byte[] pdfBytes = mvc.perform(get(export1.path("downloadUrl").asText()).cookie(hostCookie))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray();
        assertTrue(new String(pdfBytes, 0, 5, StandardCharsets.US_ASCII).startsWith("%PDF-"));

        // 2. 5a: Re-export without debt change -> reusedFromCache = true
        JsonNode export2 = postWithCsrf("/api/v1/invoices/host/" + issuedId + "/export", hostCookie, Map.of("format", "PDF"));
        assertTrue(export2.path("reusedFromCache").asBoolean());
        assertEquals(docId1.toString(), export2.path("documentId").asText());

        // 3. Payment changes debt -> must regenerate new ExportedDocument
        insertPayment(issuedId, hostId, cashSourceId, new BigDecimal("500000"), "CASH", "CONFIRMED");
        JsonNode export3 = postWithCsrf("/api/v1/invoices/host/" + issuedId + "/export", hostCookie, Map.of("format", "PDF"));
        assertFalse(export3.path("reusedFromCache").asBoolean());
        assertNotEquals(docId1.toString(), export3.path("documentId").asText());

        // 4. 1a: Customer exports & downloads PDF (even on TERMINATED contract), reuses doc3 cache!
        JsonNode custExport = postWithCsrf("/api/v1/invoices/customer/" + issuedId + "/export", customerCookie, Map.of());
        assertTrue(custExport.path("reusedFromCache").asBoolean());
        byte[] custPdf = mvc.perform(get(custExport.path("downloadUrl").asText()).cookie(customerCookie))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray();
        assertTrue(new String(custPdf, 0, 5, StandardCharsets.US_ASCII).startsWith("%PDF-"));

        // 5. E1b: Customer exporting DRAFT -> 404 without security_audit_logs
        postRaw("/api/v1/invoices/customer/" + draftId + "/export", customerCookie, Map.of())
                .andExpect(status().isNotFound());
        assertEquals(0, jdbc.queryForObject("select count(*) from security_audit_logs", Integer.class));

        // 6. E1a: Other customer exporting issuedId -> 403 + security_audit_logs
        postRaw("/api/v1/invoices/customer/" + issuedId + "/export", otherCustomerCookie, Map.of())
                .andExpect(status().isForbidden());
        assertEquals(1, jdbc.queryForObject(
                "select count(*) from security_audit_logs where resource_id=? and event_type='INVOICE_EXPORT_DENIED'",
                Integer.class, issuedId));
    }

    @Test
    void hostDraftWatermarkPreview4aAndBatchZip2aWithLocalFailure() throws Exception {
        UUID tenancy = createTenancy(hostId, roomId, customerId, LocalDate.of(2026, 1, 1), null, "ACTIVE", 1_500_000L);
        UUID pIssued1 = createPeriod(tenancy, LocalDate.of(2026, 8, 1), LocalDate.of(2026, 9, 1));
        UUID pIssued2 = createPeriod(tenancy, LocalDate.of(2026, 9, 1), LocalDate.of(2026, 10, 1));
        UUID pDraft = createPeriod(tenancy, LocalDate.of(2026, 11, 1), LocalDate.of(2026, 12, 1));

        UUID inv1 = insertIssuedInvoice(pIssued1, "INV-B-01", LocalDate.of(2026, 11, 25), 1_500_000L, "REFB01");
        UUID inv2 = insertIssuedInvoice(pIssued2, "INV-B-02", LocalDate.of(2026, 11, 25), 1_500_000L, "REFB02");

        // Create real DRAFT via UC48 API so DraftService.review works for 4a preview
        var csrf = mvc.perform(get("/api/v1/auth/csrf").cookie(hostCookie)).andExpect(status().isOk()).andReturn();
        String token = json.readTree(csrf.getResponse().getContentAsString()).at("/data/token").asText();
        var draftRes = mvc.perform(post("/api/v1/invoices/host/drafts")
                        .cookie(hostCookie, csrf.getResponse().getCookie("crm_csrf"))
                        .header("X-CSRF-TOKEN", token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("periodId", pDraft, "dueDate", "2026-11-25", "confirmPastDue", true))))
                .andExpect(status().isOk()).andReturn();
        UUID draftId = UUID.fromString(json.readTree(draftRes.getResponse().getContentAsString()).at("/data/invoiceId").asText());

        // 4a: Preview DRAFT
        JsonNode previewData = postWithCsrf("/api/v1/invoices/host/" + draftId + "/preview", hostCookie, null);
        byte[] previewPdf = mvc.perform(get(previewData.path("previewUrl").asText()).cookie(hostCookie))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray();
        assertTrue(new String(previewPdf, 0, 5, StandardCharsets.US_ASCII).startsWith("%PDF-"));
        assertEquals(0, jdbc.queryForObject("select count(*) from exported_documents where invoice_id=?", Integer.class, draftId));

        // 2a: Batch ZIP with 2 ISSUED + 1 DRAFT
        JsonNode batch = postWithCsrf("/api/v1/invoices/host/export/batch", hostCookie,
                Map.of("invoiceIds", List.of(inv1, inv2, draftId)));
        assertEquals(3, batch.path("totalRequested").asInt());
        assertEquals(2, batch.path("successCount").asInt());
        assertEquals(1, batch.path("failedCount").asInt());

        byte[] zipBytes = mvc.perform(get(batch.path("downloadUrl").asText()).cookie(hostCookie))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray();

        List<String> entries = new ArrayList<>();
        try (ZipInputStream zis = new ZipInputStream(new ByteArrayInputStream(zipBytes))) {
            ZipEntry entry;
            while ((entry = zis.getNextEntry()) != null) {
                entries.add(entry.getName());
                assertTrue(zis.readAllBytes().length > 100);
            }
        }
        assertEquals(2, entries.size());
    }

    @Test
    @EnabledIfSystemProperty(named = "uc53.benchmark", matches = "true")
    void benchmarkSinglePdfAndBatch50ZipUnderSla() throws Exception {
        UUID tenancy = createTenancy(hostId, roomId, customerId, LocalDate.of(2020, 1, 1), null, "ACTIVE", 2_000_000L);
        List<UUID> ids = new ArrayList<>(50);
        for (int i = 0; i < 50; i++) {
            LocalDate from = LocalDate.of(2020, 1, 1).plusMonths(i);
            UUID p = createPeriod(tenancy, from, from.plusMonths(1));
            ids.add(insertIssuedInvoice(p, "INV-PERF-" + i, LocalDate.of(2026, 11, 25), 2_000_000L, "REFP" + i));
        }

        // Single PDF SLA < 2000ms
        long t0 = System.nanoTime();
        postWithCsrf("/api/v1/invoices/host/" + ids.get(0) + "/export", hostCookie, Map.of("format", "PDF"));
        long singleMs = (System.nanoTime() - t0) / 1_000_000;

        // Batch 50 ZIP SLA < 15000ms
        long t1 = System.nanoTime();
        JsonNode batch = postWithCsrf("/api/v1/invoices/host/export/batch", hostCookie, Map.of("invoiceIds", ids));
        long batchMs = (System.nanoTime() - t1) / 1_000_000;
        assertEquals(50, batch.path("successCount").asInt());

        System.out.println("UC53 Benchmark: singlePdf=" + singleMs + "ms, batch50Zip=" + batchMs + "ms");
        assertTrue(singleMs < 2000, "Single PDF export exceeded 2000ms: " + singleMs + "ms");
        assertTrue(batchMs < 15000, "Batch 50 ZIP exceeded 15000ms: " + batchMs + "ms");
    }

    private byte[] buildSampleInvoiceDocxTemplate() throws Exception {
        try (XWPFDocument doc = new XWPFDocument();
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            doc.createStyles();
            XWPFParagraph title = doc.createParagraph();
            title.createRun().setText("HÓA ĐƠN THANH TOÁN {ma_hoa_don}");
            XWPFParagraph party = doc.createParagraph();
            party.createRun().setText("Khách thuê: {khach_thue_ten} - Phòng: {phong_so} - Kỳ: {ky_thanh_toan}");
            XWPFParagraph totals = doc.createParagraph();
            totals.createRun().setText("Tổng tiền: {tong_tien} | Đã trả: {da_thanh_toan} | Còn nợ: {con_no}");

            XWPFTable table = doc.createTable(2, 4);
            table.getRow(0).getCell(0).setText("Khoản phí");
            table.getRow(0).getCell(1).setText("Diễn giải");
            table.getRow(0).getCell(2).setText("Số lượng");
            table.getRow(0).getCell(3).setText("Thành tiền");
            table.getRow(1).getCell(0).setText("{ten_khoan_phi}");
            table.getRow(1).getCell(1).setText("{dien_giai_phi}");
            table.getRow(1).getCell(2).setText("{so_luong}");
            table.getRow(1).getCell(3).setText("{thanh_tien}");

            XWPFParagraph qrP = doc.createParagraph();
            qrP.createRun().setText("Mã QR thanh toán: {qr_thanh_toan}");
            doc.write(out);
            return out.toByteArray();
        }
    }

    private JsonNode postWithCsrf(String url, Cookie cookie, Object body) throws Exception {
        var res = postRaw(url, cookie, body).andExpect(status().isOk()).andReturn();
        return json.readTree(res.getResponse().getContentAsString()).path("data");
    }

    private org.springframework.test.web.servlet.ResultActions postRaw(String url, Cookie cookie, Object body) throws Exception {
        var csrf = mvc.perform(get("/api/v1/auth/csrf").cookie(cookie)).andExpect(status().isOk()).andReturn();
        String token = json.readTree(csrf.getResponse().getContentAsString()).at("/data/token").asText();
        var req = post(url)
                .cookie(cookie, csrf.getResponse().getCookie("crm_csrf"))
                .header("X-CSRF-TOKEN", token);
        if (body != null) {
            req.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body));
        }
        return mvc.perform(req);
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
        jdbc.update("insert into buildings(id, area_id, name, address, active, created_at) values (?, ?, 'Tòa Alpha', '123 Lê Lợi', true, ?)",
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

    private UUID createFundingSource(UUID ownerId, String name, String type) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
            insert into funding_sources(id, host_id, name, name_key, type, active)
            values (?, ?, ?, ?, ?, true)
            """, id, ownerId, name, name.toLowerCase(Locale.ROOT) + "-" + id, type);
        return id;
    }

    private UUID insertDraftInvoice(UUID periodId, LocalDate dueDate) {
        UUID id = UUID.randomUUID();
        jdbc.update("insert into invoices(id, period_id, due_date, lifecycle) values (?, ?, ?, 'DRAFT')",
                id, periodId, dueDate);
        return id;
    }

    private UUID insertIssuedInvoice(UUID periodId, String number, LocalDate dueDate, long total, String ref) {
        UUID id = UUID.randomUUID();
        jdbc.update("update billing_periods set status='SEALED' where id=?", periodId);
        String snap = """
            {
              "invoiceId": "%s",
              "invoiceNumber": "%s",
              "total": %d,
              "subtotal": %d,
              "bankBin": "970422",
              "lines": [{"name": "Tiền phòng", "quantity": 1, "unitPrice": %d, "amount": %d, "basis": "Cố định"}],
              "instructions": {
                "policyVersion": 1,
                "allowCash": true,
                "allowTransfer": true,
                "bankRecipient": {"bankCode": "MB", "bankName": "MB", "accountNumber": "0123456789", "accountHolder": "NGUYEN VAN CHU"}
              },
              "customer": {"fullName": "Nguyễn Văn A"},
              "contract": {"contractNumber": "HD-001", "rentalStatus": "ACTIVE"},
              "roomCode": "P101",
              "buildingName": "Tòa Alpha"
            }
            """.formatted(id, number, total, total, total, total);
        jdbc.update("""
            insert into invoices(id, period_id, number, due_date, issued_at, issued_by, lifecycle, payment_reference, issued_snapshot)
            values (?, ?, ?, ?, ?, ?, 'ISSUED', ?, cast(? as jsonb))
            """, id, periodId, number, dueDate, Timestamp.from(clock.instant()), hostAccount, ref, snap);
        return id;
    }

    private void insertPayment(UUID invoiceId, UUID ownerId, UUID sourceId, BigDecimal amount, String method, String status) {
        jdbc.update("""
            insert into payments(id, invoice_id, host_id, source_id, paid_at, amount, method, status)
            values (?, ?, ?, ?, ?, ?, ?, ?)
            """, UUID.randomUUID(), invoiceId, ownerId, sourceId, Timestamp.from(clock.instant()), amount, method, status);
    }

    private Cookie cookie(UUID accountId) {
        return new Cookie("crm_access", sessions.create(accountId).accessToken());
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
