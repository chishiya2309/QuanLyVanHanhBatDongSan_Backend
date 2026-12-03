package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.auth;

import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.ObjectMapper;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.DashboardMessages;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.HostRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.HostAccountCreator;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicInteger;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasItem;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Import(AuthTestConfiguration.class)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class DashboardControllerIntegrationTest {

    private static final String PASSWORD = "dashboard-password-123";
    private static final AtomicInteger HOST_NUMBER = new AtomicInteger(ThreadLocalRandom.current().nextInt(100000));

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired ObjectMapper json;
    @Autowired MutableClock clock;
    @Autowired HostAccountCreator creator;
    @Autowired HostRepository hosts;
    @Autowired PasswordEncoder passwords;
    @Autowired PlatformTransactionManager transactions;

    @BeforeEach
    void resetClock() {
        clock.reset();
        jdbc.execute("ALTER TABLE invoices ADD COLUMN IF NOT EXISTS due_date DATE");
        jdbc.execute("ALTER TABLE invoices ADD COLUMN IF NOT EXISTS issued_snapshot TEXT");
    }

    @Test
    void enforcesAuthAndHostRole() throws Exception {
        mvc.perform(get("/api/v1/dashboard/summary"))
                .andExpect(status().isUnauthorized());

        mvc.perform(get("/api/v1/dashboard/summary").with(user("customer").roles("CUSTOMER")))
                .andExpect(status().isForbidden());
    }

    @Test
    void returnsEmptyDashboardForNewHostWithNoStoreHeader() throws Exception {
        Owner owner = host();

        mvc.perform(get("/api/v1/dashboard/summary").cookie(owner.cookie()))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", containsString("no-store")))
                .andExpect(jsonPath("$.data.roomStatusBlock.status").value("OK"))
                .andExpect(jsonPath("$.data.roomStatusBlock.empty").value(true))
                .andExpect(jsonPath("$.data.roomStatusBlock.data.totalActiveRooms").value(0))
                .andExpect(jsonPath("$.data.debtBlock.status").value("OK"))
                .andExpect(jsonPath("$.data.debtBlock.empty").value(true))
                .andExpect(jsonPath("$.data.debtBlock.data.unpaidInvoiceCount").value(0))
                .andExpect(jsonPath("$.data.financeBlock.status").value("OK"))
                .andExpect(jsonPath("$.data.financeBlock.empty").value(true))
                .andExpect(jsonPath("$.data.financeBlock.data.profit").value(0));

        mvc.perform(get("/api/v1/dashboard/charts").cookie(owner.cookie()))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", containsString("no-store")))
                .andExpect(jsonPath("$.data.granularity").value("DAILY"))
                .andExpect(jsonPath("$.data.financeChartBlock.status").value("OK"))
                .andExpect(jsonPath("$.data.occupancyChartBlock.status").value("OK"));
    }

    @Test
    void validatesFilterErrorsAndReturnsFilterOptionsWithInactiveLabel() throws Exception {
        Owner owner = host();
        Owner other = host();

        UUID activeArea = UUID.randomUUID();
        UUID inactiveArea = UUID.randomUUID();
        UUID activeBuilding = UUID.randomUUID();
        UUID inactiveBuilding = UUID.randomUUID();
        UUID inactiveFloor = UUID.randomUUID();
        UUID foreignArea = UUID.randomUUID();

        jdbc.update("insert into areas(id,host_id,name,active,created_at,updated_at) values (?,?,?,true,current_timestamp,current_timestamp)",
                activeArea, owner.id(), "Khu Hoạt Động");
        jdbc.update("insert into areas(id,host_id,name,active,created_at,updated_at) values (?,?,?,false,current_timestamp,current_timestamp)",
                inactiveArea, owner.id(), "Khu Ngừng Hoạt Động");
        jdbc.update("insert into areas(id,host_id,name,active,created_at,updated_at) values (?,?,?,true,current_timestamp,current_timestamp)",
                foreignArea, other.id(), "Khu Host Khác");

        jdbc.update("insert into buildings(id,area_id,name,active,created_at,updated_at) values (?,?,?,true,current_timestamp,current_timestamp)",
                activeBuilding, activeArea, "Tòa A1");
        jdbc.update("insert into buildings(id,area_id,name,active,created_at,updated_at) values (?,?,?,false,current_timestamp,current_timestamp)",
                inactiveBuilding, inactiveArea, "Tòa Ngừng");
        jdbc.update("insert into floors(id,building_id,name,level,created_at,updated_at) values (?,?,'F1',1,current_timestamp,current_timestamp)",
                inactiveFloor, inactiveBuilding);
        jdbc.update("""
                insert into rooms(id,floor_id,code,name,area,default_rent,default_deposit,maintenance,created_at,updated_at)
                values (?,?,'R1','Room 1',20,1000,0,false,current_timestamp,current_timestamp)
                """, UUID.randomUUID(), inactiveFloor);

        // Filter options include inactive area/building with historical rooms and label "Đã ngừng hoạt động"
        mvc.perform(get("/api/v1/dashboard/filter-options").cookie(owner.cookie()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.areas[*].name", hasItem("Khu Hoạt Động")))
                .andExpect(jsonPath("$.data.areas[*].name", hasItem("Khu Ngừng Hoạt Động")))
                .andExpect(jsonPath("$.data.areas[*].statusLabel", hasItem(DashboardMessages.INACTIVE_LABEL)))
                .andExpect(jsonPath("$.data.buildings[*].name", hasItem("Tòa Ngừng")));

        // Filter buildings by areaId
        mvc.perform(get("/api/v1/dashboard/filter-options").param("areaId", activeArea.toString()).cookie(owner.cookie()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.buildings.length()").value(1))
                .andExpect(jsonPath("$.data.buildings[0].name").value("Tòa A1"));

        // Foreign area -> 404 (11j)
        mvc.perform(get("/api/v1/dashboard/summary").param("areaId", foreignArea.toString()).cookie(owner.cookie()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value(DashboardMessages.INVALID_SCOPE));

        // Building not in selected area -> 400 (11k)
        mvc.perform(get("/api/v1/dashboard/summary")
                        .param("areaId", activeArea.toString())
                        .param("buildingId", inactiveBuilding.toString())
                        .cookie(owner.cookie()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(DashboardMessages.BUILDING_NOT_IN_AREA));

        // Invalid date order -> 400 (11g)
        mvc.perform(get("/api/v1/dashboard/summary")
                        .param("fromDate", "2026-10-20")
                        .param("toDate", "2026-10-10")
                        .cookie(owner.cookie()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(DashboardMessages.INVALID_DATE_ORDER));
    }

    @Test
    void aggregatesFinanceProfitAndNonProfitCorrectly() throws Exception {
        Owner owner = host();
        UUID sourceId = UUID.randomUUID();
        jdbc.update("""
                insert into funding_sources(id,host_id,name,name_key,type,active,version,policy_version,history_locked)
                values (?,?,'Quỹ tiền mặt','quỹ tiền mặt','CASH',true,0,0,false)
                """, sourceId, owner.id());

        Instant occurred = clock.instant().minusSeconds(3600);
        // Profit IN = 5,000,000
        jdbc.update("""
                insert into cash_entries(id,host_id,source_id,amount,direction,origin,affects_profit,occurred_at,recorded_at,confirmed_at)
                values (?,?,?,5000000,'IN','MANUAL',true,?,?,?)
                """, UUID.randomUUID(), owner.id(), sourceId, Timestamp.from(occurred), Timestamp.from(occurred), Timestamp.from(occurred));
        // Profit OUT = 1,500,000
        jdbc.update("""
                insert into cash_entries(id,host_id,source_id,amount,direction,origin,affects_profit,occurred_at,recorded_at,confirmed_at)
                values (?,?,?,1500000,'OUT','MANUAL',true,?,?,?)
                """, UUID.randomUUID(), owner.id(), sourceId, Timestamp.from(occurred), Timestamp.from(occurred), Timestamp.from(occurred));
        // Non-profit Deposit IN = 2,000,000
        jdbc.update("""
                insert into cash_entries(id,host_id,source_id,amount,direction,origin,affects_profit,occurred_at,recorded_at,confirmed_at)
                values (?,?,?,2000000,'IN','DEPOSIT_RECEIPT',false,?,?,?)
                """, UUID.randomUUID(), owner.id(), sourceId, Timestamp.from(occurred), Timestamp.from(occurred), Timestamp.from(occurred));

        LocalDate today = LocalDate.ofInstant(clock.instant(), java.time.ZoneId.of("Asia/Ho_Chi_Minh"));
        mvc.perform(get("/api/v1/dashboard/summary")
                        .param("fromDate", today.withDayOfMonth(1).toString())
                        .param("toDate", today.toString())
                        .param("refresh", "true")
                        .cookie(owner.cookie()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.financeBlock.status").value("OK"))
                .andExpect(jsonPath("$.data.financeBlock.data.actualIncome").value(7000000))
                .andExpect(jsonPath("$.data.financeBlock.data.actualExpense").value(1500000))
                .andExpect(jsonPath("$.data.financeBlock.data.profitIncome").value(5000000))
                .andExpect(jsonPath("$.data.financeBlock.data.profitExpense").value(1500000))
                .andExpect(jsonPath("$.data.financeBlock.data.profit").value(3500000))
                .andExpect(jsonPath("$.data.financeBlock.data.nonProfitIncome").value(2000000));
    }

    private Owner host() throws Exception {
        String login = UUID.randomUUID() + "@example.test";
        var created = new TransactionTemplate(transactions).execute(status ->
                creator.create(login, "Dashboard Host", "+849001" + String.format("%05d", HOST_NUMBER.incrementAndGet() % 100_000),
                        passwords.encode(PASSWORD)));
        UUID hostId = hosts.findByAccountId(created.getId()).orElseThrow().getId();
        var result = mvc.perform(CsrfTestClient.protect(mvc, post("/api/v1/auth/login"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("loginName", login, "password", PASSWORD))))
                .andExpect(status().isOk())
                .andReturn();
        return new Owner(hostId, AuthApiTest.cookie(result, "crm_access"));
    }

    record Owner(UUID id, Cookie cookie) {}
}
