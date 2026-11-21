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
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.ObjectMapper;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.HostRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.OccupancyReportRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.HostAccountCreator;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicInteger;

import static org.hamcrest.Matchers.contains;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Import(AuthTestConfiguration.class)
class OccupancyReportApiTest {

    static final String ROUTE = "/api/v1/reports/occupancy";
    private static final String PASSWORD = "occupancy-password-123";
    private static final LocalDate DAY = LocalDate.of(2026, 10, 21);
    private static final AtomicInteger HOST_NUMBER = new AtomicInteger(ThreadLocalRandom.current().nextInt(100000));

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired ObjectMapper json;
    @Autowired MutableClock clock;
    @Autowired HostAccountCreator creator;
    @Autowired HostRepository hosts;
    @Autowired PasswordEncoder passwords;
    @Autowired PlatformTransactionManager transactions;
    @MockitoSpyBean OccupancyReportRepository repository;

    @BeforeEach
    void resetClock() {
        clock.reset();
    }

    @Test
    void scopesBothFiltersAndHandlesEmptyReports() throws Exception {
        var owner = host();
        var first = building(owner.id());
        var second = building(owner.id());
        var outside = building(host().id());

        mvc.perform(get(ROUTE)).andExpect(status().isUnauthorized());
        mvc.perform(get(ROUTE).with(user("viewer").roles("CUSTOMER"))).andExpect(status().isForbidden());
        report(owner).andExpect(status().isOk()).andExpect(jsonPath("$.data.totalRooms").value(0))
                .andExpect(jsonPath("$.data.vacancyRate").value(org.hamcrest.Matchers.nullValue()))
                .andExpect(jsonPath("$.data.availableRooms.items").isEmpty());
        for (String param : List.of("areaId", "buildingId", "page", "size", "sort")) {
            mvc.perform(get(ROUTE).cookie(owner.cookie()).param(param, "invalid")).andExpect(status().isBadRequest());
        }
        mvc.perform(get(ROUTE).cookie(owner.cookie()).param("size", "101")).andExpect(status().isBadRequest());
        mvc.perform(get(ROUTE).cookie(owner.cookie()).param("page", "-1")).andExpect(status().isBadRequest());
        mvc.perform(get(ROUTE).cookie(owner.cookie()).param("areaId", first.area().toString())
                .param("buildingId", second.id().toString())).andExpect(status().isBadRequest());
        assertHidden(owner, "areaId", outside.area());
        assertHidden(owner, "buildingId", outside.id());

        room(first, 10, false);
        room(second, 20, false);
        room(outside, 30, false);
        report(owner).andExpect(jsonPath("$.data.totalRooms").value(2));
        mvc.perform(get(ROUTE).cookie(owner.cookie()).param("areaId", first.area().toString())
                .param("buildingId", first.id().toString())).andExpect(jsonPath("$.data.totalRooms").value(1));
        mvc.perform(get(ROUTE).cookie(owner.cookie()).param("areaId", second.area().toString()))
                .andExpect(jsonPath("$.data.vacantRentPotential").value(20));
        mvc.perform(get(ROUTE).cookie(owner.cookie()).param("buildingId", first.id().toString()))
                .andExpect(jsonPath("$.data.vacantRentPotential").value(10));
    }

