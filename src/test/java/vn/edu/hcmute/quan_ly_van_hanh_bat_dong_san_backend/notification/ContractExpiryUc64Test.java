package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.notification;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.config.AuthProperties;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.HostNotificationSettings;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.HostNotificationSettingsRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.InvoiceRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.RentalContractRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.RentalContractRepository.ContractExpiryCandidate;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl.NotificationServiceImpl;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class ContractExpiryUc64Test {
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final Instant FIXED_NOW = Instant.parse("2026-11-28T01:00:00Z"); // 08:00 VN
    private static final Clock FIXED_CLOCK = Clock.fixed(FIXED_NOW, ZoneOffset.UTC);

    @Test
    void tcUc64_01_sendsMultiMilestoneContractExpiryWithDepositRequiredAndBothChannels() {
        LocalDate refDate = LocalDate.of(2026, 11, 28);
        LocalDate endDate = LocalDate.of(2026, 12, 28); // 30 days left
        UUID hostId = UUID.randomUUID();
        UUID hostAccountId = UUID.randomUUID();
        UUID contractId = UUID.randomUUID();

        var candidate = candidate(contractId, "HDT-2026-001", hostId, hostAccountId, "host@example.com",
            endDate, null, new BigDecimal("5000000"), "Nguyễn Văn A", "P101", "Tòa A");
        var settings = HostNotificationSettings.defaults(hostId);
        settings.setContractReminderDays("30,15,7");
        settings.setEmailEnabled(true);

        var queueStore = mock(NotificationQueueStore.class);
        when(queueStore.enqueueIsolated(anyString(), any(), any(), any(), any(), any(), anyString(),
            anyString(), anyString(), anyString(), anyBoolean(), anyBoolean(), any())).thenReturn(true);

        var service = newService(List.of(candidate), List.of(settings), queueStore);
        var summary = service.scheduleContractExpiryReminders(refDate);

        assertEquals(1, summary.created());
        verify(queueStore).enqueueIsolated(
            eq("CONTRACT_EXPIRY"),
            eq(hostId),
            isNull(),
            isNull(),
            eq(hostAccountId),
            eq("host@example.com"),
            eq("CONTRACT_EXPIRY:" + contractId + ":2026-12-28:30"),
            eq("Nhắc nhở: Hợp đồng sắp hết hạn (còn 30 ngày)"),
            argThat(body -> body.contains("HDT-2026-001") && body.contains("5.000.000 VND") && body.contains("28/12/2026")),
            eq("/rental-contracts?detailId=" + contractId),
            eq(true),
            eq(true),
            eq(FIXED_NOW)
        );
    }

    @Test
    void tcUc64_02_skipsWhenHostDisablesContractReminder() {
        LocalDate refDate = LocalDate.of(2026, 11, 28);
        UUID hostId = UUID.randomUUID();
        var candidate = candidate(UUID.randomUUID(), "HDT-OFF", hostId, UUID.randomUUID(), "host@example.com",
            refDate.plusDays(30), null, new BigDecimal("4000000"), "Khách", "P102", "Tòa A");
        var settings = HostNotificationSettings.defaults(hostId);
        settings.setContractReminderEnabled(false);

        var queueStore = mock(NotificationQueueStore.class);
        var service = newService(List.of(candidate), List.of(settings), queueStore);
        var summary = service.scheduleContractExpiryReminders(refDate);

        assertEquals(0, summary.created());
        assertEquals(1, summary.skippedDisabledHost());
        verifyNoInteractions(queueStore);
    }

    @Test
    void tcUc64_03_sendsInAppOnlyWhenEmailDisabled() {
        LocalDate refDate = LocalDate.of(2026, 11, 28);
        UUID hostId = UUID.randomUUID();
        UUID hostAccountId = UUID.randomUUID();
        UUID contractId = UUID.randomUUID();
        var candidate = candidate(contractId, "HDT-NOEMAIL", hostId, hostAccountId, "host@example.com",
            refDate.plusDays(15), null, new BigDecimal("4000000"), "Khách", "P103", "Tòa A");
        var settings = HostNotificationSettings.defaults(hostId);
        settings.setEmailEnabled(false);

        var queueStore = mock(NotificationQueueStore.class);
        when(queueStore.enqueueIsolated(anyString(), any(), any(), any(), any(), any(), anyString(),
            anyString(), anyString(), anyString(), anyBoolean(), anyBoolean(), any())).thenReturn(true);

        var service = newService(List.of(candidate), List.of(settings), queueStore);
        var summary = service.scheduleContractExpiryReminders(refDate);

        assertEquals(1, summary.created());
        verify(queueStore).enqueueIsolated(
            eq("CONTRACT_EXPIRY"), eq(hostId), isNull(), isNull(), eq(hostAccountId), isNull(),
            eq("CONTRACT_EXPIRY:" + contractId + ":" + refDate.plusDays(15) + ":15"),
            contains("còn 15 ngày"), anyString(), eq("/rental-contracts?detailId=" + contractId),
            eq(true), eq(false), eq(FIXED_NOW)
        );
    }

    @Test
    void tcUc64_04_usesEffectiveEndDateFromAmendmentAndSupportsNextTermRenewal() {
        LocalDate oldEndDate = LocalDate.of(2026, 12, 28);
        LocalDate newEndDate = LocalDate.of(2027, 12, 28);
        UUID hostId = UUID.randomUUID();
        UUID contractId = UUID.randomUUID();

        // Contract has old endDate in rental_contracts, but active amendment extended to newEndDate
        var candidate = candidate(contractId, "HDT-RENEW", hostId, UUID.randomUUID(), "host@example.com",
            oldEndDate, newEndDate, new BigDecimal("6000000"), "Khách", "P201", "Tòa B");
        var settings = HostNotificationSettings.defaults(hostId);

        var queueStore = mock(NotificationQueueStore.class);
        when(queueStore.enqueueIsolated(anyString(), any(), any(), any(), any(), any(), anyString(),
            anyString(), anyString(), anyString(), anyBoolean(), anyBoolean(), any())).thenReturn(true);

        var service = newService(List.of(candidate), List.of(settings), queueStore);

        // 30 days before OLD endDate -> must NOT send!
        var oldRefSummary = service.scheduleContractExpiryReminders(LocalDate.of(2026, 11, 28));
        assertEquals(0, oldRefSummary.created());
        verifyNoInteractions(queueStore);

        // 30 days before NEW endDate -> MUST send with eventKey containing newEndDate!
        var newRefSummary = service.scheduleContractExpiryReminders(LocalDate.of(2027, 11, 28));
        assertEquals(1, newRefSummary.created());
        verify(queueStore).enqueueIsolated(
            eq("CONTRACT_EXPIRY"), eq(hostId), isNull(), isNull(), any(), eq("host@example.com"),
            eq("CONTRACT_EXPIRY:" + contractId + ":2027-12-28:30"),
            contains("còn 30 ngày"), contains("28/12/2027"), anyString(), eq(true), eq(true), any()
        );
    }

    @Test
    void tcUc64_05_idempotentSkipOnDuplicateDoesNotRollbackOtherContracts() {
        LocalDate refDate = LocalDate.of(2026, 11, 28);
        UUID hostId = UUID.randomUUID();
        UUID dupContract = UUID.randomUUID();
        UUID okContract = UUID.randomUUID();

        var c1 = candidate(dupContract, "HDT-DUP", hostId, UUID.randomUUID(), "host@example.com",
            refDate.plusDays(7), null, new BigDecimal("3000000"), "A", "P1", "T1");
        var c2 = candidate(okContract, "HDT-OK", hostId, UUID.randomUUID(), "host@example.com",
            refDate.plusDays(7), null, new BigDecimal("3000000"), "B", "P2", "T1");

        var queueStore = mock(NotificationQueueStore.class);
        when(queueStore.enqueueIsolated(anyString(), any(), any(), any(), any(), any(),
            contains(dupContract.toString()), anyString(), anyString(), anyString(), anyBoolean(), anyBoolean(), any()))
            .thenReturn(false);
        when(queueStore.enqueueIsolated(anyString(), any(), any(), any(), any(), any(),
            contains(okContract.toString()), anyString(), anyString(), anyString(), anyBoolean(), anyBoolean(), any()))
            .thenReturn(true);

        var service = newService(List.of(c1, c2), List.of(HostNotificationSettings.defaults(hostId)), queueStore);
        var summary = service.scheduleContractExpiryReminders(refDate);

        assertEquals(1, summary.created());
        assertEquals(1, summary.skippedDuplicate());
    }

    @Test
    void tcUc64_06_handlesZeroMatchingContractsGracefully() {
        LocalDate refDate = LocalDate.of(2026, 11, 28);
        UUID hostId = UUID.randomUUID();
        var c = candidate(UUID.randomUUID(), "HDT-FAR", hostId, UUID.randomUUID(), "host@example.com",
            refDate.plusDays(90), null, new BigDecimal("3000000"), "A", "P1", "T1");

        var queueStore = mock(NotificationQueueStore.class);
        var service = newService(List.of(c), List.of(HostNotificationSettings.defaults(hostId)), queueStore);
        var summary = service.scheduleContractExpiryReminders(refDate);

        assertEquals(1, summary.scannedContracts());
        assertEquals(0, summary.created());
        verifyNoInteractions(queueStore);
    }

    private NotificationServiceImpl newService(List<ContractExpiryCandidate> candidates,
                                               List<HostNotificationSettings> settingsList,
                                               NotificationQueueStore queueStore) {
        var invoiceRepo = mock(InvoiceRepository.class);
        var contractRepo = mock(RentalContractRepository.class);
        when(contractRepo.findActiveContractExpiryCandidates(anyInt(), eq(0))).thenReturn(candidates);
        var settingsRepo = mock(HostNotificationSettingsRepository.class);
        when(settingsRepo.findAllById(anyIterable())).thenReturn(settingsList);
        var authProps = new AuthProperties("issuer", "aud", "priv", "pub", "https://rentops.cloud",
            "https://rentops.cloud/auth/callback", true, false);
        return new NotificationServiceImpl(invoiceRepo, contractRepo, settingsRepo, queueStore, authProps, JSON, FIXED_CLOCK, 10);
    }

    private ContractExpiryCandidate candidate(UUID contractId, String contractNumber, UUID hostId,
                                              UUID hostAccountId, String hostEmail, LocalDate endDate,
                                              LocalDate maxAmendmentEndDate, BigDecimal depositRequired,
                                              String customerFullName, String roomCode, String buildingName) {
        return new ContractExpiryCandidate() {
            @Override public UUID getContractId() { return contractId; }
            @Override public String getContractNumber() { return contractNumber; }
            @Override public UUID getHostId() { return hostId; }
            @Override public UUID getHostAccountId() { return hostAccountId; }
            @Override public String getHostEmail() { return hostEmail; }
            @Override public String getHostBusinessName() { return "Host Biz"; }
            @Override public LocalDate getEndDate() { return endDate; }
            @Override public LocalDate getMaxAmendmentEndDate() { return maxAmendmentEndDate; }
            @Override public BigDecimal getDepositRequired() { return depositRequired; }
            @Override public String getCustomerFullName() { return customerFullName; }
            @Override public String getRoomCode() { return roomCode; }
            @Override public String getBuildingName() { return buildingName; }
        };
    }
}
