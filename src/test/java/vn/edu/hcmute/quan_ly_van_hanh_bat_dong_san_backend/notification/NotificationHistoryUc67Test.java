package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.notification;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.NotificationType;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.NotificationHistoryException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.notification.NotificationHistoryStore.DeliveryStatRow;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.notification.NotificationHistoryStore.LockedAttemptRow;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.notification.NotificationHistoryStore.NotificationHeaderRow;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.notification.NotificationHistoryStore.RecipientAttemptRawRow;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.NotificationHistoryService.DeliveryAggregateStatus;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl.NotificationHistoryServiceImpl;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class NotificationHistoryUc67Test {
    private static final Instant FIXED_NOW = Instant.parse("2026-11-30T15:00:00Z");
    private static final Clock FIXED_CLOCK = Clock.fixed(FIXED_NOW, ZoneOffset.UTC);

    @Test
    void tcUc67_01_blocksCrossHostDetailAndRetryWith404() {
        UUID hostA = UUID.randomUUID();
        UUID notifOfHostB = UUID.randomUUID();
        UUID attemptOfHostB = UUID.randomUUID();

        var store = mock(NotificationHistoryStore.class);
        when(store.findNotificationByIdAndHost(notifOfHostB, hostA)).thenReturn(Optional.empty());
        when(store.lockAttemptForHost(attemptOfHostB, hostA)).thenReturn(Optional.empty());

        var service = new NotificationHistoryServiceImpl(store, FIXED_CLOCK);

        var detailEx = assertThrows(NotificationHistoryException.class, () -> service.getDetail(hostA, notifOfHostB));
        assertEquals(HttpStatus.NOT_FOUND, detailEx.getStatus());
        assertEquals("NOTIFICATION_NOT_FOUND", detailEx.getCode());

        var retryEx = assertThrows(NotificationHistoryException.class, () -> service.retryEmailAttempt(hostA, attemptOfHostB));
        assertEquals(HttpStatus.NOT_FOUND, retryEx.getStatus());
        assertEquals("NOTIFICATION_NOT_FOUND", retryEx.getCode());
    }

    @Test
    void tcUc67_02_convertsDateFilterUsingVietnamTimezoneAndAggregatesStatus() {
        UUID hostId = UUID.randomUUID();
        UUID customerId = UUID.randomUUID();
        UUID notifId = UUID.randomUUID();
        LocalDate vnDay = LocalDate.of(2026, 11, 29);
        // 2026-11-29 00:00:00+07:00 = 2026-11-28T17:00:00Z
        // 2026-11-30 00:00:00+07:00 = 2026-11-29T17:00:00Z
        Instant expectedFrom = Instant.parse("2026-11-28T17:00:00Z");
        Instant expectedTo = Instant.parse("2026-11-29T17:00:00Z");
        Instant sentAt2330Vn = Instant.parse("2026-11-29T16:30:00Z");

        var store = mock(NotificationHistoryStore.class);
        when(store.countHistory(hostId, expectedFrom, expectedTo, "NEW_INVOICE", customerId, null)).thenReturn(1L);
        when(store.findHistoryPage(hostId, expectedFrom, expectedTo, "NEW_INVOICE", customerId, null, 20, 0))
            .thenReturn(List.of(new NotificationHeaderRow(notifId, "NEW_INVOICE", "Hóa đơn mới", "Body", "/invoices/customer/1", sentAt2330Vn)));
        when(store.loadDeliveryStats(List.of(notifId)))
            .thenReturn(Map.of(notifId, new DeliveryStatRow(notifId, 1, "EMAIL,IN_APP", false, false)));

        var service = new NotificationHistoryServiceImpl(store, FIXED_CLOCK);
        var page = service.getHistory(hostId, vnDay, vnDay, NotificationType.NEW_INVOICE, customerId, null, 0, 20);

        assertEquals(1, page.totalElements());
        assertEquals(1, page.content().size());
        assertEquals(DeliveryAggregateStatus.SUCCEEDED, page.content().getFirst().overallStatus());
        assertEquals(List.of("EMAIL", "IN_APP"), page.content().getFirst().channels());
    }

    @Test
    void tcUc67_03_normalizesKeywordFilterAndRejectsInvalidDateRange() {
        UUID hostId = UUID.randomUUID();
        var store = mock(NotificationHistoryStore.class);
        when(store.countHistory(eq(hostId), isNull(), isNull(), isNull(), isNull(), eq("%nguyễn văn a%"))).thenReturn(0L);

        var service = new NotificationHistoryServiceImpl(store, FIXED_CLOCK);
        var page = service.getHistory(hostId, null, null, null, null, "  Nguyễn Văn A  ", 0, 20);
        assertEquals(0, page.totalElements());
        assertTrue(page.content().isEmpty());

        var badRangeEx = assertThrows(NotificationHistoryException.class, () ->
            service.getHistory(hostId, LocalDate.of(2026, 12, 5), LocalDate.of(2026, 12, 1), null, null, null, 0, 20));
        assertEquals(HttpStatus.BAD_REQUEST, badRangeEx.getStatus());
        assertEquals("INVALID_DATE_RANGE", badRangeEx.getCode());
    }

    @Test
    void tcUc67_04_detailGroupsInAppAndEmailAndIncludesEmailOnlyCustomerWithoutAccount() {
        UUID hostId = UUID.randomUUID();
        UUID notifId = UUID.randomUUID();
        UUID receiptWithAcc = UUID.randomUUID();
        UUID receiptEmailOnly = UUID.randomUUID();
        UUID emailAttempt1 = UUID.randomUUID();
        UUID emailAttempt2 = UUID.randomUUID();

        var store = mock(NotificationHistoryStore.class);
        when(store.findNotificationByIdAndHost(notifId, hostId))
            .thenReturn(Optional.of(new NotificationHeaderRow(notifId, "MANUAL", "Thông báo bảo trì", "Cúp điện<br>15p", null, FIXED_NOW)));
        when(store.findRecipientAttempts(notifId)).thenReturn(List.of(
            new RecipientAttemptRawRow(receiptWithAcc, UUID.randomUUID(), UUID.randomUUID(), "Nguyễn A", "a@example.com",
                FIXED_NOW, UUID.randomUUID(), 1, "IN_APP", "SUCCEEDED", null, FIXED_NOW, null, 0),
            new RecipientAttemptRawRow(receiptWithAcc, UUID.randomUUID(), UUID.randomUUID(), "Nguyễn A", "a@example.com",
                FIXED_NOW, emailAttempt1, 2, "EMAIL", "SUCCEEDED", "a@example.com", FIXED_NOW, null, 0),
            new RecipientAttemptRawRow(receiptEmailOnly, UUID.randomUUID(), null, "Trần B (Email Only)", "b@example.com",
                null, emailAttempt2, 1, "EMAIL", "FAILED", "b@example.com", null, "Brevo 503", 0)
        ));

        var service = new NotificationHistoryServiceImpl(store, FIXED_CLOCK);
        var detail = service.getDetail(hostId, notifId);

        assertEquals(2, detail.recipients().size());
        var r1 = detail.recipients().get(0);
        assertTrue(r1.hasAccount());
        assertEquals("SUCCEEDED", r1.inAppStatus());
        assertEquals("SUCCEEDED", r1.emailStatus());

        var r2 = detail.recipients().get(1);
        assertFalse(r2.hasAccount());
        assertNull(r2.inAppStatus());
        assertEquals(emailAttempt2, r2.emailAttemptId());
        assertEquals("FAILED", r2.emailStatus());
        assertEquals("Brevo 503", r2.emailErrorReason());
    }

    @Test
    void tcUc67_06_retriesFailedEmailAttemptInPlaceWithoutCreatingDuplicateRow() {
        UUID hostId = UUID.randomUUID();
        UUID attemptId = UUID.randomUUID();
        var store = mock(NotificationHistoryStore.class);
        when(store.lockAttemptForHost(attemptId, hostId))
            .thenReturn(Optional.of(new LockedAttemptRow(attemptId, "EMAIL", "FAILED", 1)));
        when(store.resetAttemptInPlaceForRetry(attemptId, FIXED_NOW)).thenReturn(1);

        var service = new NotificationHistoryServiceImpl(store, FIXED_CLOCK);
        var res = service.retryEmailAttempt(hostId, attemptId);

        assertEquals(attemptId, res.attemptId());
        assertEquals("EMAIL", res.channel());
        assertEquals("PENDING", res.status());
        assertEquals(2, res.manualRetryCount());
        assertNull(res.errorReason());
        verify(store).resetAttemptInPlaceForRetry(attemptId, FIXED_NOW);
    }

    @Test
    void tcUc67_07_rejectsRetryWhenAttemptIsSucceededOrInAppWith409() {
        UUID hostId = UUID.randomUUID();
        UUID succeededId = UUID.randomUUID();
        UUID inAppFailedId = UUID.randomUUID();

        var store = mock(NotificationHistoryStore.class);
        when(store.lockAttemptForHost(succeededId, hostId))
            .thenReturn(Optional.of(new LockedAttemptRow(succeededId, "EMAIL", "SUCCEEDED", 0)));
        when(store.lockAttemptForHost(inAppFailedId, hostId))
            .thenReturn(Optional.of(new LockedAttemptRow(inAppFailedId, "IN_APP", "FAILED", 0)));

        var service = new NotificationHistoryServiceImpl(store, FIXED_CLOCK);

        var ex1 = assertThrows(NotificationHistoryException.class, () -> service.retryEmailAttempt(hostId, succeededId));
        assertEquals(HttpStatus.CONFLICT, ex1.getStatus());
        assertEquals("DELIVERY_ATTEMPT_NOT_RETRYABLE", ex1.getCode());

        var ex2 = assertThrows(NotificationHistoryException.class, () -> service.retryEmailAttempt(hostId, inAppFailedId));
        assertEquals(HttpStatus.CONFLICT, ex2.getStatus());
        assertEquals("DELIVERY_ATTEMPT_NOT_RETRYABLE", ex2.getCode());
    }
}
