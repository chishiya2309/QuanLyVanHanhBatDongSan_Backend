package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.auth;

import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AccountRole;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.Account;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.Host;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.BrandInfo;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.*;

import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;

import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.doThrow;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.CustomerRoutes.RENTAL_PROFILE;

@SpringBootTest(properties = "uc23.api-tests=true")
@AutoConfigureMockMvc
@Import(AuthTestConfiguration.class)
class CustomerRentalProfileApiTest {
    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired AccountRepository accounts;
    @Autowired HostRepository hosts;
    @Autowired PasswordEncoder encoder;
    @Autowired MutableClock clock;
    @MockitoSpyBean CustomerRepository customers;
    @MockitoSpyBean CustomerLookupRepository lookup;

    UUID hostId;
    UUID customerId;
    Account customerAccount;
    Cookie access;
    LocalDate today;

    @BeforeEach
    void fixture() throws Exception {
        clock.reset();
        for (String table : List.of("room_tenancies", "rental_contracts", "contracts", "rooms", "floors",
                "buildings", "areas", "refresh_token_history", "auth_sessions", "customers", "hosts", "accounts")) {
            jdbc.update("delete from " + table);
        }
        today = LocalDate.ofInstant(clock.instant(), ZoneId.of("Asia/Ho_Chi_Minh"));
        hostId = host("owner");
        customerAccount = account("tenant", AccountRole.CUSTOMER);
        customerId = customer(hostId, customerAccount.getId());
        access = login("tenant");
    }

    @Test
    void returnsEveryCurrentRoomOnceAndKeepsBusinessDataReadOnly() throws Exception {
        UUID active = contract(customerId, hostId, "ACTIVE", today.minusDays(30));
        jdbc.update("update rental_contracts set end_date=? where id=?", today, active);
        UUID first = room(hostId, "A");
        UUID second = room(hostId, "B");
        stay(active, first, today, null);
        stay(active, second, today.minusDays(1), today.plusDays(1));
        stay(contract(customerId, hostId, "ACTIVE", today.minusDays(2)), first, today.minusDays(2), null);
        stay(active, room(hostId, "ENDED"), today.minusDays(3), today);
        stay(active, room(hostId, "FUTURE"), today.plusDays(1), null);
        stay(contract(customerId, hostId, "DRAFT", today), room(hostId, "DRAFT"), today, null);
        jdbc.update("""
                insert into contracts(id,host_id,customer_id,contract_number,contract_type,created_at,updated_at)
                values(?,?,?,'DEPOSIT-FIXTURE','DEPOSIT',current_timestamp,current_timestamp)
                """, UUID.randomUUID(), hostId, customerId);
        UUID otherHost = host("other");
        UUID otherCustomer = customer(otherHost, null);
        stay(contract(otherCustomer, otherHost, "ACTIVE", today), room(otherHost, "PRIVATE"), today, null);
        UUID sameHostCustomer = customer(hostId, null);
        stay(contract(sameHostCustomer, hostId, "ACTIVE", today), room(hostId, "NEIGHBOR"), today, null);

        var tables = List.of("accounts", "auth_sessions", "customers", "contracts", "rental_contracts", "rooms", "room_tenancies");
        var before = tables.stream().map(table -> jdbc.queryForList("select * from " + table + " order by id")).toList();
        request().andExpect(status().isOk()).andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.data.profile.fullName").value("Tenant"))
                .andExpect(jsonPath("$.data.profile.address").value(nullValue()))
                .andExpect(jsonPath("$.data.roomsStatus").value("LOADED"))
                .andExpect(jsonPath("$.data.rooms.length()").value(2))
                .andExpect(jsonPath("$.data.rooms[0].code").value("A"))
                .andExpect(jsonPath("$.data.rooms[0].floor").value("Floor 1"))
                .andExpect(jsonPath("$.data.rooms[0].buildingAddress").value("Building address"))
                .andExpect(jsonPath("$.data.rooms[1].code").value("B"));
        assertEquals(before, tables.stream().map(table -> jdbc.queryForList("select * from " + table + " order by id")).toList());
    }

    @Test
    void successfulReadWithoutRoomsIsEmpty() throws Exception {
        contract(customerId, hostId, "ACTIVE", today.plusDays(1));
        request().andExpect(status().isOk()).andExpect(jsonPath("$.data.profile.fullName").value("Tenant"))
                .andExpect(jsonPath("$.data.roomsStatus").value("EMPTY"))
                .andExpect(jsonPath("$.data.rooms").isArray())
                .andExpect(jsonPath("$.data.rooms.length()").value(0));
    }

    @Test
    void missingOrExpiredSessionIsUnauthorized() throws Exception {
        mvc.perform(get(RENTAL_PROFILE)).andExpect(status().isUnauthorized()).andExpect(jsonPath("$.data").doesNotExist());
        clock.advance(Duration.ofMinutes(16));
        request().andExpect(status().isUnauthorized()).andExpect(jsonPath("$.data").doesNotExist());
    }

    @Test
    void rejectsWrongRoleAndSuppliedScope() throws Exception {
        mvc.perform(get(RENTAL_PROFILE).cookie(login("owner"))).andExpect(status().isForbidden());
        mvc.perform(get(RENTAL_PROFILE).cookie(access).param("hostId", UUID.randomUUID().toString()))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.data").doesNotExist());
    }

    @Test
    void lockedAccountWithRevokedSessionIsForbidden() throws Exception {
        customerAccount.lock();
        accounts.saveAndFlush(customerAccount);
        jdbc.update("update auth_sessions set revoked_at=current_timestamp where account_id=?", customerAccount.getId());
        request().andExpect(status().isForbidden()).andExpect(jsonPath("$.data").doesNotExist());
    }

