package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller;

import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.AbstractMockHttpServletRequestBuilder;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.auth.AuthTestConfiguration;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.SessionService;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Import(AuthTestConfiguration.class)
class ManualCashControllerIntegrationTest {

    @Autowired private MockMvc mvc;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private SessionService sessions;
    @Autowired private ObjectMapper json;
    @Autowired private java.time.Clock clock;

    private UUID hostA;
    private UUID hostB;
    private Cookie hostACookie;
    private Cookie hostBCookie;
    private UUID cashSourceA;
    private UUID buildingA;
    private UUID roomA;

    @BeforeEach
    void setUp() {
        jdbc.execute("""
                CREATE TABLE IF NOT EXISTS cash_confirmation_requests (
                    host_id UUID NOT NULL,
                    operation VARCHAR(30) NOT NULL,
                    request_key VARCHAR(128) NOT NULL,
                    request_body JSONB NOT NULL,
                    entry_id UUID,
                    PRIMARY KEY (host_id, operation, request_key)
                )
                """);
        for (String table : List.of("cash_confirmation_requests", "cash_attachment_staging",
                "cash_entry_attachments", "cash_entries", "payments",
                "termination_records", "room_tenancies", "rental_contracts", "deposit_contracts", "contracts",
                "funding_sources", "rooms", "floors", "buildings", "areas", "auth_sessions", "customers", "hosts", "accounts")) {
            jdbc.update("DELETE FROM " + table);
        }
        jdbc.execute("""
                CREATE TABLE IF NOT EXISTS cash_categories (
                    code VARCHAR(40) PRIMARY KEY,
                    name VARCHAR(100) NOT NULL,
                    direction VARCHAR(10) NOT NULL,
                    default_affects_profit BOOLEAN NOT NULL DEFAULT TRUE,
                    affects_profit BOOLEAN NOT NULL DEFAULT TRUE,
                    active BOOLEAN NOT NULL DEFAULT TRUE
                )
                """);
        jdbc.execute("ALTER TABLE cash_categories ADD COLUMN IF NOT EXISTS default_affects_profit BOOLEAN NOT NULL DEFAULT TRUE");
        jdbc.execute("ALTER TABLE cash_categories ADD COLUMN IF NOT EXISTS affects_profit BOOLEAN NOT NULL DEFAULT TRUE");
        jdbc.execute("ALTER TABLE cash_categories ADD COLUMN IF NOT EXISTS active BOOLEAN NOT NULL DEFAULT TRUE");
        jdbc.update("MERGE INTO cash_categories (code, name, direction, default_affects_profit, affects_profit, active) KEY(code) VALUES ('REPAIR', 'Chi sửa chữa', 'OUT', true, true, true)");
        jdbc.update("MERGE INTO cash_categories (code, name, direction, default_affects_profit, affects_profit, active) KEY(code) VALUES ('VIOLATION_FEE', 'Thu phạt vi phạm', 'IN', true, true, true)");
        jdbc.update("MERGE INTO cash_categories (code, name, direction, default_affects_profit, affects_profit, active) KEY(code) VALUES ('OPERATING_EXPENSE', 'Chi vận hành', 'OUT', true, true, true)");

        UUID accA = createAccount("HOST");
        hostA = createHost(accA, "Nhà trọ An Bình");
        hostACookie = sessionCookie(accA);

        UUID accB = createAccount("HOST");
        hostB = createHost(accB, "Nhà trọ Bình Minh");
        hostBCookie = sessionCookie(accB);

        cashSourceA = createSource(hostA, "Quỹ tiền mặt quản lý", "CASH", true);
        UUID areaA = createArea(hostA, "Khu A");
        buildingA = createBuilding(areaA, "Tòa A1");
        UUID floorA = createFloor(buildingA, 1);
        roomA = createRoom(floorA, "P101");

        // Seed initial 1,000,000 VND cash balance for Host A
        Instant now = clock.instant().minusSeconds(3600);
        jdbc.update("""
                INSERT INTO cash_entries(id, host_id, source_id, direction, origin, affects_profit, amount,
                    occurred_at, recorded_at, confirmed_at, category_code, method, note)
                VALUES (?, ?, ?, 'IN', 'MANUAL', true, 1000000, ?, ?, ?, 'VIOLATION_FEE', 'CASH', 'Nạp quỹ ban đầu')
                """, UUID.randomUUID(), hostA, cashSourceA,
                java.sql.Timestamp.from(now), java.sql.Timestamp.from(now), java.sql.Timestamp.from(now));
    }

