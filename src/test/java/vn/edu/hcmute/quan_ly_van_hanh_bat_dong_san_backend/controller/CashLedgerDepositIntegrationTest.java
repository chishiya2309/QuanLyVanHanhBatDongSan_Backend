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
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.AbstractMockHttpServletRequestBuilder;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.auth.AuthTestConfiguration;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.SessionService;

import java.sql.Date;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Import(AuthTestConfiguration.class)
class CashLedgerDepositIntegrationTest {

    @Autowired private MockMvc mvc;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private SessionService sessions;
    @Autowired private ObjectMapper json;
    @Autowired private Clock clock;

    private Cookie hostCookie;
    private UUID hostId;
    private UUID customerId;
    private UUID cashSourceId;
    private UUID bankSourceId;
    private UUID roomId;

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
        jdbc.execute("""
                CREATE TABLE IF NOT EXISTS cash_categories (
                    code VARCHAR(40) PRIMARY KEY,
                    name VARCHAR(100) NOT NULL,
                    direction VARCHAR(10) NOT NULL,
                    default_affects_profit BOOLEAN NOT NULL,
                    active BOOLEAN NOT NULL DEFAULT TRUE
                )
                """);
        jdbc.execute("ALTER TABLE cash_categories ADD COLUMN IF NOT EXISTS default_affects_profit BOOLEAN NOT NULL DEFAULT FALSE");
        jdbc.execute("ALTER TABLE cash_categories ADD COLUMN IF NOT EXISTS active BOOLEAN NOT NULL DEFAULT TRUE");
        jdbc.execute("ALTER TABLE cash_categories ADD COLUMN IF NOT EXISTS affects_profit BOOLEAN NOT NULL DEFAULT FALSE");
        jdbc.execute("ALTER TABLE cash_categories ALTER COLUMN affects_profit SET DEFAULT FALSE");
        for (String table : List.of("cash_confirmation_requests", "cash_entry_attachments", "cash_entries", "payments",
                "termination_records", "room_tenancies", "rental_contracts", "deposit_contracts", "contracts",
                "funding_sources", "rooms", "floors", "buildings", "areas", "auth_sessions", "customers", "hosts", "accounts")) {
            jdbc.update("DELETE FROM " + table);
        }
        jdbc.update("DELETE FROM cash_categories WHERE code IN ('DEPOSIT_RECEIPT', 'DEPOSIT_REFUND')");
        jdbc.update("INSERT INTO cash_categories (code, name, direction, default_affects_profit, active) VALUES ('DEPOSIT_RECEIPT', 'Nhận cọc', 'IN', false, true)");
        jdbc.update("INSERT INTO cash_categories (code, name, direction, default_affects_profit, active) VALUES ('DEPOSIT_REFUND', 'Hoàn cọc', 'OUT', false, true)");

        UUID accId = UUID.randomUUID();
        Timestamp ts = Timestamp.from(Instant.now());
        jdbc.update("INSERT INTO accounts(id, login_name, login_name_norm, password_hash, role, status, created_at) VALUES (?, ?, ?, 'unused', 'HOST', 'ACTIVE', ?)",
                accId, accId.toString(), accId.toString(), ts);
        hostId = UUID.randomUUID();
        jdbc.update("INSERT INTO hosts(id, account_id, business_name, business_phone, business_email, auto_draft_enabled) VALUES (?, ?, 'Host UC59', '+84901234567', ?, false)",
                hostId, accId, accId + "@example.com");
        hostCookie = new Cookie("crm_access", sessions.create(accId).accessToken());

        UUID custAcc = UUID.randomUUID();
        jdbc.update("INSERT INTO accounts(id, login_name, login_name_norm, password_hash, role, status, created_at) VALUES (?, ?, ?, 'unused', 'CUSTOMER', 'ACTIVE', ?)",
                custAcc, custAcc.toString(), custAcc.toString(), ts);
        customerId = UUID.randomUUID();
        jdbc.update("INSERT INTO customers(id, full_name, host_id, account_id) VALUES (?, 'Nguyễn Văn A', ?, ?)",
                customerId, hostId, custAcc);