    @Test
    void crossHostRoomIsForbiddenEvenWithValidRooms() throws Exception {
        UUID active = contract(customerId, hostId, "ACTIVE", today);
        stay(active, room(hostId, "VALID"), today, null);
        stay(active, room(host("other"), "PRIVATE"), today, null);
        request().andExpect(status().isForbidden()).andExpect(jsonPath("$.data").doesNotExist());
    }

    @Test
    void crossHostContractIsForbidden() throws Exception {
        UUID active = contract(customerId, host("other"), "ACTIVE", today);
        stay(active, room(hostId, "VALID"), today, null);
        request().andExpect(status().isForbidden()).andExpect(jsonPath("$.data").doesNotExist());
    }

    @Test
    void missingCustomerLinkIsNotFound() throws Exception {
        jdbc.update("delete from customers where id=?", customerId);
        request().andExpect(status().isNotFound()).andExpect(jsonPath("$.data").doesNotExist())
                .andExpect(jsonPath("$.message").value("Không tìm thấy thông tin hồ sơ"));
    }

    @Test
    void failedProfileReadReturnsServerError() throws Exception {
        doThrow(new DataAccessResourceFailureException("fixture")).when(customers).findByAccountId(customerAccount.getId());
        request().andExpect(status().isInternalServerError()).andExpect(jsonPath("$.data").doesNotExist())
                .andExpect(jsonPath("$.message").value("Không thể tải hồ sơ cá nhân"));
    }

    @Test
    void failedRoomReadKeepsProfile() throws Exception {
        doThrow(new DataAccessResourceFailureException("fixture")).when(lookup)
                .currentRentalProfileRooms(any(UUID.class), any(UUID.class), any(UUID.class), eq(today));
        assertPartial("LOAD_FAILED", "Không thể tải thông tin phòng");
    }

    @Test
    void startedContractWithoutTenancyKeepsProfileAndSuppressesRooms() throws Exception {
        contract(customerId, hostId, "ACTIVE", today);
        UUID active = contract(customerId, hostId, "ACTIVE", today.minusDays(1));
        stay(active, room(hostId, "VALID"), today, null);
        assertPartial("INVALID_LINK", "Không thể xác định đầy đủ thông tin phòng");
    }

    private void assertPartial(String state, String message) throws Exception {
        request().andExpect(status().isOk()).andExpect(jsonPath("$.data.profile.fullName").value("Tenant"))
                .andExpect(jsonPath("$.data.rooms").value(nullValue()))
                .andExpect(jsonPath("$.data.roomsStatus").value(state))
                .andExpect(jsonPath("$.data.roomsMessage").value(message));
    }

    private ResultActions request() throws Exception {
        return mvc.perform(get(RENTAL_PROFILE).cookie(access));
    }

    private Account account(String name, AccountRole role) {
        return accounts.saveAndFlush(new Account(name, encoder.encode("rental-test-password"), role));
    }

    private UUID host(String name) {
        String phone = name.equals("owner") ? "+84901234567" : "+84901234568";
        return hosts.saveAndFlush(new Host(account(name, AccountRole.HOST),
                new BrandInfo(name, null, phone, name + "@example.test", null))).getId();
    }

    private UUID customer(UUID owner, UUID accountId) {
        UUID id = UUID.randomUUID();
        jdbc.update("insert into customers(id,account_id,host_id,full_name) values(?,?,?,'Tenant')", id, accountId, owner);
        return id;
    }

    private Cookie login(String loginName) throws Exception {
        var result = mvc.perform(CsrfTestClient.protect(mvc, post("/api/v1/auth/login"))
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"loginName":"%s","password":"rental-test-password"}
                        """.formatted(loginName))).andExpect(status().isOk()).andReturn();
        return AuthApiTest.cookie(result, "crm_access");
    }

    private UUID room(UUID owner, String code) {
        UUID area = UUID.randomUUID(), building = UUID.randomUUID(), floor = UUID.randomUUID(), room = UUID.randomUUID();
        jdbc.update("insert into areas(id,host_id,name,active,created_at,updated_at) values(?,?,?,true,current_timestamp,current_timestamp)",
                area, owner, "Area " + code);
        jdbc.update("""
                insert into buildings(id,area_id,name,address,active,created_at,updated_at)
                values(?,?,'Building','Building address',true,current_timestamp,current_timestamp)
                """, building, area);
        jdbc.update("""
                insert into floors(id,building_id,name,level,created_at,updated_at)
                values(?,?,'Floor 1',1,current_timestamp,current_timestamp)
                """, floor, building);
        jdbc.update("""
                insert into rooms(id,floor_id,code,name,area,default_rent,default_deposit,maintenance,created_at,updated_at)
                values(?,?,?,'Room',20,1000000,0,true,current_timestamp,current_timestamp)
                """, room, floor, code);
        return room;
    }

    private UUID contract(UUID customer, UUID owner, String state, LocalDate start) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                insert into contracts(id,host_id,customer_id,contract_number,contract_type,created_at,updated_at)
                values(?,?,?,?,'RENTAL',current_timestamp,current_timestamp)
                """, id, owner, customer, "R-" + id);
        jdbc.update("""
                insert into rental_contracts(id,start_date,end_date,deposit_required,cycle_months,billing_anchor,status)
                values(?,?,?,0,1,1,?)
                """, id, start, start.plusDays(60), state);
        return id;
    }

    private void stay(UUID contract, UUID room, LocalDate from, LocalDate to) {
        jdbc.update("""
                insert into room_tenancies(id,rental_contract_id,room_id,from_date,to_date,rent,created_at,updated_at)
                values(?,?,?,?,?,1000000,current_timestamp,current_timestamp)
                """, UUID.randomUUID(), contract, room, from, to);
    }
}