    @Test
    void fullManualExpenseFlow_withStagedAttachmentAndIdempotency() throws Exception {
        // Step 2: Init form
        String initBody = mvc.perform(get("/api/v1/cash-ledger/manual/init").cookie(hostACookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.idempotencyKey").isNotEmpty())
                .andExpect(jsonPath("$.data.fundingSources[0].availableBalance").value(1000000))
                .andReturn().getResponse().getContentAsString();
        String idempotencyKey = json.readTree(initBody).path("data").path("idempotencyKey").asText();

        // Step 5-6: Stage valid JPEG attachment
        byte[] jpegBytes = new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0x01, 0x02};
        MockMultipartFile file = new MockMultipartFile("files", "hoa-don.jpg", "image/jpeg", jpegBytes);
        String stageBody = mvc.perform(protect(
                        multipart("/api/v1/cash-ledger/manual/attachments").file(file))
                        .cookie(hostACookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].tempId").isNotEmpty())
                .andReturn().getResponse().getContentAsString();
        String tempId = json.readTree(stageBody).path("data").get(0).path("tempId").asText();

        // Host B cannot preview Host A's staged attachment
        mvc.perform(get("/api/v1/cash-ledger/manual/attachments/" + tempId + "/preview").cookie(hostBCookie))
                .andExpect(status().isNotFound());

        // Step 7-9: Submit manual expense
        String payload = """
                {
                  "sourceId": "%s",
                  "amount": 350000,
                  "method": "CASH",
                  "occurredAt": "%s",
                  "category": "REPAIR",
                  "direction": "OUT",
                  "buildingId": "%s",
                  "roomId": "%s",
                  "note": "Thay thế vòi sen và sửa khóa cửa phòng",
                  "attachmentIds": ["%s"],
                  "confirmOverdraft": false
                }
                """.formatted(cashSourceA, clock.instant().minusSeconds(60), buildingA, roomA, tempId);

        String createBody = mvc.perform(protect(post("/api/v1/cash-ledger/manual"))
                        .header("Idempotency-Key", idempotencyKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload)
                        .cookie(hostACookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.direction").value("OUT"))
                .andExpect(jsonPath("$.data.amount").value(350000))
                .andExpect(jsonPath("$.data.resultingSourceBalance").value(650000))
                .andExpect(jsonPath("$.data.attachmentCount").value(1))
                .andReturn().getResponse().getContentAsString();
        String entryId = json.readTree(createBody).path("data").path("entryId").asText();

        // E5a: Double click with same Idempotency-Key returns same entryId without duplicate entry
        String duplicateBody = mvc.perform(protect(post("/api/v1/cash-ledger/manual"))
                        .header("Idempotency-Key", idempotencyKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload)
                        .cookie(hostACookie))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertEquals(entryId, json.readTree(duplicateBody).path("data").path("entryId").asText());

        Integer stagingCount = jdbc.queryForObject("SELECT COUNT(*) FROM cash_attachment_staging", Integer.class);
        assertEquals(0, stagingCount);
    }

    @Test
    void overdraftFlow_7a_requiresConfirmationThenAllowsNegativeBalance() throws Exception {
        String key = UUID.randomUUID().toString();
        String basePayload = """
                {
                  "sourceId": "%s",
                  "amount": 1500000,
                  "method": "CASH",
                  "occurredAt": "%s",
                  "category": "OPERATING_EXPENSE",
                  "direction": "OUT",
                  "note": "Chi vượt số dư",
                  "confirmOverdraft": %s
                }
                """;

        mvc.perform(protect(post("/api/v1/cash-ledger/manual"))
                        .header("Idempotency-Key", key)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(basePayload.formatted(cashSourceA, clock.instant().minusSeconds(60), "false"))
                        .cookie(hostACookie))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("OVERDRAFT_CONFIRMATION_REQUIRED"));

        mvc.perform(protect(post("/api/v1/cash-ledger/manual"))
                        .header("Idempotency-Key", key)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(basePayload.formatted(cashSourceA, clock.instant().minusSeconds(60), "true"))
                        .cookie(hostACookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.resultingSourceBalance").value(-500000));
    }

    @Test
    void discardStagedAttachment_5a_removesDatabaseRecord() throws Exception {
        byte[] pngBytes = new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0x00};
        MockMultipartFile file = new MockMultipartFile("files", "bien-nhan.png", "image/png", pngBytes);
        String stageBody = mvc.perform(protect(
                        multipart("/api/v1/cash-ledger/manual/attachments").file(file))
                        .cookie(hostACookie))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        JsonNode arr = json.readTree(stageBody).path("data");
        String tempId = arr.get(0).path("tempId").asText();

        mvc.perform(protect(delete("/api/v1/cash-ledger/manual/attachments/" + tempId))
                        .cookie(hostACookie))
                .andExpect(status().isOk());

        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM cash_attachment_staging", Integer.class);
        assertEquals(0, count);
    }

    private <B extends AbstractMockHttpServletRequestBuilder<B>> B protect(B request) throws Exception {
        var result = mvc.perform(get("/api/v1/auth/csrf")).andExpect(status().isOk()).andReturn();
        var data = json.readTree(result.getResponse().getContentAsString()).path("data");
        Cookie csrfCookie = result.getResponse().getCookie("crm_csrf");
        assertNotNull(csrfCookie);
        return request.cookie(csrfCookie)
                .header(data.path("headerName").asText(), data.path("token").asText());
    }

    private UUID createAccount(String role) {
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO accounts(id, login_name, login_name_norm, password_hash, role, status, created_at) VALUES (?, ?, ?, 'unused', ?, 'ACTIVE', ?)",
                id, id.toString(), id.toString(), role, java.sql.Timestamp.from(Instant.now()));
        return id;
    }

    private UUID createHost(UUID accountId, String businessName) {
        UUID id = UUID.randomUUID();
        String phone = String.format("+849%08d", Math.floorMod(accountId.hashCode(), 100_000_000));
        jdbc.update("INSERT INTO hosts(id, account_id, business_name, business_phone, business_email, auto_draft_enabled) VALUES (?, ?, ?, ?, ?, false)",
                id, accountId, businessName, phone, accountId + "@example.com");
        return id;
    }

    private Cookie sessionCookie(UUID accountId) {
        return new Cookie("crm_access", sessions.create(accountId).accessToken());
    }

    private UUID createSource(UUID hostId, String name, String type, boolean active) {
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO funding_sources(id, host_id, name, name_key, type, active, version) VALUES (?, ?, ?, ?, ?, ?, 0)",
                id, hostId, name, name.toLowerCase(), type, active);
        return id;
    }

    private UUID createArea(UUID hostId, String name) {
        UUID id = UUID.randomUUID();
        java.sql.Timestamp ts = java.sql.Timestamp.from(Instant.now());
        jdbc.update("INSERT INTO areas(id, host_id, name, active, created_at, updated_at) VALUES (?, ?, ?, true, ?, ?)", id, hostId, name, ts, ts);
        return id;
    }

    private UUID createBuilding(UUID areaId, String name) {
        UUID id = UUID.randomUUID();
        java.sql.Timestamp ts = java.sql.Timestamp.from(Instant.now());
        jdbc.update("INSERT INTO buildings(id, area_id, name, active, created_at, updated_at) VALUES (?, ?, ?, true, ?, ?)", id, areaId, name, ts, ts);
        return id;
    }

    private UUID createFloor(UUID buildingId, int number) {
        UUID id = UUID.randomUUID();
        java.sql.Timestamp ts = java.sql.Timestamp.from(Instant.now());
        jdbc.update("INSERT INTO floors(id, building_id, name, level, created_at, updated_at) VALUES (?, ?, ?, ?, ?, ?)", id, buildingId, "Tầng " + number, number, ts, ts);
        return id;
    }

    private UUID createRoom(UUID floorId, String code) {
        UUID id = UUID.randomUUID();
        java.sql.Timestamp ts = java.sql.Timestamp.from(Instant.now());
        jdbc.update("""
                INSERT INTO rooms(id, floor_id, code, name, area, default_rent, default_deposit, maintenance, created_at, updated_at)
                VALUES (?, ?, ?, ?, 25.0, 3000000, 3000000, false, ?, ?)
                """, id, floorId, code, "Phòng " + code, ts, ts);
        return id;
    }
}