        cashSourceId = UUID.randomUUID();
        jdbc.update("INSERT INTO funding_sources(id, host_id, name, name_key, type, active, version) VALUES (?, ?, 'Quỹ tiền mặt', 'quy tien mat', 'CASH', true, 0)",
                cashSourceId, hostId);
        bankSourceId = UUID.randomUUID();
        jdbc.update("INSERT INTO funding_sources(id, host_id, name, name_key, type, bank_code, account_number, account_holder, active, version) VALUES (?, ?, 'Vietcombank', 'vietcombank', 'BANK', 'VCB', '0012345678', 'Chủ trọ', true, 0)",
                bankSourceId, hostId);

        UUID areaId = UUID.randomUUID();
        jdbc.update("INSERT INTO areas(id, host_id, name, active, created_at, updated_at) VALUES (?, ?, 'Khu A', true, ?, ?)", areaId, hostId, ts, ts);
        UUID buildingId = UUID.randomUUID();
        jdbc.update("INSERT INTO buildings(id, area_id, name, active, created_at, updated_at) VALUES (?, ?, 'Tòa A1', true, ?, ?)", buildingId, areaId, ts, ts);
        UUID floorId = UUID.randomUUID();
        jdbc.update("INSERT INTO floors(id, building_id, name, level, created_at, updated_at) VALUES (?, ?, 'Tầng 1', 1, ?, ?)", floorId, buildingId, ts, ts);
        roomId = UUID.randomUUID();
        jdbc.update("INSERT INTO rooms(id, floor_id, code, name, area, default_rent, default_deposit, maintenance, created_at, updated_at) VALUES (?, ?, 'P101', 'Phòng 101', 25.0, 3000000, 3000000, false, ?, ?)",
                roomId, floorId, ts, ts);
    }

    private <B extends AbstractMockHttpServletRequestBuilder<B>> B protect(B request) throws Exception {
        var result = mvc.perform(get("/api/v1/auth/csrf")).andExpect(status().isOk()).andReturn();
        var data = json.readTree(result.getResponse().getContentAsString()).path("data");
        Cookie csrfCookie = result.getResponse().getCookie("crm_csrf");
        assertNotNull(csrfCookie);
        return request.cookie(csrfCookie)
                .header(data.path("headerName").asText(), data.path("token").asText());
    }

    @Test
    void uc59_depositReceiptMultiInstallment_convertNoDuplicate_andRefundSettlement_workEndToEnd() throws Exception {
        Instant occurred = clock.instant().minusSeconds(120);
        UUID depositId = UUID.randomUUID();
        Timestamp ts = Timestamp.from(Instant.now());
        jdbc.update("INSERT INTO contracts(id, host_id, customer_id, contract_number, contract_type, created_at, updated_at) VALUES (?, ?, ?, 'HDC-20261128-0001', 'DEPOSIT', ?, ?)",
                depositId, hostId, customerId, ts, ts);
        jdbc.update("INSERT INTO deposit_contracts(id, room_id, amount_required, reserved_from, move_in_date, status) VALUES (?, ?, 3000000, ?, ?, 'RESERVED')",
                depositId, roomId, Date.valueOf(LocalDate.now()), Date.valueOf(LocalDate.now().plusDays(5)));

        // 1. Đợt 1 thu cọc 1,000,000 tiền mặt
        String body1 = """
                {"sourceId":"%s","amount":1000000,"method":"CASH","occurredAt":"%s","note":"Cọc giữ phòng"}
                """.formatted(cashSourceId, occurred);
        var res1 = mvc.perform(protect(post("/api/v1/cash-ledger/deposits/{id}/receipts", depositId)
                        .cookie(hostCookie)
                        .header("Idempotency-Key", "uc59-dep-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body1)))
                .andExpect(status().isOk())
                .andReturn();
        String entryId1 = json.readTree(res1.getResponse().getContentAsString()).path("data").path("entryId").asText();

        // 4b. Gửi lại cùng Idempotency-Key -> trả về đúng entryId1, không tạo mới
        mvc.perform(protect(post("/api/v1/cash-ledger/deposits/{id}/receipts", depositId)
                        .cookie(hostCookie)
                        .header("Idempotency-Key", "uc59-dep-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body1)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.entryId").value(entryId1));

        // 2a. Đợt 2 thu cọc 2,000,000 chuyển khoản
        String body2 = """
                {"sourceId":"%s","amount":2000000,"method":"BANK_TRANSFER","occurredAt":"%s","note":"Đủ cọc"}
                """.formatted(bankSourceId, occurred.plusSeconds(10));
        mvc.perform(protect(post("/api/v1/cash-ledger/deposits/{id}/receipts", depositId)
                        .cookie(hostCookie)
                        .header("Idempotency-Key", "uc59-dep-2")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body2)))
                .andExpect(status().isOk());

        // E1a. Đợt 3 vượt hạn mức -> 409 Conflict
        String bodyOver = """
                {"sourceId":"%s","amount":100000,"method":"CASH","occurredAt":"%s"}
                """.formatted(cashSourceId, occurred.plusSeconds(20));
        mvc.perform(protect(post("/api/v1/cash-ledger/deposits/{id}/receipts", depositId)
                        .cookie(hostCookie)
                        .header("Idempotency-Key", "uc59-dep-over")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(bodyOver)))
                .andExpect(status().isConflict());

        // Kiểm tra UC56: Tổng thu = 3,000,000 nhưng estimatedProfit = 0 (không tính vào lợi nhuận)
        var ledgerRes = mvc.perform(get("/api/v1/cash-ledger").cookie(hostCookie))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode summary = json.readTree(ledgerRes.getResponse().getContentAsString()).path("data").path("summary");
        assertEquals(3_000_000L, summary.path("totalIncome").asLong());
        assertEquals(0L, summary.path("estimatedProfit").asLong());

        // 1a. Thanh lý hợp đồng & hoàn cọc 2,500,000 (khấu trừ 500,000)
        UUID rentalId = UUID.randomUUID();
        jdbc.update("INSERT INTO contracts(id, host_id, customer_id, contract_number, contract_type, created_at, updated_at) VALUES (?, ?, ?, 'HDT-20261128-0001', 'RENTAL', ?, ?)",
                rentalId, hostId, customerId, ts, ts);
        jdbc.update("INSERT INTO rental_contracts(id, start_date, end_date, deposit_required, cycle_months, billing_anchor, status, deposit_id) VALUES (?, ?, ?, 3000000, 1, 1, 'TERMINATED', ?)",
                rentalId, Date.valueOf(LocalDate.now().minusMonths(1)), Date.valueOf(LocalDate.now().plusMonths(11)), depositId);
        jdbc.update("INSERT INTO room_tenancies(id, rental_contract_id, room_id, from_date, to_date, rent, created_at, updated_at) VALUES (?, ?, ?, ?, ?, 3000000, ?, ?)",
                UUID.randomUUID(), rentalId, roomId, Date.valueOf(LocalDate.now().minusMonths(1)), Date.valueOf(LocalDate.now()), ts, ts);
        UUID settlementId = UUID.randomUUID();
        jdbc.update("INSERT INTO termination_records(id, rental_contract_id, ended_at, deposit_held, debt_remaining, deduction_amount, refund_due, reason, status, recorded_at) VALUES (?, ?, ?, 3000000, 0, 500000, 2500000, 'Hết hạn', 'CONFIRMED', ?)",
                settlementId, rentalId, Date.valueOf(LocalDate.now()), ts);

        String refundBody = """
                {"sourceId":"%s","amount":2500000,"method":"BANK_TRANSFER","occurredAt":"%s","note":"Hoàn cọc thanh lý"}
                """.formatted(bankSourceId, occurred.plusSeconds(30));
        mvc.perform(protect(post("/api/v1/cash-ledger/settlements/{id}/refunds", settlementId)
                        .cookie(hostCookie)
                        .header("Idempotency-Key", "uc59-ref-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(refundBody)))
                .andExpect(status().isOk());

        String settlementStatus = jdbc.queryForObject("SELECT status FROM termination_records WHERE id = ?", String.class, settlementId);
        assertEquals("SETTLED", settlementStatus);
    }

    @Test
    void uc59_cancelledDepositRefund_and_directRentalDeposit_workEndToEnd() throws Exception {
        Instant occurred = clock.instant().minusSeconds(60);
        Timestamp ts = Timestamp.from(Instant.now());

        // 3a. Hủy hợp đồng đặt cọc và hoàn 1 phần
        UUID depositId = UUID.randomUUID();
        jdbc.update("INSERT INTO contracts(id, host_id, customer_id, contract_number, contract_type, created_at, updated_at) VALUES (?, ?, ?, 'HDC-20261128-0002', 'DEPOSIT', ?, ?)",
                depositId, hostId, customerId, ts, ts);
        jdbc.update("INSERT INTO deposit_contracts(id, room_id, amount_required, reserved_from, move_in_date, status) VALUES (?, ?, 2000000, ?, ?, 'RESERVED')",
                depositId, roomId, Date.valueOf(LocalDate.now()), Date.valueOf(LocalDate.now().plusDays(3)));

        mvc.perform(protect(post("/api/v1/cash-ledger/deposits/{id}/receipts", depositId)
                        .cookie(hostCookie)
                        .header("Idempotency-Key", "uc59-c-rec")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"sourceId":"%s","amount":2000000,"method":"CASH","occurredAt":"%s"}
                                """.formatted(cashSourceId, occurred))))
                .andExpect(status().isOk());

        jdbc.update("UPDATE deposit_contracts SET status = 'CANCELLED' WHERE id = ?", depositId);

        mvc.perform(protect(post("/api/v1/cash-ledger/deposits/{id}/refunds", depositId)
                        .cookie(hostCookie)
                        .header("Idempotency-Key", "uc59-c-ref")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"sourceId":"%s","amount":1500000,"method":"CASH","occurredAt":"%s","note":"Hoàn thỏa thuận"}
                                """.formatted(cashSourceId, occurred.plusSeconds(10)))))
                .andExpect(status().isOk());

        // Nhận cọc trực tiếp cho hợp đồng thuê
        UUID rentalId = UUID.randomUUID();
        jdbc.update("INSERT INTO contracts(id, host_id, customer_id, contract_number, contract_type, created_at, updated_at) VALUES (?, ?, ?, 'HDT-20261128-0002', 'RENTAL', ?, ?)",
                rentalId, hostId, customerId, ts, ts);
        jdbc.update("INSERT INTO rental_contracts(id, start_date, end_date, deposit_required, cycle_months, billing_anchor, status) VALUES (?, ?, ?, 4000000, 1, 1, 'ACTIVE')",
                rentalId, Date.valueOf(LocalDate.now()), Date.valueOf(LocalDate.now().plusMonths(6)));
        jdbc.update("INSERT INTO room_tenancies(id, rental_contract_id, room_id, from_date, to_date, rent, created_at, updated_at) VALUES (?, ?, ?, ?, ?, 4000000, ?, ?)",
                UUID.randomUUID(), rentalId, roomId, Date.valueOf(LocalDate.now()), Date.valueOf(LocalDate.now().plusMonths(6)), ts, ts);

        mvc.perform(protect(post("/api/v1/cash-ledger/rental-contracts/{id}/receipts", rentalId)
                        .cookie(hostCookie)
                        .header("Idempotency-Key", "uc59-r-rec")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"sourceId":"%s","amount":4000000,"method":"BANK_TRANSFER","occurredAt":"%s"}
                                """.formatted(bankSourceId, occurred.plusSeconds(20)))))
                .andExpect(status().isOk());

        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM cash_entries WHERE rental_contract_id = ?", Integer.class, rentalId);
        assertEquals(1, count);
    }
}