    @Test
    void aggregatesAllPagesAndUsesVietnamCalendarWithoutWriting() throws Exception {
        clock.advance(Duration.ofHours(-7).plusMinutes(2));
        var owner = host();
        var first = building(owner.id());
        var second = building(owner.id());
        var firstVacant = room(first, 2_500_000, false);
        var secondVacant = room(second, 0, false);
        var occupied = room(first, 10, false);
        room(second, 10, true);

        state(firstVacant, "OCCUPIED", "VACANT", clock.instant().minus(Duration.ofMinutes(4)));
        state(secondVacant, "OCCUPIED", "VACANT", clock.instant().plusSeconds(60));
        lease(owner.id(), occupied, DAY, DAY.plusDays(1));
        var statesBefore = jdbc.queryForList("select * from room_state_records where room_id in (?, ?, ?)",
                firstVacant, secondVacant, occupied);

        var pageZero = mvc.perform(get(ROUTE).cookie(owner.cookie()).param("size", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalRooms").value(4))
                .andExpect(jsonPath("$.data.occupiedRooms").value(1))
                .andExpect(jsonPath("$.data.availableVacantRooms").value(2))
                .andExpect(jsonPath("$.data.unavailableRooms").value(1))
                .andExpect(jsonPath("$.data.vacancyRate").value(66.67))
                .andExpect(jsonPath("$.data.vacantRentPotential").value(2_500_000))
                .andExpect(jsonPath("$.data.warnings[?(@.code == 'INVALID_DEFAULT_RENT')].count", contains(1)))
                .andExpect(jsonPath("$.data.availableRooms.totalPages").value(2))
                .andExpect(jsonPath("$.data.availableRooms.items[0].daysVacant").value(1))
                .andReturn();
        var pageOne = mvc.perform(get(ROUTE).cookie(owner.cookie()).param("size", "1").param("page", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.availableRooms.items[0].daysVacant").value(org.hamcrest.Matchers.nullValue()))
                .andReturn();
        var zero = json.readTree(pageZero.getResponse().getContentAsString()).get("data");
        var one = json.readTree(pageOne.getResponse().getContentAsString()).get("data");
        for (String field : List.of("byBuilding", "vacancyRate", "vacantRentPotential", "warnings")) {
            assertEquals(zero.get(field), one.get(field));
        }
        assertEquals(statesBefore, jdbc.queryForList("select * from room_state_records where room_id in (?, ?, ?)",
                firstVacant, secondVacant, occupied));
        jdbc.update("update rooms set default_rent = -1 where id = ?", secondVacant);
        mvc.perform(get(ROUTE).cookie(owner.cookie()).param("sort", "defaultRent,asc"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.availableRooms.items[0].roomId").value(firstVacant.toString()))
                .andExpect(jsonPath("$.data.vacantRentPotential").value(2_500_000));
    }

    @Test
    void honorsContractWindowsTransfersReservationsAndConfirmedHandover() throws Exception {
        var owner = host();
        var building = building(owner.id());
        var oldRoom = room(building, 100, false);
        var newRoom = room(building, 100, false);
        var future = room(building, 100, false);
        var expired = room(building, 100, false);
        var pending = room(building, 100, false);
        var contradictory = room(building, 100, false);
        var reserved = room(building, 100, false);

        var old = lease(owner.id(), oldRoom, DAY, DAY.plusDays(1));
        jdbc.update("update room_tenancies set to_date=?, created_at=? where id=?",
                DAY, Timestamp.from(clock.instant().minusSeconds(120)), old.tenancy());
        tenancy(old.contract(), newRoom, DAY, DAY.plusDays(1));
        lease(owner.id(), future, DAY.plusDays(1), DAY.plusDays(2));
        lease(owner.id(), expired, DAY.minusDays(2), DAY.minusDays(1));
        var unreturned = lease(owner.id(), pending, DAY.minusDays(2), DAY.minusDays(1));
        handover(unreturned.tenancy(), "MOVE_IN");
        var returned = lease(owner.id(), contradictory, DAY.minusDays(1), DAY);
        handover(returned.tenancy(), "MOVE_OUT");
        UUID deposit = contract(owner.id(), "DEPOSIT");
        jdbc.update("""
                insert into deposit_contracts(id,room_id,amount_required,reserved_from,move_in_date,status)
                values (?,?,100,?,?,'RESERVED')
                """, deposit, reserved, DAY, DAY.plusDays(1));

        report(owner).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.occupiedRooms").value(1))
                .andExpect(jsonPath("$.data.availableVacantRooms").value(3))
                .andExpect(jsonPath("$.data.unavailableRooms").value(3))
                .andExpect(jsonPath("$.data.warnings[?(@.code == 'ROOM_STATE_CONFLICT')].count", contains(2)))
                .andExpect(jsonPath("$.data.availableRooms.items[*].roomId", contains(
                        java.util.stream.Stream.of(oldRoom, future, expired).sorted()
                                .map(UUID::toString).toArray(String[]::new))));
        jdbc.update("delete from handover_reports where tenancy_id=?", returned.tenancy());
        report(owner).andExpect(jsonPath("$.data.occupiedRooms").value(2));
    }

    @Test
    void excludesConflictingAndInactiveRoomsFromTheVacancyRate() throws Exception {
        var owner = host();
        var active = building(owner.id());
        var inactive = building(owner.id());
        var conflictingLease = room(active, 100, false);
        var conflictingHold = room(active, 100, false);
        room(inactive, 100, false);
        jdbc.update("update buildings set active=false where id=?", inactive.id());
        lease(owner.id(), conflictingLease, DAY.minusDays(1), DAY.plusDays(1));
        UUID deposit = contract(owner.id(), "DEPOSIT");
        jdbc.update("""
                insert into deposit_contracts(id,room_id,amount_required,reserved_from,move_in_date,status)
                values (?,?,100,?,?,'RESERVED')
                """, deposit, conflictingHold, DAY, DAY.plusDays(1));
        state(conflictingLease, "OCCUPIED", "VACANT", clock.instant().minusSeconds(60));
        state(conflictingHold, "OCCUPIED", "VACANT", clock.instant().minusSeconds(60));

        report(owner).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalRooms").value(3))
                .andExpect(jsonPath("$.data.unavailableRooms").value(3))
                .andExpect(jsonPath("$.data.vacancyRate").value(org.hamcrest.Matchers.nullValue()))
                .andExpect(jsonPath("$.data.byBuilding[*].availableVacantRooms", contains(0, 0)))
                .andExpect(jsonPath("$.data.warnings[?(@.code == 'ROOM_STATE_CONFLICT')].count", contains(2)))
                .andExpect(jsonPath("$.data.availableRooms.items").isEmpty());
    }

    @Test
    void reportsInvalidNullRentAndDoesNotReturnZeroKpisOnQueryFailure() throws Exception {
        var owner = host();
        var row = mock(OccupancyReportRepository.RoomRow.class);
        when(row.getRoomId()).thenReturn(UUID.randomUUID());
        when(row.getBuildingId()).thenReturn(UUID.randomUUID());
        when(row.getAreaActive()).thenReturn(true);
        when(row.getBuildingActive()).thenReturn(true);
        doReturn(List.of(row)).when(repository).rooms(eq(owner.id()), isNull(), isNull());
        report(owner).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.availableVacantRooms").value(1))
                .andExpect(jsonPath("$.data.vacantRentPotential").value(0))
                .andExpect(jsonPath("$.data.warnings[?(@.code == 'INVALID_DEFAULT_RENT')].count", contains(1)));
        doThrow(new DataAccessResourceFailureException("database unavailable"))
                .when(repository).rooms(eq(owner.id()), isNull(), isNull());
        report(owner).andExpect(status().isInternalServerError()).andExpect(jsonPath("$.data").doesNotExist());
    }

    ResultActions report(Owner owner) throws Exception {
        return mvc.perform(get(ROUTE).cookie(owner.cookie()));
    }

    private void assertHidden(Owner owner, String param, UUID outside) throws Exception {
        var foreign = mvc.perform(get(ROUTE).cookie(owner.cookie()).param(param, outside.toString()))
                .andExpect(status().isNotFound()).andReturn();
        var missing = mvc.perform(get(ROUTE).cookie(owner.cookie()).param(param, UUID.randomUUID().toString()))
                .andExpect(status().isNotFound()).andReturn();
        assertEquals(json.readTree(missing.getResponse().getContentAsString()).get("message"),
                json.readTree(foreign.getResponse().getContentAsString()).get("message"));
    }

    Owner host() throws Exception {
        String login = UUID.randomUUID() + "@example.test";
        var account = new TransactionTemplate(transactions).execute(transaction ->
                creator.create(login, "UC69 host", "+849000" + String.format("%05d", HOST_NUMBER.getAndIncrement()),
                        passwords.encode(PASSWORD)));
        var result = mvc.perform(CsrfTestClient.protect(mvc, post("/api/v1/auth/login"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("loginName", login, "password", PASSWORD))))
                .andExpect(status().isOk()).andReturn();
        return new Owner(hosts.findByAccountId(account.getId()).orElseThrow().getId(),
                AuthApiTest.cookie(result, "crm_access"));
    }

    BuildingFixture building(UUID host) {
        UUID area = UUID.randomUUID();
        UUID building = UUID.randomUUID();
        UUID floor = UUID.randomUUID();
        jdbc.update("insert into areas(id,host_id,name,active,created_at,updated_at) values (?,?,'Area',true,current_timestamp,current_timestamp)",
                area, host);
        jdbc.update("insert into buildings(id,area_id,name,active,created_at,updated_at) values (?,?,'Building',true,current_timestamp,current_timestamp)",
                building, area);
        jdbc.update("insert into floors(id,building_id,name,level,created_at,updated_at) values (?,?,'Floor',1,current_timestamp,current_timestamp)",
                floor, building);
        return new BuildingFixture(area, building, floor);
    }

    UUID room(BuildingFixture building, int rent, boolean maintenance) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                insert into rooms(id,floor_id,code,name,area,default_rent,default_deposit,maintenance,created_at,updated_at)
                values (?,?,?,'Room',20,?,0,?,current_timestamp,current_timestamp)
                """, id, building.floor(), id.toString(), rent, maintenance);
        return id;
    }

    void state(UUID room, String from, String to, Instant at) {
        jdbc.update("insert into room_state_records(id,room_id,from_status,to_status,changed_at) values (?,?,?,?,?)",
                UUID.randomUUID(), room, from, to, Timestamp.from(at));
    }

    private UUID contract(UUID host, String type) {
        UUID customer = UUID.randomUUID();
        UUID id = UUID.randomUUID();
        jdbc.update("insert into customers(id,full_name,host_id,version) values (?,'UC69 customer',?,0)", customer, host);
        jdbc.update("""
                insert into contracts(id,host_id,customer_id,contract_number,contract_type,created_at,updated_at)
                values (?,?,?,?,?,current_timestamp,current_timestamp)
                """, id, host, customer, id.toString(), type);
        return id;
    }

    private Lease lease(UUID host, UUID room, LocalDate from, LocalDate to) {
        UUID contract = contract(host, "RENTAL");
        jdbc.update("""
                insert into rental_contracts(id,start_date,end_date,deposit_required,cycle_months,billing_anchor,status)
                values (?,?,?,0,1,1,'ACTIVE')
                """, contract, from, to);
        return new Lease(contract, tenancy(contract, room, from, to));
    }

    private UUID tenancy(UUID contract, UUID room, LocalDate from, LocalDate to) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                insert into room_tenancies(id,rental_contract_id,room_id,from_date,to_date,rent,created_at,updated_at)
                values (?,?,?,?,?,100,current_timestamp,current_timestamp)
                """, id, contract, room, from, to);
        return id;
    }

    private void handover(UUID tenancy, String type) {
        Timestamp at = Timestamp.from(clock.instant().minusSeconds(60));
        jdbc.update("""
                insert into handover_reports(id,tenancy_id,type,confirmed,occurred_at,recorded_at,version)
                values (?,?,?,true,?,?,0)
                """, UUID.randomUUID(), tenancy, type, at, at);
    }

    record Owner(UUID id, Cookie cookie) {}
    record BuildingFixture(UUID area, UUID id, UUID floor) {}
    private record Lease(UUID contract, UUID tenancy) {}
}
