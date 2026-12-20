package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.usage;

import org.junit.jupiter.api.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AccountRole;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.Principal;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.SessionIdentity;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.*;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class UsageJdbcTest {
    private final SingleConnectionDataSource db = new SingleConnectionDataSource("jdbc:h2:mem:;MODE=PostgreSQL", true);
    private final JdbcTemplate jdbc = new JdbcTemplate(db);
    private final UsageRepository repository = new UsageRepository(jdbc);
    private final Instant now = Instant.parse("2026-04-01T00:00:00Z");
    private final UsageAccess access = new UsageAccess(jdbc, Clock.fixed(now, ZoneOffset.UTC));
    private final UsageQueries queries = new UsageQueries(jdbc, access);
    private final UUID account = UUID.randomUUID(), host = UUID.randomUUID(), session = UUID.randomUUID();
    private final UUID period = UUID.randomUUID(), room = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        jdbc.execute("""
            create table accounts(id uuid, status varchar, role varchar);
            create table hosts(id uuid, account_id uuid);
            create table auth_sessions(id uuid, account_id uuid, revoked_at timestamp, expires_at timestamp, absolute_expires_at timestamp);
            create table buildings(id uuid, name varchar);
            create table floors(id uuid, building_id uuid);
            create table rooms(id uuid, floor_id uuid, code varchar);
            create table contracts(id uuid, host_id uuid);
            create table room_tenancies(id uuid, rental_contract_id uuid, room_id uuid);
            create table billing_periods(id uuid, tenancy_id uuid, status varchar, from_date date, to_date date,
                cycle_start date, cycle_end date, version bigint);
            create table invoices(period_id uuid, lifecycle varchar);
            create table catalog_services(id uuid, host_id uuid, name varchar, method varchar, unit varchar);
            create table room_service_configs(id uuid, room_id uuid, service_id uuid, default_quantity decimal);
            create table service_usages(id uuid, period_id uuid, room_service_id uuid, quantity decimal, manual_amount bigint,
                recorded_by uuid, recorded_at timestamp, version bigint);
            create table period_adjustments(id uuid, period_id uuid, type varchar, description varchar, amount bigint,
                recorded_by uuid, recorded_at timestamp, version bigint, rent_discount boolean);
            create table period_rent_waiver_events(id bigint, period_id uuid, active boolean);
            """);
        jdbc.update("insert into accounts values (?, 'ACTIVE', 'HOST')", account);
        jdbc.update("insert into hosts values (?, ?)", host, account);
        jdbc.update("insert into auth_sessions values (?, ?, null, ?, ?)", session, account,
                Timestamp.from(now.plusSeconds(60)), Timestamp.from(now.plusSeconds(120)));
        var identity = new SessionIdentity(session, new Principal(account, AccountRole.HOST, host, null), "owner");
        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(identity, null, List.of()));

        UUID building = UUID.randomUUID(), floor = UUID.randomUUID();
        UUID contract = UUID.randomUUID(), tenancy = UUID.randomUUID();
        jdbc.update("insert into buildings values (?, 'North')", building);
        jdbc.update("insert into floors values (?, ?)", floor, building);
        jdbc.update("insert into rooms values (?, ?, '101')", room, floor);
        jdbc.update("insert into contracts values (?, ?)", contract, host);
        jdbc.update("insert into room_tenancies values (?, ?, ?)", tenancy, contract, room);
        jdbc.update("""
            insert into billing_periods values (?, ?, 'OPEN', date '2026-04-01', date '2026-04-30',
                date '2026-04-01', date '2026-04-30', 1)
            """, period, tenancy);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
        db.destroy();
    }

    private UUID configure(String method) {
        UUID service = UUID.randomUUID(), config = UUID.randomUUID();
        jdbc.update("insert into catalog_services values (?, ?, ?, ?, 'unit')", service, host, method, method);
        jdbc.update("insert into room_service_configs values (?, ?, ?, 3)", config, room, service);
        return config;
    }

    @Test
    void zeroUsageIsDistinctFromMissingUsageAndIssuingInvoiceLocksRecording() {
        var quantity = configure("QUANTITY");
        var custom = configure("CUSTOM");
        assertEquals(room, repository.lockPeriodForUpdate(period).orElseThrow().roomId());
        assertEquals("CUSTOM", repository.getServiceConfigInfo(custom).orElseThrow().method());
        assertFalse(repository.hasServiceUsage(period, quantity));
        assertTrue(repository.getInvoiceLifecycle(period).isEmpty());

        var before = queries.getContext(period);
        assertTrue(before.canRecord());
        assertFalse(before.quantityServices().getFirst().isRecorded());
        assertNull(before.customServices().getFirst().recordedAmount());

        repository.insertServiceUsage(UUID.randomUUID(), period, quantity, BigDecimal.ZERO, null, account, now);
        repository.insertServiceUsage(UUID.randomUUID(), period, custom, null, 500L, account, now);
        var after = queries.getContext(period);
        assertTrue(repository.hasServiceUsage(period, quantity));
        assertTrue(after.quantityServices().getFirst().isRecorded());
        assertEquals(BigDecimal.ZERO, after.quantityServices().getFirst().recordedQuantity());
        assertEquals(500L, after.customServices().getFirst().recordedAmount());
        assertNotEquals(before.concurrencyVersion(), after.concurrencyVersion());

        jdbc.update("insert into invoices values (?, 'ISSUED')", period);
        assertEquals("ISSUED", repository.getInvoiceLifecycle(period).orElseThrow());
        assertFalse(queries.getContext(period).canRecord());
    }

    @Test
    void feeMatchingIgnoresCaseAndSpacesButExcludesDiscounts() {
        repository.insertPeriodAdjustment(UUID.randomUUID(), period, "FEE", " Parking ", 500L, account, now);
        repository.insertRentDiscount(UUID.randomUUID(), period, " Rent ", 100L, account, now.plusSeconds(1));
        assertTrue(repository.hasMatchingAdjustmentFee(period, "  PARKING "));
        assertFalse(repository.hasMatchingAdjustmentFee(period, "Rent"));
        var items = queries.getContext(period).existingAdjustments();
        assertEquals(List.of("Parking", "Rent"), items.stream().map(UsageDtos.AdjustmentItem::description).toList());
        assertEquals("DISCOUNT", items.getLast().type());
    }

    @Test
    void mostRecentWaiverEventWins() {
        assertFalse(repository.hasActiveRentWaiver(period));
        jdbc.update("insert into period_rent_waiver_events values (1, ?, true)", period);
        assertTrue(repository.hasActiveRentWaiver(period));
        jdbc.update("insert into period_rent_waiver_events values (2, ?, false)", period);
        assertFalse(repository.hasActiveRentWaiver(period));
    }

    @Test
    void hidesPeriodOwnedByAnotherHost() {
        jdbc.update("update contracts set host_id = ?", UUID.randomUUID());
        assertEquals("NOT_FOUND", assertThrows(UsageFailure.class, () -> queries.getContext(period)).getCode());
    }

    @Test
    void rejectsSessionAtExactExpiry() {
        jdbc.update("update auth_sessions set expires_at = ?", Timestamp.from(now));
        assertEquals("SESSION_INVALID", assertThrows(UsageFailure.class, access::require).getCode());
    }
}
