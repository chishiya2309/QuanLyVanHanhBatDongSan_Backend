package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.AutoDraftJobRun;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.SchedulerLockRepository;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest(properties = {
        "spring.flyway.enabled=true",
        "spring.jpa.hibernate.ddl-auto=validate",
        "spring.datasource.driver-class-name=org.postgresql.Driver",
        "app.auto-draft.enabled=false",
        "app.notifications.invoice-outbox-cron=-"
})
class AutoDraftBillingPostgresIT {

    private static PostgreSQLContainer postgres;

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        postgres = new PostgreSQLContainer("postgres:18-alpine");
        postgres.start();
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
    }

    @AfterAll
    static void stopPostgres() {
        if (postgres != null) {
            postgres.stop();
        }
    }

    @Autowired
    private AutoDraftBillingService autoDraftBillingService;

    @Autowired
    private SchedulerLockRepository schedulerLockRepository;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void createsDraftInvoiceIdempotentlyAndDoesNotNotifyCustomers() {
        UUID hostAccountId = UUID.randomUUID();
        UUID hostId = UUID.randomUUID();
        UUID customerAccountId = UUID.randomUUID();
        UUID customerId = UUID.randomUUID();
        UUID areaId = UUID.randomUUID();
        UUID buildingId = UUID.randomUUID();
        UUID floorId = UUID.randomUUID();
        UUID roomId = UUID.randomUUID();
        UUID contractId = UUID.randomUUID();
        UUID tenancyId = UUID.randomUUID();

        jdbc.update("""
                insert into accounts(id, email, password_hash, role, status, created_at, updated_at)
                values (?, 'host-uc55@test.local', 'hash', 'HOST', 'ACTIVE', now(), now()),
                       (?, 'cust-uc55@test.local', 'hash', 'CUSTOMER', 'ACTIVE', now(), now())
                """, hostAccountId, customerAccountId);

        jdbc.update("""
                insert into hosts(id, account_id, business_name, business_phone, business_email, auto_draft_enabled)
                values (?, ?, 'Host UC55', '0900000055', 'host-uc55@test.local', true)
                """, hostId, hostAccountId);

        jdbc.update("""
                insert into customers(id, host_id, account_id, full_name, phone_number, email, identity_type, identity_number, created_at, updated_at)
                values (?, ?, ?, 'Tenant UC55', '0911111155', 'cust-uc55@test.local', 'CCCD', '079099000055', now(), now())
                """, customerId, hostId, customerAccountId);

        jdbc.update("""
                insert into areas(id, host_id, name, created_at, updated_at)
                values (?, ?, 'Area 55', now(), now())
                """, areaId, hostId);
        jdbc.update("""
                insert into buildings(id, area_id, name, address, created_at, updated_at)
                values (?, ?, 'Building 55', '123 Test', now(), now())
                """, buildingId, areaId);
        jdbc.update("""
                insert into floors(id, building_id, floor_number, name, created_at, updated_at)
                values (?, ?, 1, 'Floor 1', now(), now())
                """, floorId, buildingId);
        jdbc.update("""
                insert into rooms(id, floor_id, code, name, status, base_rent, created_at, updated_at)
                values (?, ?, 'P55', 'Phong 55', 'OCCUPIED', 3000000, now(), now())
                """, roomId, floorId);

        jdbc.update("""
                insert into contracts(id, host_id, customer_id, contract_type, contract_number, created_at, updated_at)
                values (?, ?, ?, 'RENTAL', 'HD-UC55-01', now(), now())
                """, contractId, hostId, customerId);
        jdbc.update("""
                insert into rental_contracts(id, start_date, end_date, deposit_required, cycle_months, billing_anchor, status, payment_term_days)
                values (?, '2026-01-01', '2026-12-31', 0, 1, 1, 'ACTIVE', 5)
                """, contractId);
        jdbc.update("""
                insert into room_tenancies(id, rental_contract_id, room_id, from_date, rent, created_at, updated_at)
                values (?, ?, ?, '2026-01-01', 3000000, now(), now())
                """, tenancyId, contractId, roomId);

        LocalDate runDate = LocalDate.of(2026, 2, 1);
        var firstRun = autoDraftBillingService.executeScheduledRun(runDate);
        assertEquals(AutoDraftJobRun.Status.COMPLETED, firstRun.status());
        assertEquals(1, firstRun.createdCount());

        Integer draftInvoices = jdbc.queryForObject(
                "select count(*) from invoices i join billing_periods p on p.id = i.period_id where p.tenancy_id = ? and i.lifecycle = 'DRAFT'",
                Integer.class, tenancyId);
        assertEquals(1, draftInvoices);

        Integer hostNotifs = jdbc.queryForObject(
                "select count(*) from host_notifications where host_id = ? and run_date = ?",
                Integer.class, hostId, runDate);
        assertEquals(1, hostNotifs);

        Integer customerReceipts = jdbc.queryForObject("select count(*) from notification_receipts", Integer.class);
        assertEquals(0, customerReceipts);

        // Idempotency: second run on same day produces 0 new drafts & 0 duplicate notifications
        var secondRun = autoDraftBillingService.executeScheduledRun(runDate);
        assertEquals(AutoDraftJobRun.Status.COMPLETED, secondRun.status());
        assertEquals(0, secondRun.createdCount());
        Integer hostNotifsAfter = jdbc.queryForObject(
                "select count(*) from host_notifications where host_id = ? and run_date = ?",
                Integer.class, hostId, runDate);
        assertEquals(1, hostNotifsAfter);

        // Distributed lock: when held by another node, run is skipped
        Instant now = Instant.now();
        assertTrue(schedulerLockRepository.tryAcquire("UC55_AUTO_DRAFT_BILLING", "other-node", now, now.plusSeconds(60)));
        try {
            var lockedRun = autoDraftBillingService.executeScheduledRun(runDate);
            assertEquals(AutoDraftJobRun.Status.SKIPPED_LOCKED, lockedRun.status());
        } finally {
            schedulerLockRepository.release("UC55_AUTO_DRAFT_BILLING", "other-node");
        }
    }
}
