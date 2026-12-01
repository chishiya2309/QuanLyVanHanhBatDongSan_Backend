package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.notification;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.config.AuthProperties;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.HostNotificationSettings;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.HostNotificationSettingsRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.InvoiceRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.RentalContractRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.RentalContractRepository.BillingDueCandidate;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.RentalContractRepository.PeriodInvoiceStatus;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl.NotificationServiceImpl;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class BillingDueUc65Test {
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final Instant FIXED_NOW = Instant.parse("2026-11-30T01:00:00Z"); // 08:00 VN
    private static final Clock FIXED_CLOCK = Clock.fixed(FIXED_NOW, ZoneOffset.UTC);

    @Test
    void tcUc65_01_createsBillingDueForNewPeriodWithRoomTenancyAndBothChannels() {
        LocalDate at = LocalDate.of(2026, 12, 1);
        UUID hostId = UUID.randomUUID();
        UUID hostAccountId = UUID.randomUUID();
        UUID contractId = UUID.randomUUID();

        var c = candidate(contractId, "HDT-001", hostId, hostAccountId, "host@example.com",
            LocalDate.of(2026, 10, 1), LocalDate.of(2027, 10, 1), 1, 1,
            "Nguyễn Văn A", UUID.randomUUID(), "P101", "Tòa A");

        var contractRepo = mockContractRepo(at, List.of(c));
        when(contractRepo.findActivePeriodInvoiceStatus(contractId, at)).thenReturn(Optional.empty());
        var queueStore = mock(NotificationQueueStore.class);
        when(queueStore.existsByEventKey("BILLING_DUE:" + contractId + ":2026-12-01")).thenReturn(false);
        when(queueStore.enqueueIsolated(anyString(), any(), any(), any(), any(), any(), anyString(),
            anyString(), anyString(), anyString(), anyBoolean(), anyBoolean(), any())).thenReturn(true);

        var service = newService(contractRepo, List.of(HostNotificationSettings.defaults(hostId)), queueStore);
        var summary = service.scheduleBillingDueReminders(at);

        assertEquals(1, summary.createdNewBilling());
        assertEquals(0, summary.createdDraftReview());
        verify(queueStore).enqueueIsolated(
            eq("BILLING_DUE"), eq(hostId), isNull(), isNull(), eq(hostAccountId), eq("host@example.com"),
            eq("BILLING_DUE:" + contractId + ":2026-12-01"),
            eq("Nhắc nhở: Đến kỳ lập hóa đơn cho phòng P101"),
            argThat(body -> body.contains("HDT-001") && body.contains("P101") && body.contains("01/12/2026")),
            eq("/invoices/host?view=schedule"),
            eq(true), eq(true), eq(FIXED_NOW)
        );
    }

    @Test
    void tcUc65_02_normalizesAnchor31InShortFebruaryMonth() {
        LocalDate feb28 = LocalDate.of(2026, 2, 28);
        UUID hostId = UUID.randomUUID();
        UUID contractId = UUID.randomUUID();

        var c = candidate(contractId, "HDT-FEB", hostId, UUID.randomUUID(), "host@example.com",
            LocalDate.of(2026, 1, 31), LocalDate.of(2027, 1, 31), 31, 1,
            "Khách Tháng 2", UUID.randomUUID(), "P202", "Tòa B");

        var contractRepo = mockContractRepo(feb28, List.of(c));
        when(contractRepo.findActivePeriodInvoiceStatus(contractId, feb28)).thenReturn(Optional.empty());
        var queueStore = mock(NotificationQueueStore.class);
        when(queueStore.existsByEventKey(anyString())).thenReturn(false);
        when(queueStore.enqueueIsolated(anyString(), any(), any(), any(), any(), any(), anyString(),
            anyString(), anyString(), anyString(), anyBoolean(), anyBoolean(), any())).thenReturn(true);

        var service = newService(contractRepo, List.of(HostNotificationSettings.defaults(hostId)), queueStore);
        var summary = service.scheduleBillingDueReminders(feb28);

        assertEquals(1, summary.createdNewBilling());
        verify(queueStore).enqueueIsolated(
            eq("BILLING_DUE"), eq(hostId), isNull(), isNull(), any(), any(),
            eq("BILLING_DUE:" + contractId + ":2026-02-28"),
            contains("P202"), contains("28/02/2026"), anyString(), eq(true), eq(true), any()
        );
    }

    @Test
    void tcUc65_03_customizesMessageWhenDraftInvoiceExistsFromUc55() {
        LocalDate at = LocalDate.of(2026, 12, 5);
        UUID hostId = UUID.randomUUID();
        UUID contractId = UUID.randomUUID();
        UUID draftId = UUID.randomUUID();

        var c = candidate(contractId, "HDT-DRAFT", hostId, UUID.randomUUID(), "host@example.com",
            LocalDate.of(2026, 10, 5), LocalDate.of(2027, 10, 5), 5, 1,
            "Khách Draft", UUID.randomUUID(), "P301", "Tòa C");

        var contractRepo = mockContractRepo(at, List.of(c));
        when(contractRepo.findActivePeriodInvoiceStatus(contractId, at))
            .thenReturn(Optional.of(periodStatus(draftId, "DRAFT")));
        var queueStore = mock(NotificationQueueStore.class);
        when(queueStore.existsByEventKey(anyString())).thenReturn(false);
        when(queueStore.enqueueIsolated(anyString(), any(), any(), any(), any(), any(), anyString(),
            anyString(), anyString(), anyString(), anyBoolean(), anyBoolean(), any())).thenReturn(true);

        var service = newService(contractRepo, List.of(HostNotificationSettings.defaults(hostId)), queueStore);
        var summary = service.scheduleBillingDueReminders(at);

        assertEquals(0, summary.createdNewBilling());
        assertEquals(1, summary.createdDraftReview());
        verify(queueStore).enqueueIsolated(
            eq("BILLING_DUE"), eq(hostId), eq(draftId), isNull(), any(), any(),
            eq("BILLING_DUE:" + contractId + ":2026-12-05"),
            contains("Hóa đơn nháp"),
            contains("đang chờ nhập chỉ số công tơ điện nước hoặc duyệt phát hành"),
            eq("/invoices/host/" + draftId),
            eq(true), eq(true), any()
        );
    }

    @Test
    void tcUc65_04_skipsIssuedInvoiceButStillRemindsWhenOnlyVoidExists() {
        LocalDate at = LocalDate.of(2026, 12, 10);
        UUID hostId = UUID.randomUUID();
        UUID issuedContract = UUID.randomUUID();
        UUID voidOnlyContract = UUID.randomUUID();

        var cIssued = candidate(issuedContract, "HDT-ISSUED", hostId, UUID.randomUUID(), "host@example.com",
            LocalDate.of(2026, 11, 10), LocalDate.of(2027, 11, 10), 10, 1,
            "A", UUID.randomUUID(), "P101", "T1");
        var cVoidOnly = candidate(voidOnlyContract, "HDT-VOID", hostId, UUID.randomUUID(), "host@example.com",
            LocalDate.of(2026, 11, 10), LocalDate.of(2027, 11, 10), 10, 1,
            "B", UUID.randomUUID(), "P102", "T1");

        var contractRepo = mockContractRepo(at, List.of(cIssued, cVoidOnly));
        when(contractRepo.findActivePeriodInvoiceStatus(issuedContract, at))
            .thenReturn(Optional.of(periodStatus(UUID.randomUUID(), "ISSUED")));
        // VOID invoices are ignored by findActivePeriodInvoiceStatus -> returns empty
        when(contractRepo.findActivePeriodInvoiceStatus(voidOnlyContract, at))
            .thenReturn(Optional.empty());

        var queueStore = mock(NotificationQueueStore.class);
        when(queueStore.existsByEventKey(anyString())).thenReturn(false);
        when(queueStore.enqueueIsolated(anyString(), any(), any(), any(), any(), any(), anyString(),
            anyString(), anyString(), anyString(), anyBoolean(), anyBoolean(), any())).thenReturn(true);

        var service = newService(contractRepo, List.of(HostNotificationSettings.defaults(hostId)), queueStore);
        var summary = service.scheduleBillingDueReminders(at);

        assertEquals(1, summary.skippedIssued());
        assertEquals(1, summary.createdNewBilling());
        verify(queueStore, times(1)).enqueueIsolated(
            eq("BILLING_DUE"), eq(hostId), isNull(), isNull(), any(), any(),
            eq("BILLING_DUE:" + voidOnlyContract + ":2026-12-10"),
            contains("P102"), anyString(), anyString(), eq(true), eq(true), any()
        );
    }

    @Test
    void tcUc65_05_usesActiveRoomTenancyCodeAfterRoomTransferUc30() {
        LocalDate at = LocalDate.of(2026, 12, 15);
        UUID hostId = UUID.randomUUID();
        UUID contractId = UUID.randomUUID();

        // Lateral query returns the active RoomTenancy at `at` (room P505 after transfer from P101)
        var transferred = candidate(contractId, "HDT-XFER", hostId, UUID.randomUUID(), "host@example.com",
            LocalDate.of(2026, 9, 15), LocalDate.of(2027, 9, 15), 15, 1,
            "Khách Chuyển Phòng", UUID.randomUUID(), "P505", "Tòa Mới");

        var contractRepo = mockContractRepo(at, List.of(transferred));
        when(contractRepo.findActivePeriodInvoiceStatus(contractId, at)).thenReturn(Optional.empty());
        var queueStore = mock(NotificationQueueStore.class);
        when(queueStore.existsByEventKey(anyString())).thenReturn(false);
        when(queueStore.enqueueIsolated(anyString(), any(), any(), any(), any(), any(), anyString(),
            anyString(), anyString(), anyString(), anyBoolean(), anyBoolean(), any())).thenReturn(true);

        var service = newService(contractRepo, List.of(HostNotificationSettings.defaults(hostId)), queueStore);
        var summary = service.scheduleBillingDueReminders(at);

        assertEquals(1, summary.createdNewBilling());
        verify(queueStore).enqueueIsolated(
            eq("BILLING_DUE"), eq(hostId), isNull(), isNull(), any(), any(),
            anyString(), eq("Nhắc nhở: Đến kỳ lập hóa đơn cho phòng P505"),
            contains("P505 - Tòa Mới"), anyString(), eq(true), eq(true), any()
        );
    }

    @Test
    void tcUc65_06_respectsBillingReminderDisabledAndEmailDisabledSettings() {
        LocalDate at = LocalDate.of(2026, 12, 1);
        UUID hostDisabled = UUID.randomUUID();
        UUID hostNoEmail = UUID.randomUUID();
        UUID accNoEmail = UUID.randomUUID();

        var sDisabled = HostNotificationSettings.defaults(hostDisabled);
        sDisabled.setBillingReminderEnabled(false);
        var sNoEmail = HostNotificationSettings.defaults(hostNoEmail);
        sNoEmail.setEmailEnabled(false);

        var c1 = candidate(UUID.randomUUID(), "HDT-OFF", hostDisabled, UUID.randomUUID(), "h1@example.com",
            LocalDate.of(2026, 10, 1), LocalDate.of(2027, 10, 1), 1, 1, "A", UUID.randomUUID(), "P1", "T1");
        UUID c2Id = UUID.randomUUID();
        var c2 = candidate(c2Id, "HDT-INAPP", hostNoEmail, accNoEmail, "h2@example.com",
            LocalDate.of(2026, 10, 1), LocalDate.of(2027, 10, 1), 1, 1, "B", UUID.randomUUID(), "P2", "T1");

        var contractRepo = mockContractRepo(at, List.of(c1, c2));
        when(contractRepo.findActivePeriodInvoiceStatus(c2Id, at)).thenReturn(Optional.empty());
        var queueStore = mock(NotificationQueueStore.class);
        when(queueStore.existsByEventKey(anyString())).thenReturn(false);
        when(queueStore.enqueueIsolated(anyString(), any(), any(), any(), any(), any(), anyString(),
            anyString(), anyString(), anyString(), anyBoolean(), anyBoolean(), any())).thenReturn(true);

        var service = newService(contractRepo, List.of(sDisabled, sNoEmail), queueStore);
        var summary = service.scheduleBillingDueReminders(at);

        assertEquals(1, summary.skippedDisabledHost());
        assertEquals(1, summary.createdNewBilling());
        verify(queueStore).enqueueIsolated(
            eq("BILLING_DUE"), eq(hostNoEmail), isNull(), isNull(), eq(accNoEmail), isNull(),
            eq("BILLING_DUE:" + c2Id + ":2026-12-01"), anyString(), anyString(), anyString(),
            eq(true), eq(false), any()
        );
    }

    @Test
    void tcUc65_07_idempotentSkipOnDuplicateDoesNotRollbackOtherContracts() {
        LocalDate at = LocalDate.of(2026, 12, 1);
        UUID hostId = UUID.randomUUID();
        UUID dupContract = UUID.randomUUID();
        UUID okContract = UUID.randomUUID();

        var cDup = candidate(dupContract, "HDT-DUP", hostId, UUID.randomUUID(), "host@example.com",
            LocalDate.of(2026, 10, 1), LocalDate.of(2027, 10, 1), 1, 1, "A", UUID.randomUUID(), "P1", "T1");
        var cOk = candidate(okContract, "HDT-OK", hostId, UUID.randomUUID(), "host@example.com",
            LocalDate.of(2026, 10, 1), LocalDate.of(2027, 10, 1), 1, 1, "B", UUID.randomUUID(), "P2", "T1");

        var contractRepo = mockContractRepo(at, List.of(cDup, cOk));
        when(contractRepo.findActivePeriodInvoiceStatus(any(), eq(at))).thenReturn(Optional.empty());
        var queueStore = mock(NotificationQueueStore.class);
        when(queueStore.existsByEventKey("BILLING_DUE:" + dupContract + ":2026-12-01")).thenReturn(true);
        when(queueStore.existsByEventKey("BILLING_DUE:" + okContract + ":2026-12-01")).thenReturn(false);
        when(queueStore.enqueueIsolated(anyString(), any(), any(), any(), any(), any(), anyString(),
            anyString(), anyString(), anyString(), anyBoolean(), anyBoolean(), any())).thenReturn(true);

        var service = newService(contractRepo, List.of(HostNotificationSettings.defaults(hostId)), queueStore);
        var summary = service.scheduleBillingDueReminders(at);

        assertEquals(1, summary.skippedDuplicate());
        assertEquals(1, summary.createdNewBilling());
    }

    private NotificationServiceImpl newService(RentalContractRepository contractRepo,
                                               List<HostNotificationSettings> settingsList,
                                               NotificationQueueStore queueStore) {
        var invoiceRepo = mock(InvoiceRepository.class);
        var settingsRepo = mock(HostNotificationSettingsRepository.class);
        when(settingsRepo.findAllById(anyIterable())).thenReturn(settingsList);
        var authProps = new AuthProperties("issuer", "aud", "priv", "pub", "https://rentops.cloud",
            "https://rentops.cloud/auth/callback", true, false);
        return new NotificationServiceImpl(invoiceRepo, contractRepo, settingsRepo, queueStore, authProps, JSON, FIXED_CLOCK, 10);
    }

    private RentalContractRepository mockContractRepo(LocalDate at, List<BillingDueCandidate> candidates) {
        var repo = mock(RentalContractRepository.class);
        when(repo.findActiveBillingDueCandidates(eq(at), anyInt(), eq(0))).thenReturn(candidates);
        return repo;
    }

    private PeriodInvoiceStatus periodStatus(UUID invoiceId, String lifecycle) {
        return new PeriodInvoiceStatus() {
            @Override public UUID getInvoiceId() { return invoiceId; }
            @Override public String getLifecycle() { return lifecycle; }
        };
    }

    private BillingDueCandidate candidate(UUID contractId, String contractNumber, UUID hostId,
                                          UUID hostAccountId, String hostEmail, LocalDate startDate,
                                          LocalDate endDate, int billingAnchor, int cycleMonths,
                                          String customerFullName, UUID tenancyId, String roomCode, String buildingName) {
        return new BillingDueCandidate() {
            @Override public UUID getContractId() { return contractId; }
            @Override public String getContractNumber() { return contractNumber; }
            @Override public UUID getHostId() { return hostId; }
            @Override public UUID getHostAccountId() { return hostAccountId; }
            @Override public String getHostEmail() { return hostEmail; }
            @Override public LocalDate getStartDate() { return startDate; }
            @Override public LocalDate getEndDate() { return endDate; }
            @Override public Integer getBillingAnchor() { return billingAnchor; }
            @Override public Integer getCycleMonths() { return cycleMonths; }
            @Override public String getCustomerFullName() { return customerFullName; }
            @Override public UUID getTenancyId() { return tenancyId; }
            @Override public String getRoomCode() { return roomCode; }
            @Override public String getBuildingName() { return buildingName; }
        };
    }
}
