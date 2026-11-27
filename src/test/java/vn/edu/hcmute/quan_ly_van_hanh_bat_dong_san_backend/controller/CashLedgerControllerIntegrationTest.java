package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller;

import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.auth.AuthTestConfiguration;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.FileStorageService;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.SessionService;

import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Import(AuthTestConfiguration.class)
class CashLedgerControllerIntegrationTest {

    @Autowired private MockMvc mvc;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private SessionService sessions;
    @Autowired private ObjectMapper json;
    @Autowired private FileStorageService fileStorageService;
    @Autowired private java.time.Clock clock;

    private UUID hostA;
    private UUID hostB;
    private Cookie hostACookie;
    private Cookie hostBCookie;
    private Cookie customerCookie;
    private UUID cashSourceA;
    private UUID bankSourceA;
    private UUID areaA;
    private UUID buildingA;
    private UUID roomA;

    @BeforeEach
    void setUp() {
        for (String table : List.of("security_audit_logs", "cash_entry_attachments", "cash_entries", "payments",
                "funding_sources", "rooms", "floors", "buildings", "areas", "auth_sessions", "customers", "hosts", "accounts")) {
            jdbc.update("DELETE FROM " + table);
        }
        jdbc.execute("""
                CREATE TABLE IF NOT EXISTS cash_categories (
                    code VARCHAR(40) PRIMARY KEY,
                    name VARCHAR(100) NOT NULL,
                    direction VARCHAR(10) NOT NULL,
                    affects_profit BOOLEAN NOT NULL
                )
                """);
        jdbc.update("MERGE INTO cash_categories (code, name, direction, affects_profit) KEY(code) VALUES ('RENT', 'Tiền thuê', 'IN', true)");
        jdbc.update("MERGE INTO cash_categories (code, name, direction, affects_profit) KEY(code) VALUES ('REPAIR', 'Chi sửa chữa', 'OUT', true)");
        jdbc.update("MERGE INTO cash_categories (code, name, direction, affects_profit) KEY(code) VALUES ('DEPOSIT_RECEIPT', 'Nhận cọc', 'IN', false)");
        jdbc.update("MERGE INTO cash_categories (code, name, direction, affects_profit) KEY(code) VALUES ('OPERATING_EXPENSE', 'Chi vận hành', 'OUT', true)");

        UUID accA = createAccount("HOST");
        hostA = createHost(accA, "Nhà trọ An Bình");
        hostACookie = sessionCookie(accA);

        UUID accB = createAccount("HOST");
        hostB = createHost(accB, "Nhà trọ Bình Minh");
        hostBCookie = sessionCookie(accB);

        UUID accCust = createAccount("CUSTOMER");
        createCustomer(accCust, hostA);
        customerCookie = sessionCookie(accCust);

        cashSourceA = createSource(hostA, "Quỹ tiền mặt", "CASH");
        bankSourceA = createSource(hostA, "Vietcombank", "BANK");

        Timestamp ts = Timestamp.from(Instant.now());
        areaA = UUID.randomUUID();
        jdbc.update("INSERT INTO areas(id, host_id, name, active, created_at, updated_at) VALUES (?, ?, ?, true, ?, ?)", areaA, hostA, "Khu A", ts, ts);
        buildingA = UUID.randomUUID();
        jdbc.update("INSERT INTO buildings(id, area_id, name, active, created_at, updated_at) VALUES (?, ?, ?, true, ?, ?)", buildingA, areaA, "Tòa A1", ts, ts);
        UUID floorA = UUID.randomUUID();
        jdbc.update("INSERT INTO floors(id, building_id, name, level, created_at, updated_at) VALUES (?, ?, ?, ?, ?, ?)", floorA, buildingA, "Tầng 1", 1, ts, ts);
        roomA = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO rooms(id, floor_id, code, name, area, default_rent, default_deposit, maintenance, created_at, updated_at)
                VALUES (?, ?, ?, ?, 25.0, 3000000, 3000000, false, ?, ?)
                """, roomA, floorA, "P101", "Phòng 101", ts, ts);
    }

    @Test
    void uc56_summaryFiltersDetailAndAttachments_workEndToEnd() throws Exception {
        Instant now = LocalDate.now(clock.withZone(ZoneId.of("Asia/Ho_Chi_Minh"))).atTime(10, 0).atZone(ZoneId.of("Asia/Ho_Chi_Minh")).toInstant();

        // 1. Thu tiền thuê (affectsProfit = true) = 3,000,000
        UUID rentEntry = insertEntry(hostA, cashSourceA, 3_000_000L, "IN", "MANUAL", "RENT", true, now, areaA, buildingA, roomA, "Thu tiền phòng", null, null, null);
        // 2. Chi sửa chữa (affectsProfit = true) = 500,000 (chi phí chung)
        UUID repairEntry = insertEntry(hostA, cashSourceA, 500_000L, "OUT", "MANUAL", "REPAIR", true, now.plusSeconds(60), null, null, null, "Sửa ống nước", null, null, null);
        // 3. Nhận cọc (affectsProfit = false) = 2,000,000
        UUID depositEntry = insertEntry(hostA, bankSourceA, 2_000_000L, "IN", "DEPOSIT_RECEIPT", "DEPOSIT_RECEIPT", false, now.plusSeconds(120), areaA, buildingA, roomA, "Nhận cọc P101", null, null, null);
        // 4. Chuyển quỹ nội bộ 1,000,000 từ cashSourceA -> bankSourceA (excluded when sourceId == null)
        UUID transferId = UUID.randomUUID();
        UUID transferOut = insertEntry(hostA, cashSourceA, 1_000_000L, "OUT", "INTERNAL_TRANSFER", null, false, now.plusSeconds(180), null, null, null, "Nạp ngân hàng", transferId, null, null);
        insertEntry(hostA, bankSourceA, 1_000_000L, "IN", "INTERNAL_TRANSFER", null, false, now.plusSeconds(180), null, null, null, "Nạp ngân hàng", transferId, null, null);

        // Attachment on repairEntry
        var stored = fileStorageService.store("receipt-bytes".getBytes(StandardCharsets.UTF_8), "hoa-don-sua.png", "cash-attachments");
        UUID attId = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO cash_entry_attachments(id, host_id, entry_id, file_name, content_type, file_size, storage_key, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                """, attId, hostA, repairEntry, "hoa-don-sua.png", "image/png", stored.fileSize(), stored.fileKey(), Timestamp.from(now));

