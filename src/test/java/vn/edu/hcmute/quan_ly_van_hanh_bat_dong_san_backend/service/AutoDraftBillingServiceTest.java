package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.SimpleTransactionStatus;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.Account;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.AutoDraftJobRun;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.Host;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.RentalContract;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.RentalStatus;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.Room;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.RoomTenancy;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.AutoDraftJobRunRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.BillingPeriodAutoDraftRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.BillingPeriodAutoDraftRepository.ExistingPeriodInvoice;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.HostRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.RentalContractRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.SchedulerLockRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.HostNotificationService.AutoDraftHostSummary;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.InvoiceDraftService.BatchItem;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl.AutoDraftBillingServiceImpl;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class AutoDraftBillingServiceTest {

    private SchedulerLockRepository schedulerLocks;
    private AutoDraftJobRunRepository jobRuns;
    private HostRepository hosts;
    private RentalContractRepository contracts;
    private BillingPeriodAutoDraftRepository periodRepo;
    private InvoiceDraftService invoiceDraftService;
    private HostNotificationService hostNotifications;
    private PlatformTransactionManager txManager;
    private AutoDraftBillingServiceImpl service;

    private static final Instant NOW = Instant.parse("2026-02-01T01:00:00Z");

    @BeforeEach
    void setUp() {
        schedulerLocks = mock(SchedulerLockRepository.class);
        jobRuns = mock(AutoDraftJobRunRepository.class);
        hosts = mock(HostRepository.class);
        contracts = mock(RentalContractRepository.class);
        periodRepo = mock(BillingPeriodAutoDraftRepository.class);
        invoiceDraftService = mock(InvoiceDraftService.class);
        hostNotifications = mock(HostNotificationService.class);
        txManager = mock(PlatformTransactionManager.class);
        when(txManager.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
        when(jobRuns.save(any())).thenAnswer(inv -> inv.getArgument(0));

        service = new AutoDraftBillingServiceImpl(
                schedulerLocks, jobRuns, hosts, contracts, periodRepo,
                invoiceDraftService, hostNotifications, txManager,
                Clock.fixed(NOW, ZoneOffset.UTC)
        );
    }

    @Test
    void skipsExecutionWhenClusterLockIsHeld() {
        when(schedulerLocks.tryAcquire(anyString(), anyString(), any(), any())).thenReturn(false);

        var result = service.executeScheduledRun(LocalDate.of(2026, 2, 1));

        assertEquals(AutoDraftJobRun.Status.SKIPPED_LOCKED, result.status());
        verifyNoInteractions(hosts, contracts, invoiceDraftService, hostNotifications);
    }

    @Test
    void completesWithZeroWhenNoHostsEnabledAutoDraft() {
        when(schedulerLocks.tryAcquire(anyString(), anyString(), any(), any())).thenReturn(true);
        when(hosts.findAllAutoDraftEnabledWithAccount()).thenReturn(List.of());

        var result = service.executeScheduledRun(LocalDate.of(2026, 2, 1));

        assertEquals(AutoDraftJobRun.Status.COMPLETED, result.status());
        assertEquals(0, result.totalHostsScanned());
        assertEquals(0, result.createdCount());
        verify(schedulerLocks).release(anyString(), anyString());
        verifyNoInteractions(hostNotifications);
    }

    @Test
    void isolatesRoomFailureAndContinuesProcessingRemainingRooms() {
        when(schedulerLocks.tryAcquire(anyString(), anyString(), any(), any())).thenReturn(true);

        UUID hostId = UUID.randomUUID();
        UUID accountId = UUID.randomUUID();
        Host host = mock(Host.class);
        Account account = mock(Account.class);
        when(account.getId()).thenReturn(accountId);
        when(host.getId()).thenReturn(hostId);
        when(host.getAccount()).thenReturn(account);
        when(hosts.findAllAutoDraftEnabledWithAccount()).thenReturn(List.of(host));

        RentalContract c1 = contract(host, "HD-01", "P101");
        RentalContract c2 = contract(host, "HD-02", "P102");
        when(contracts.findActiveContractsByHostIds(List.of(hostId), RentalStatus.ACTIVE))
                .thenReturn(List.of(c1, c2));
        when(periodRepo.findExistingPeriodsByTenancyIds(anyList())).thenReturn(Map.of());

        UUID p1 = UUID.randomUUID();
        UUID p2 = UUID.randomUUID();
        when(periodRepo.findOrCreateOpenPeriod(eq(c1.getTenancies().get(0).getId()), any(), any(), any(), any()))
                .thenReturn(p1);
        when(periodRepo.findOrCreateOpenPeriod(eq(c2.getTenancies().get(0).getId()), any(), any(), any(), any()))
                .thenReturn(p2);

        when(invoiceDraftService.createForSystem(hostId, accountId, p1))
                .thenThrow(new IllegalStateException("Tổng tiền âm"));
        when(invoiceDraftService.createForSystem(hostId, accountId, p2))
                .thenReturn(new BatchItem(p2, UUID.randomUUID(), "NEEDS_ATTENTION", "Chờ nhập chỉ số"));

        var result = service.executeScheduledRun(LocalDate.of(2026, 2, 1));

        assertEquals(AutoDraftJobRun.Status.COMPLETED, result.status());
        assertEquals(1, result.createdCount());
        assertEquals(1, result.waitingMeterCount());
        assertEquals(1, result.errorCount());

        verify(txManager).rollback(any(TransactionStatus.class));
        verify(hostNotifications).sendAutoDraftSummary(eq(hostId), argThat((AutoDraftHostSummary s) ->
                s.createdCount() == 1
                        && s.waitingMeterRooms().equals(List.of("P102"))
                        && s.errorRooms().size() == 1
        ));
    }

    @Test
    void skipsExistingInvoicePeriodsWithoutDuplicates() {
        when(schedulerLocks.tryAcquire(anyString(), anyString(), any(), any())).thenReturn(true);

        UUID hostId = UUID.randomUUID();
        UUID accountId = UUID.randomUUID();
        Host host = mock(Host.class);
        Account account = mock(Account.class);
        when(account.getId()).thenReturn(accountId);
        when(host.getId()).thenReturn(hostId);
        when(host.getAccount()).thenReturn(account);
        when(hosts.findAllAutoDraftEnabledWithAccount()).thenReturn(List.of(host));

        RentalContract c1 = contract(host, "HD-01", "P101");
        UUID tenancyId = c1.getTenancies().get(0).getId();
        when(contracts.findActiveContractsByHostIds(List.of(hostId), RentalStatus.ACTIVE))
                .thenReturn(List.of(c1));
        when(periodRepo.findExistingPeriodsByTenancyIds(List.of(tenancyId))).thenReturn(Map.of(
                tenancyId, List.of(new ExistingPeriodInvoice(
                        UUID.randomUUID(), tenancyId,
                        LocalDate.of(2026, 1, 1), LocalDate.of(2026, 2, 1),
                        LocalDate.of(2026, 1, 1), LocalDate.of(2026, 2, 1),
                        UUID.randomUUID(), "DRAFT"
                ))
        ));

        var result = service.executeScheduledRun(LocalDate.of(2026, 2, 1));

        assertEquals(0, result.createdCount());
        verifyNoInteractions(invoiceDraftService);
        verify(hostNotifications).sendAutoDraftSummary(eq(hostId), argThat(s -> !s.hasAnythingToReport()));
    }

    @Test
    void processes500DueRoomsWellWithin30Seconds() {
        when(schedulerLocks.tryAcquire(anyString(), anyString(), any(), any())).thenReturn(true);

        UUID hostId = UUID.randomUUID();
        UUID accountId = UUID.randomUUID();
        Host host = mock(Host.class);
        Account account = mock(Account.class);
        when(account.getId()).thenReturn(accountId);
        when(host.getId()).thenReturn(hostId);
        when(host.getAccount()).thenReturn(account);
        when(hosts.findAllAutoDraftEnabledWithAccount()).thenReturn(List.of(host));

        List<RentalContract> fiveHundredContracts = java.util.stream.IntStream.range(0, 500)
                .mapToObj(i -> contract(host, "HD-" + i, "P" + i))
                .toList();
        when(contracts.findActiveContractsByHostIds(List.of(hostId), RentalStatus.ACTIVE))
                .thenReturn(fiveHundredContracts);
        when(periodRepo.findExistingPeriodsByTenancyIds(anyList())).thenReturn(Map.of());
        when(periodRepo.findOrCreateOpenPeriod(any(), any(), any(), any(), any()))
                .thenAnswer(inv -> UUID.randomUUID());
        when(invoiceDraftService.createForSystem(eq(hostId), eq(accountId), any()))
                .thenAnswer(inv -> new BatchItem(inv.getArgument(2), UUID.randomUUID(), "READY", "OK"));

        long startMs = System.currentTimeMillis();
        var result = service.executeScheduledRun(LocalDate.of(2026, 2, 1));
        long elapsedMs = System.currentTimeMillis() - startMs;

        assertEquals(AutoDraftJobRun.Status.COMPLETED, result.status());
        assertEquals(500, result.createdCount());
        assertTrue(elapsedMs <= 30_000L, "Expected <= 30000 ms, actual: " + elapsedMs);
    }

    private static RentalContract contract(Host host, String number, String roomName) {
        RentalContract rc = new RentalContract();
        rc.setId(UUID.randomUUID());
        rc.setHost(host);
        rc.setContractNumber(number);
        rc.setStartDate(LocalDate.of(2026, 1, 1));
        rc.setEndDate(LocalDate.of(2026, 12, 31));
        rc.setCycleMonths(1);
        rc.setBillingAnchor(1);
        rc.setStatus(RentalStatus.ACTIVE);

        Room room = new Room();
        room.setId(UUID.randomUUID());
        room.setName(roomName);

        RoomTenancy tenancy = RoomTenancy.builder()
                .id(UUID.randomUUID())
                .rentalContract(rc)
                .room(room)
                .fromDate(LocalDate.of(2026, 1, 1))
                .toDate(null)
                .build();
        rc.setTenancies(List.of(tenancy));
        return rc;
    }
}
