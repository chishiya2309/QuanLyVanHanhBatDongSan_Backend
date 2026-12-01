package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.notification;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpStatus;
import tools.jackson.databind.ObjectMapper;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.config.AuthProperties;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.ManualNotificationException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.HostNotificationSettings;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.notification.NotificationQueueStore.ManualRecipientDispatch;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.notification.NotificationQueueStore.UniqueRecipient;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.HostNotificationSettingsRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.InvoiceRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.RentalContractRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.NotificationService.RecipientTarget;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.NotificationService.RecipientTargetType;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl.NotificationServiceImpl;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class ManualNotificationUc66Test {
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final Instant FIXED_NOW = Instant.parse("2026-11-30T14:00:00Z");
    private static final Clock FIXED_CLOCK = Clock.fixed(FIXED_NOW, ZoneOffset.UTC);

    @Test
    void tcUc66_01_throws404TargetNotFoundWhenBuildingBelongsToAnotherHost() {
        UUID hostId = UUID.randomUUID();
        UUID otherBuildingId = UUID.randomUUID();
        var queueStore = mock(NotificationQueueStore.class);
        when(queueStore.hostOwnsBuilding(hostId, otherBuildingId)).thenReturn(false);

        var service = newService(hostId, true, queueStore);
        var ex = assertThrows(ManualNotificationException.class, () ->
            service.previewManual(hostId, new RecipientTarget(RecipientTargetType.BUILDING, otherBuildingId)));
        assertEquals(HttpStatus.NOT_FOUND, ex.getStatus());
        assertEquals("NOTIFICATION_TARGET_NOT_FOUND", ex.getCode());
    }

    @Test
    void tcUc66_02_rejectsBlankOrOverlongTitleAndBody() {
        UUID hostId = UUID.randomUUID();
        var queueStore = mock(NotificationQueueStore.class);
        var service = newService(hostId, true, queueStore);

        var blankEx = assertThrows(ManualNotificationException.class, () ->
            service.manual(hostId, new RecipientTarget(RecipientTargetType.ALL_CUSTOMERS, null), "   ", "Body"));
        assertEquals("NOTIFICATION_CONTENT_INVALID", blankEx.getCode());

        var longTitleEx = assertThrows(ManualNotificationException.class, () ->
            service.manual(hostId, new RecipientTarget(RecipientTargetType.ALL_CUSTOMERS, null), "a".repeat(256), "Body"));
        assertEquals("NOTIFICATION_CONTENT_INVALID", longTitleEx.getCode());

        var longBodyEx = assertThrows(ManualNotificationException.class, () ->
            service.manual(hostId, new RecipientTarget(RecipientTargetType.ALL_CUSTOMERS, null), "Title", "b".repeat(5001)));
        assertEquals("NOTIFICATION_CONTENT_INVALID", longBodyEx.getCode());
    }

    @Test
    void tcUc66_03_returnsZeroOnPreviewAndThrowsRecipientsEmptyOnSendWhenNoActiveTenants() {
        UUID hostId = UUID.randomUUID();
        UUID roomId = UUID.randomUUID();
        var queueStore = mock(NotificationQueueStore.class);
        when(queueStore.hostOwnsRoom(hostId, roomId)).thenReturn(true);
        when(queueStore.findActiveRecipientsForRoom(eq(hostId), eq(roomId), any())).thenReturn(List.of());

        var service = newService(hostId, true, queueStore);
        var preview = service.previewManual(hostId, new RecipientTarget(RecipientTargetType.ROOM, roomId));
        assertEquals(0, preview.uniqueRecipientCount());
        assertEquals(0, preview.skippedNoContactCount());

        var ex = assertThrows(ManualNotificationException.class, () ->
            service.manual(hostId, new RecipientTarget(RecipientTargetType.ROOM, roomId), "Bảo trì", "Cúp điện 15p"));
        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());
        assertEquals("NOTIFICATION_RECIPIENTS_EMPTY", ex.getCode());
    }

    @Test
    @SuppressWarnings("unchecked")
    void tcUc66_04_deduplicatesByCustomerAndSupportsEmailOnlyCustomerWithoutAccount() {
        UUID hostId = UUID.randomUUID();
        UUID buildingId = UUID.randomUUID();
        UUID custTwoRooms = UUID.randomUUID();
        UUID accTwoRooms = UUID.randomUUID();
        UUID custEmailOnly = UUID.randomUUID();
        UUID custNoContact = UUID.randomUUID();

        var r1 = new UniqueRecipient(custTwoRooms, accTwoRooms, "Nguyễn Văn A", "a@example.com");
        var r1Dup = new UniqueRecipient(custTwoRooms, accTwoRooms, "Nguyễn Văn A", "a@example.com");
        var r2EmailOnly = new UniqueRecipient(custEmailOnly, null, "Trần Thị B", "b@example.com");
        var r3NoContact = new UniqueRecipient(custNoContact, null, "Lê Văn C", "  ");

        var queueStore = mock(NotificationQueueStore.class);
        when(queueStore.hostOwnsBuilding(hostId, buildingId)).thenReturn(true);
        when(queueStore.findActiveRecipientsForBuilding(eq(hostId), eq(buildingId), any()))
            .thenReturn(List.of(r1, r1Dup, r2EmailOnly, r3NoContact));
        UUID notifId = UUID.randomUUID();
        when(queueStore.enqueueManualNotification(eq(hostId), anyString(), anyString(), anyList(), eq(FIXED_NOW)))
            .thenReturn(notifId);

        var service = newService(hostId, true, queueStore);
        var preview = service.previewManual(hostId, new RecipientTarget(RecipientTargetType.BUILDING, buildingId));
        assertEquals(2, preview.uniqueRecipientCount());
        assertEquals(1, preview.skippedNoContactCount());

        var sent = service.manual(hostId, new RecipientTarget(RecipientTargetType.BUILDING, buildingId),
            "Thông báo tòa nhà", "Vệ sinh hành lang sáng mai");
        assertEquals(notifId, sent.notificationId());
        assertEquals(2, sent.recipientCount());
        assertEquals(1, sent.skippedNoContactCount());

        ArgumentCaptor<List<ManualRecipientDispatch>> captor = ArgumentCaptor.forClass(List.class);
        verify(queueStore).enqueueManualNotification(eq(hostId), eq("Thông báo tòa nhà"), anyString(), captor.capture(), eq(FIXED_NOW));
        List<ManualRecipientDispatch> dispatches = captor.getValue();
        assertEquals(2, dispatches.size());
        assertTrue(dispatches.stream().anyMatch(d -> d.customerId().equals(custTwoRooms) && d.queueInApp() && d.queueEmail()));
        assertTrue(dispatches.stream().anyMatch(d -> d.customerId().equals(custEmailOnly) && !d.queueInApp() && d.queueEmail()));
    }

    @Test
    void tcUc66_05_resolvesCustomerRoomAndAllCustomersScopes() {
        UUID hostId = UUID.randomUUID();
        UUID customerId = UUID.randomUUID();
        UUID roomId = UUID.randomUUID();
        var rec = new UniqueRecipient(customerId, UUID.randomUUID(), "Khách A", "a@example.com");

        var queueStore = mock(NotificationQueueStore.class);
        when(queueStore.hostOwnsCustomer(hostId, customerId)).thenReturn(true);
        when(queueStore.hostOwnsRoom(hostId, roomId)).thenReturn(true);
        when(queueStore.findActiveRecipientsForCustomer(hostId, customerId)).thenReturn(List.of(rec));
        when(queueStore.findActiveRecipientsForRoom(eq(hostId), eq(roomId), any())).thenReturn(List.of(rec));
        when(queueStore.findActiveRecipientsForAllCustomers(hostId)).thenReturn(List.of(rec));
        when(queueStore.enqueueManualNotification(any(), anyString(), anyString(), anyList(), any())).thenReturn(UUID.randomUUID());

        var service = newService(hostId, true, queueStore);
        assertEquals(1, service.manual(hostId, new RecipientTarget(RecipientTargetType.CUSTOMER, customerId), "T1", "B1").recipientCount());
        assertEquals(1, service.manual(hostId, new RecipientTarget(RecipientTargetType.ROOM, roomId), "T2", "B2").recipientCount());
        assertEquals(1, service.manual(hostId, new RecipientTarget(RecipientTargetType.ALL_CUSTOMERS, null), "T3", "B3").recipientCount());
    }

    @Test
    @SuppressWarnings("unchecked")
    void tcUc66_06_sendsInAppOnlyWhenHostDisablesEmail() {
        UUID hostId = UUID.randomUUID();
        UUID accId = UUID.randomUUID();
        var rWithAcc = new UniqueRecipient(UUID.randomUUID(), accId, "A", "a@example.com");
        var rEmailOnly = new UniqueRecipient(UUID.randomUUID(), null, "B", "b@example.com");

        var queueStore = mock(NotificationQueueStore.class);
        when(queueStore.findActiveRecipientsForAllCustomers(hostId)).thenReturn(List.of(rWithAcc, rEmailOnly));
        when(queueStore.enqueueManualNotification(any(), anyString(), anyString(), anyList(), any())).thenReturn(UUID.randomUUID());

        var service = newService(hostId, false, queueStore);
        var result = service.manual(hostId, new RecipientTarget(RecipientTargetType.ALL_CUSTOMERS, null), "Tin", "Nội dung");
        assertEquals(1, result.recipientCount());
        assertEquals(1, result.skippedNoContactCount());

        ArgumentCaptor<List<ManualRecipientDispatch>> captor = ArgumentCaptor.forClass(List.class);
        verify(queueStore).enqueueManualNotification(eq(hostId), anyString(), anyString(), captor.capture(), any());
        assertEquals(1, captor.getValue().size());
        assertTrue(captor.getValue().getFirst().queueInApp());
        assertFalse(captor.getValue().getFirst().queueEmail());
    }

    @Test
    void tcUc66_07_sanitizesXssAndPreservesLineBreaksUsingJsoup() {
        String raw = "Xin chào\n<script>alert(1)</script><img src=x onerror=alert(1)><b>Quan trọng</b>";
        String cleaned = ManualNotificationSanitizer.sanitizeBody(raw);

        assertFalse(cleaned.toLowerCase().contains("<script"));
        assertFalse(cleaned.toLowerCase().contains("onerror"));
        assertFalse(cleaned.toLowerCase().contains("alert(1)"));
        assertTrue(cleaned.contains("<br>"));
        assertTrue(cleaned.contains("<b>Quan trọng</b>"));
    }

    private NotificationServiceImpl newService(UUID hostId, boolean emailEnabled, NotificationQueueStore queueStore) {
        var invoiceRepo = mock(InvoiceRepository.class);
        var contractRepo = mock(RentalContractRepository.class);
        var settingsRepo = mock(HostNotificationSettingsRepository.class);
        var settings = HostNotificationSettings.defaults(hostId);
        settings.setEmailEnabled(emailEnabled);
        when(settingsRepo.getOrDefault(hostId)).thenReturn(settings);
        var authProps = new AuthProperties("issuer", "aud", "priv", "pub", "https://rentops.cloud",
            "https://rentops.cloud/auth/callback", true, false);
        return new NotificationServiceImpl(invoiceRepo, contractRepo, settingsRepo, queueStore, authProps, JSON, FIXED_CLOCK, 10);
    }
}
