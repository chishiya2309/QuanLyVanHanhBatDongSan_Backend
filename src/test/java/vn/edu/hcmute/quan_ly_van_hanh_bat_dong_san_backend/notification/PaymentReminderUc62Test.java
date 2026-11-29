package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.notification;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.config.AuthProperties;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.HostNotificationSettings;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.HostNotificationSettingsRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.InvoiceRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.InvoiceRepository.PaymentReminderCandidate;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl.NotificationServiceImpl;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class PaymentReminderUc62Test {
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final Instant FIXED_NOW = Instant.parse("2026-11-29T01:00:00Z"); // 08:00 Asia/Ho_Chi_Minh
    private static final Clock FIXED_CLOCK = Clock.fixed(FIXED_NOW, ZoneOffset.UTC);

    @Test
    void tcUc62_01_createsPaymentDueForBothInAppAndEmail() {
        LocalDate refDate = LocalDate.of(2026, 11, 29);
        UUID hostId = UUID.randomUUID();
        UUID invoiceId = UUID.randomUUID();
        UUID customerId = UUID.randomUUID();
        UUID accountId = UUID.randomUUID();

        var candidate = candidate(invoiceId, hostId, customerId, accountId, "Nguyễn Văn A", "a@example.com",
            "HD-2026-11-001", refDate.plusDays(3), "RENTOPS-P101", 3500000L, 500000L, "P101", "Tòa A");
        var settings = HostNotificationSettings.defaults(hostId);
        settings.setPaymentReminderDays(3);

        var invoiceRepo = mockInvoiceRepo(List.of(candidate));
        var settingsRepo = mockSettingsRepo(List.of(settings));
        var queueStore = mock(NotificationQueueStore.class);
        when(queueStore.enqueueIsolated(anyString(), any(), any(), any(), any(), any(), anyString(),
            anyString(), anyString(), anyString(), anyBoolean(), anyBoolean(), any())).thenReturn(true);

        var service = newService(invoiceRepo, settingsRepo, queueStore, FIXED_CLOCK, 10);
        var summary = service.schedulePaymentReminders(refDate);

        assertEquals(1, summary.paymentDueCreated());
        assertEquals(0, summary.overdueCreated());
        verify(queueStore).enqueueIsolated(
            eq("PAYMENT_DUE"),
            eq(hostId),
            eq(invoiceId),
            eq(customerId),
            eq(accountId),
            eq("a@example.com"),
            eq("PAYMENT_DUE:" + invoiceId + ":3"),
            contains("sắp đến hạn thanh toán"),
            contains("3.000.000 VND"),
            eq("/invoices/customer/" + invoiceId),
            eq(true),
            eq(true),
            eq(FIXED_NOW)
        );
    }

    @Test
    void tcUc62_02_createsOverdueWithFrequencyCapDay1AndDay3SkipsDay2() {
        LocalDate refDate = LocalDate.of(2026, 11, 29);
        UUID hostId = UUID.randomUUID();
        UUID invDay1 = UUID.randomUUID();
        UUID invDay2 = UUID.randomUUID();
        UUID invDay3 = UUID.randomUUID();

        var c1 = candidate(invDay1, hostId, UUID.randomUUID(), UUID.randomUUID(), "Khách 1", "k1@example.com",
            "HD-1", refDate.minusDays(1), "REF1", 2000000L, 0L, "P101", "Tòa A");
        var c2 = candidate(invDay2, hostId, UUID.randomUUID(), UUID.randomUUID(), "Khách 2", "k2@example.com",
            "HD-2", refDate.minusDays(2), "REF2", 2000000L, 0L, "P102", "Tòa A");
        var c3 = candidate(invDay3, hostId, UUID.randomUUID(), UUID.randomUUID(), "Khách 3", "k3@example.com",
            "HD-3", refDate.minusDays(3), "REF3", 2000000L, 0L, "P103", "Tòa A");

        var invoiceRepo = mockInvoiceRepo(List.of(c1, c2, c3));
        var settingsRepo = mockSettingsRepo(List.of(HostNotificationSettings.defaults(hostId)));
        var queueStore = mock(NotificationQueueStore.class);
        when(queueStore.countByInvoiceAndType(any(), eq("OVERDUE"))).thenReturn(0L);
        when(queueStore.enqueueIsolated(anyString(), any(), any(), any(), any(), any(), anyString(),
            anyString(), anyString(), anyString(), anyBoolean(), anyBoolean(), any())).thenReturn(true);

        var service = newService(invoiceRepo, settingsRepo, queueStore, FIXED_CLOCK, 10);
        var summary = service.schedulePaymentReminders(refDate);

        assertEquals(2, summary.overdueCreated());
        verify(queueStore).enqueueIsolated(eq("OVERDUE"), eq(hostId), eq(invDay1), any(), any(), any(),
            eq("OVERDUE:" + invDay1 + ":" + refDate), contains("quá hạn"), contains("1 ngày"), any(), eq(true), eq(true), any());
        verify(queueStore).enqueueIsolated(eq("OVERDUE"), eq(hostId), eq(invDay3), any(), any(), any(),
            eq("OVERDUE:" + invDay3 + ":" + refDate), contains("quá hạn"), contains("3 ngày"), any(), eq(true), eq(true), any());
        verify(queueStore, never()).enqueueIsolated(anyString(), any(), eq(invDay2), any(), any(), any(),
            anyString(), anyString(), anyString(), anyString(), anyBoolean(), anyBoolean(), any());
    }

    @Test
    void tcUc62_03_respectsHostSettingsGuards() {
        LocalDate refDate = LocalDate.of(2026, 11, 29);
        UUID hostId = UUID.randomUUID();
        var dueCandidate = candidate(UUID.randomUUID(), hostId, UUID.randomUUID(), UUID.randomUUID(), "A", "a@example.com",
            "HD-DUE", refDate.plusDays(3), "R1", 1000000L, 0L, "P1", "B1");
        var overdueCandidate = candidate(UUID.randomUUID(), hostId, UUID.randomUUID(), UUID.randomUUID(), "B", "b@example.com",
            "HD-OVD", refDate.minusDays(1), "R2", 1000000L, 0L, "P2", "B1");

        var settings = HostNotificationSettings.defaults(hostId);
        settings.setPaymentReminderEnabled(false);
        settings.setOverdueAlertEnabled(false);

        var queueStore = mock(NotificationQueueStore.class);
        var service = newService(mockInvoiceRepo(List.of(dueCandidate, overdueCandidate)),
            mockSettingsRepo(List.of(settings)), queueStore, FIXED_CLOCK, 10);

        var summary = service.schedulePaymentReminders(refDate);
        assertEquals(0, summary.paymentDueCreated());
        assertEquals(0, summary.overdueCreated());
        verifyNoInteractions(queueStore);
    }

    @Test
    void tcUc62_04_routesChannelsForEmailDisabledAndEmailOnlyCustomer() {
        LocalDate refDate = LocalDate.of(2026, 11, 29);
        UUID hostNoEmail = UUID.randomUUID();
        UUID hostWithEmail = UUID.randomUUID();

        var settingsNoEmail = HostNotificationSettings.defaults(hostNoEmail);
        settingsNoEmail.setEmailEnabled(false);
        var settingsWithEmail = HostNotificationSettings.defaults(hostWithEmail);

        UUID invInAppOnly = UUID.randomUUID();
        UUID invEmailOnly = UUID.randomUUID();
        var cInAppOnly = candidate(invInAppOnly, hostNoEmail, UUID.randomUUID(), UUID.randomUUID(), "A", "a@example.com",
            "HD-1", refDate.plusDays(3), "R1", 1000000L, 0L, "P1", "B1");
        var cEmailOnly = candidate(invEmailOnly, hostWithEmail, UUID.randomUUID(), null, "B", "onlyemail@example.com",
            "HD-2", refDate.plusDays(3), "R2", 1000000L, 0L, "P2", "B1");

        var queueStore = mock(NotificationQueueStore.class);
        when(queueStore.enqueueIsolated(anyString(), any(), any(), any(), any(), any(), anyString(),
            anyString(), anyString(), anyString(), anyBoolean(), anyBoolean(), any())).thenReturn(true);

        var service = newService(mockInvoiceRepo(List.of(cInAppOnly, cEmailOnly)),
            mockSettingsRepo(List.of(settingsNoEmail, settingsWithEmail)), queueStore, FIXED_CLOCK, 10);

        var summary = service.schedulePaymentReminders(refDate);
        assertEquals(2, summary.paymentDueCreated());
        verify(queueStore).enqueueIsolated(eq("PAYMENT_DUE"), eq(hostNoEmail), eq(invInAppOnly), any(), notNull(), isNull(),
            anyString(), anyString(), anyString(), anyString(), eq(true), eq(false), any());
        verify(queueStore).enqueueIsolated(eq("PAYMENT_DUE"), eq(hostWithEmail), eq(invEmailOnly), any(), isNull(), eq("onlyemail@example.com"),
            anyString(), anyString(), anyString(), anyString(), eq(false), eq(true), any());
    }

    @Test
    void tcUc62_05_skipsSettledOrNonMatchingInvoicesCleanly() {
        LocalDate refDate = LocalDate.of(2026, 11, 29);
        UUID hostId = UUID.randomUUID();
        var settled = candidate(UUID.randomUUID(), hostId, UUID.randomUUID(), UUID.randomUUID(), "Paid", "p@example.com",
            "HD-PAID", refDate.minusDays(1), "R1", 1500000L, 1500000L, "P1", "B1");
        var notYetDue = candidate(UUID.randomUUID(), hostId, UUID.randomUUID(), UUID.randomUUID(), "Soon", "s@example.com",
            "HD-SOON", refDate.plusDays(10), "R2", 1500000L, 0L, "P2", "B1");

        var queueStore = mock(NotificationQueueStore.class);
        var service = newService(mockInvoiceRepo(List.of(settled, notYetDue)),
            mockSettingsRepo(List.of(HostNotificationSettings.defaults(hostId))), queueStore, FIXED_CLOCK, 10);

        var summary = service.schedulePaymentReminders(refDate);
        assertEquals(2, summary.scannedInvoices());
        assertEquals(0, summary.paymentDueCreated());
        assertEquals(0, summary.overdueCreated());
        verifyNoInteractions(queueStore);
    }

    @Test
    void tcUc62_06_duplicateOnOneInvoiceDoesNotAffectOtherInvoicesInBatch() {
        LocalDate refDate = LocalDate.of(2026, 11, 29);
        UUID hostId = UUID.randomUUID();
        UUID dupInv = UUID.randomUUID();
        UUID okInv = UUID.randomUUID();

        var cDup = candidate(dupInv, hostId, UUID.randomUUID(), UUID.randomUUID(), "Dup", "d@example.com",
            "HD-DUP", refDate.plusDays(3), "R1", 1000000L, 0L, "P1", "B1");
        var cOk = candidate(okInv, hostId, UUID.randomUUID(), UUID.randomUUID(), "Ok", "o@example.com",
            "HD-OK", refDate.plusDays(3), "R2", 1000000L, 0L, "P2", "B1");

        var queueStore = mock(NotificationQueueStore.class);
        when(queueStore.enqueueIsolated(anyString(), any(), eq(dupInv), any(), any(), any(), anyString(),
            anyString(), anyString(), anyString(), anyBoolean(), anyBoolean(), any())).thenReturn(false);
        when(queueStore.enqueueIsolated(anyString(), any(), eq(okInv), any(), any(), any(), anyString(),
            anyString(), anyString(), anyString(), anyBoolean(), anyBoolean(), any())).thenReturn(true);

        var service = newService(mockInvoiceRepo(List.of(cDup, cOk)),
            mockSettingsRepo(List.of(HostNotificationSettings.defaults(hostId))), queueStore, FIXED_CLOCK, 10);

        var summary = service.schedulePaymentReminders(refDate);
        assertEquals(1, summary.paymentDueCreated());
        assertEquals(1, summary.skippedDuplicate());
    }

    @Test
    void tcUc62_07_softSkipsCustomerWithoutAccountAndEmailAndContinues() {
        LocalDate refDate = LocalDate.of(2026, 11, 29);
        UUID hostId = UUID.randomUUID();
        UUID noContactInv = UUID.randomUUID();
        UUID validInv = UUID.randomUUID();

        var cNoContact = candidate(noContactInv, hostId, UUID.randomUUID(), null, "Ghost", "   ",
            "HD-NC", refDate.minusDays(1), "R1", 1000000L, 0L, "P1", "B1");
        var cValid = candidate(validInv, hostId, UUID.randomUUID(), UUID.randomUUID(), "Valid", "v@example.com",
            "HD-OK", refDate.minusDays(1), "R2", 1000000L, 0L, "P2", "B1");

        var queueStore = mock(NotificationQueueStore.class);
        when(queueStore.countByInvoiceAndType(any(), eq("OVERDUE"))).thenReturn(0L);
        when(queueStore.enqueueIsolated(anyString(), any(), any(), any(), any(), any(), anyString(),
            anyString(), anyString(), anyString(), anyBoolean(), anyBoolean(), any())).thenReturn(true);

        var service = newService(mockInvoiceRepo(List.of(cNoContact, cValid)),
            mockSettingsRepo(List.of(HostNotificationSettings.defaults(hostId))), queueStore, FIXED_CLOCK, 10);

        var summary = service.schedulePaymentReminders(refDate);
        assertEquals(1, summary.skippedNoContact());
        assertEquals(1, summary.overdueCreated());
    }

    @Test
    void tcUc62_08_usesVietnamTimezoneDateBoundaryWhenClockIsNearMidnightVn() {
        // 2026-11-29T16:30:00Z == 2026-11-29T23:30:00+07:00 (still Nov 29 in VN)
        // 2026-11-29T17:30:00Z == 2026-11-30T00:30:00+07:00 (already Nov 30 in VN, even though UTC is still Nov 29!)
        Clock vnNextDayClock = Clock.fixed(Instant.parse("2026-11-29T17:30:00Z"), ZoneOffset.UTC);
        UUID hostId = UUID.randomUUID();
        UUID invId = UUID.randomUUID();
        // dueDate = 2026-12-03 -> 3 days after VN date 2026-11-30 (would be 4 days after UTC date 2026-11-29)
        var c = candidate(invId, hostId, UUID.randomUUID(), UUID.randomUUID(), "VN Tenant", "vn@example.com",
            "HD-VN", LocalDate.of(2026, 12, 3), "REFVN", 2500000L, 0L, "P301", "Tòa VN");

        var queueStore = mock(NotificationQueueStore.class);
        when(queueStore.enqueueIsolated(anyString(), any(), any(), any(), any(), any(), anyString(),
            anyString(), anyString(), anyString(), anyBoolean(), anyBoolean(), any())).thenReturn(true);

        var service = newService(mockInvoiceRepo(List.of(c)),
            mockSettingsRepo(List.of(HostNotificationSettings.defaults(hostId))), queueStore, vnNextDayClock, 10);

        var job = new DailyNotificationReminderJob(service, vnNextDayClock);
        job.runDailyPaymentReminders();

        verify(queueStore).enqueueIsolated(eq("PAYMENT_DUE"), eq(hostId), eq(invId), any(), any(), any(),
            eq("PAYMENT_DUE:" + invId + ":3"), anyString(), anyString(), anyString(), eq(true), eq(true), any());
    }

    private NotificationServiceImpl newService(InvoiceRepository invoiceRepo,
                                               HostNotificationSettingsRepository settingsRepo,
                                               NotificationQueueStore queueStore,
                                               Clock clock,
                                               int maxOverdue) {
        var authProps = new AuthProperties("issuer", "aud", "priv", "pub", "https://rentops.cloud",
            "https://rentops.cloud/auth/callback", true, false);
        return new NotificationServiceImpl(invoiceRepo, settingsRepo, queueStore, authProps, JSON, clock, maxOverdue);
    }

    private InvoiceRepository mockInvoiceRepo(List<PaymentReminderCandidate> candidates) {
        var repo = mock(InvoiceRepository.class);
        when(repo.findPaymentReminderCandidates(anyInt(), eq(0))).thenReturn(candidates);
        return repo;
    }

    private HostNotificationSettingsRepository mockSettingsRepo(List<HostNotificationSettings> list) {
        var repo = mock(HostNotificationSettingsRepository.class);
        when(repo.findAllById(anyIterable())).thenReturn(list);
        return repo;
    }

    private PaymentReminderCandidate candidate(UUID invoiceId, UUID hostId, UUID customerId, UUID accountId,
                                               String customerName, String email, String invoiceNumber,
                                               LocalDate dueDate, String paymentRef, long total, long paidAmount,
                                               String roomCode, String buildingName) {
        String snapshot = "{\"total\":" + total + "}";
        return new PaymentReminderCandidate() {
            @Override public UUID getInvoiceId() { return invoiceId; }
            @Override public UUID getHostId() { return hostId; }
            @Override public UUID getCustomerId() { return customerId; }
            @Override public UUID getCustomerAccountId() { return accountId; }
            @Override public String getCustomerFullName() { return customerName; }
            @Override public String getCustomerEmail() { return email; }
            @Override public String getInvoiceNumber() { return invoiceNumber; }
            @Override public LocalDate getDueDate() { return dueDate; }
            @Override public String getPaymentReference() { return paymentRef; }
            @Override public String getIssuedSnapshot() { return snapshot; }
            @Override public String getRoomCode() { return roomCode; }
            @Override public String getBuildingName() { return buildingName; }
            @Override public long getPaidAmount() { return paidAmount; }
        };
    }
}