        // Check whole ledger summary (excludes internal transfer)
        String body = mvc.perform(get("/api/v1/cash-ledger").cookie(hostACookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(5))
                .andExpect(jsonPath("$.data.summary.totalIncome").value(5_000_000))
                .andExpect(jsonPath("$.data.summary.totalExpense").value(500_000))
                .andExpect(jsonPath("$.data.summary.netCashFlow").value(4_500_000))
                .andExpect(jsonPath("$.data.summary.estimatedProfit").value(2_500_000))
                .andReturn().getResponse().getContentAsString();

        JsonNode root = json.readTree(body);
        assertNotNull(root.path("data").path("items").get(0).path("voucherCode").asText());

        // Filter by specific sourceId = bankSourceA -> includes internal transfer IN (+1,000,000)
        mvc.perform(get("/api/v1/cash-ledger").cookie(hostACookie).param("sourceId", bankSourceA.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.summary.totalIncome").value(3_000_000))
                .andExpect(jsonPath("$.data.summary.totalExpense").value(0))
                .andExpect(jsonPath("$.data.summary.estimatedProfit").value(0));

        // Filter by scopeType=COMMON_EXPENSE -> only repairEntry + transfer legs (null property)
        mvc.perform(get("/api/v1/cash-ledger").cookie(hostACookie)
                        .param("scopeType", "COMMON_EXPENSE")
                        .param("affectsProfit", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andExpect(jsonPath("$.data.items[0].id").value(repairEntry.toString()))
                .andExpect(jsonPath("$.data.items[0].hasAttachments").value(true));

        // Detail for depositEntry (8b)
        mvc.perform(get("/api/v1/cash-ledger/{id}", depositEntry).cookie(hostACookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.profitWarning").value("Dòng tiền ký quỹ - Không tính vào lợi nhuận kinh doanh"));

        // Detail for internal transfer (8d)
        mvc.perform(get("/api/v1/cash-ledger/{id}", transferOut).cookie(hostACookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.fromSourceId").value(cashSourceA.toString()))
                .andExpect(jsonPath("$.data.toSourceId").value(bankSourceA.toString()));

        // Download attachment (8c)
        mvc.perform(get("/api/v1/cash-ledger/{id}/attachments/{attId}/download", repairEntry, attId)
                        .cookie(hostACookie).param("inline", "true"))
                .andExpect(status().isOk())
                .andExpect(content().contentType("image/png"))
                .andExpect(content().bytes("receipt-bytes".getBytes(StandardCharsets.UTF_8)));
    }

    @Test
    void uc56_securityE1a_blocksCustomerAndCrossHostWithAuditLog() throws Exception {
        Instant now = Instant.now();
        UUID entryA = insertEntry(hostA, cashSourceA, 100_000L, "IN", "MANUAL", "RENT", true, now, null, null, null, "Host A", null, null, null);

        // Customer -> 403
        mvc.perform(get("/api/v1/cash-ledger").cookie(customerCookie))
                .andExpect(status().isForbidden());

        // Host B accesses Host A's entry -> 403 + security_audit_logs
        mvc.perform(get("/api/v1/cash-ledger/{id}", entryA).cookie(hostBCookie))
                .andExpect(status().isForbidden());

        Integer auditCount = jdbc.queryForObject("SELECT count(*) FROM security_audit_logs WHERE resource_id = ?", Integer.class, entryA);
        assertEquals(1, auditCount);
    }

    @Test
    void uc56_performance_10000EntriesUnder500ms() throws Exception {
        Instant base = LocalDate.now(clock.withZone(ZoneId.of("Asia/Ho_Chi_Minh"))).atTime(8, 0).atZone(ZoneId.of("Asia/Ho_Chi_Minh")).toInstant();
        List<Object[]> batch = new ArrayList<>(10_000);
        for (int i = 0; i < 10_000; i++) {
            batch.add(new Object[]{
                    UUID.randomUUID(), hostA, cashSourceA, 100_000L + i, (i % 2 == 0) ? "IN" : "OUT",
                    "MANUAL", true, Timestamp.from(base.plusSeconds(i)), Timestamp.from(base.plusSeconds(i)),
                    (i % 2 == 0) ? "RENT" : "OPERATING_EXPENSE", areaA, buildingA, roomA, "Entry " + i
            });
        }
        jdbc.batchUpdate("""
                INSERT INTO cash_entries(id, host_id, source_id, amount, direction, origin, affects_profit, occurred_at, recorded_at, category_code, area_id, building_id, room_id, note)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, batch);

        // Warm-up (also ensure H2 has the UC56 index on cash_entries for fair benchmark)
        jdbc.execute("CREATE INDEX IF NOT EXISTS ix_cash_entries_host_occurred_desc ON cash_entries(host_id, occurred_at DESC, id DESC)");
        mvc.perform(get("/api/v1/cash-ledger").cookie(hostACookie)).andExpect(status().isOk());

        long startNs = System.nanoTime();
        mvc.perform(get("/api/v1/cash-ledger").cookie(hostACookie).param("page", "0").param("size", "20"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(10_000));
        long elapsedMs = (System.nanoTime() - startNs) / 1_000_000;

        assertTrue(elapsedMs <= 500, "Expected <= 500ms for 10,000 entries, but took " + elapsedMs + "ms");
    }

    private UUID createAccount(String role) {
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO accounts(id, login_name, login_name_norm, password_hash, role, status, created_at) VALUES (?, ?, ?, 'unused', ?, 'ACTIVE', ?)",
                id, id.toString(), id.toString(), role, Timestamp.from(Instant.now()));
        return id;
    }

    private UUID createHost(UUID accountId, String businessName) {
        UUID id = UUID.randomUUID();
        String phone = String.format("+849%08d", Math.floorMod(accountId.hashCode(), 100_000_000));
        jdbc.update("INSERT INTO hosts(id, account_id, business_name, business_phone, business_email, auto_draft_enabled) VALUES (?, ?, ?, ?, ?, false)",
                id, accountId, businessName, phone, accountId + "@example.com");
        return id;
    }

    private void createCustomer(UUID accountId, UUID hostId) {
        jdbc.update("INSERT INTO customers(id, full_name, host_id, account_id) VALUES (?, 'Khách thuê', ?, ?)",
                UUID.randomUUID(), hostId, accountId);
    }

    private Cookie sessionCookie(UUID accountId) {
        return new Cookie("crm_access", sessions.create(accountId).accessToken());
    }

    private UUID createSource(UUID hostId, String name, String type) {
        UUID id = UUID.randomUUID();
        if ("CASH".equals(type)) {
            jdbc.update("INSERT INTO funding_sources(id, host_id, name, name_key, type, active, version) VALUES (?, ?, ?, ?, 'CASH', true, 0)",
                    id, hostId, name, name.toLowerCase());
        } else {
            jdbc.update("""
                    INSERT INTO funding_sources(id, host_id, name, name_key, type, bank_code, account_number, account_holder, active, version)
                    VALUES (?, ?, ?, ?, 'BANK', 'VCB', '0012345678', 'Chủ trọ', true, 0)
                    """, id, hostId, name, name.toLowerCase());
        }
        return id;
    }

    private UUID insertEntry(UUID hostId, UUID sourceId, long amount, String direction, String origin, String categoryCode,
                             boolean affectsProfit, Instant occurredAt, UUID areaId, UUID buildingId, UUID roomId,
                             String note, UUID transferId, UUID adjustsId, String correctionKind) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO cash_entries(id, host_id, source_id, amount, direction, origin, affects_profit,
                    occurred_at, recorded_at, category_code, area_id, building_id, room_id, note,
                    transfer_id, adjusts_id, correction_kind, confirmed_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, id, hostId, sourceId, amount, direction, origin, affectsProfit,
                Timestamp.from(occurredAt), Timestamp.from(occurredAt), categoryCode,
                areaId, buildingId, roomId, note, transferId, adjustsId, correctionKind, Timestamp.from(occurredAt));
        return id;
    }
}
