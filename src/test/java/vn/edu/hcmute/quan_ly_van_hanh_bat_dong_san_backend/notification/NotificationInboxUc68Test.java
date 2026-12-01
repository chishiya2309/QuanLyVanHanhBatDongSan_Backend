package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.notification;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.NotificationInboxException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.notification.NotificationInboxStore.InboxRow;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.notification.NotificationInboxStore.ReceiptOwnershipRow;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl.NotificationInboxServiceImpl;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class NotificationInboxUc68Test {
    private static final Instant FIXED_NOW = Instant.parse("2026-12-01T06:00:00Z");
    private static final Clock FIXED_CLOCK = Clock.fixed(FIXED_NOW, ZoneOffset.UTC);

    @Test
    void tcUc68_01_blocksCrossAccountMarkReadWith404() {
        UUID userA = UUID.randomUUID();
        UUID receiptOfUserB = UUID.randomUUID();

        var store = mock(NotificationInboxStore.class);
        when(store.markReadIfUnread(receiptOfUserB, userA, FIXED_NOW)).thenReturn(0);
        when(store.findReceiptByIdAndAccountId(receiptOfUserB, userA)).thenReturn(Optional.empty());

        var service = new NotificationInboxServiceImpl(store, FIXED_CLOCK);
        var ex = assertThrows(NotificationInboxException.class, () -> service.markRead(userA, receiptOfUserB));
        assertEquals(HttpStatus.NOT_FOUND, ex.getStatus());
        assertEquals("NOTIFICATION_RECEIPT_NOT_FOUND", ex.getCode());
    }

    @Test
    void tcUc68_02_and_03_returnsDeliveredInAppItemsAndDecrementsUnreadCountOnMarkRead() {
        UUID customerAccount = UUID.randomUUID();
        UUID r1 = UUID.randomUUID();

        var store = mock(NotificationInboxStore.class);
        when(store.countUnread(customerAccount)).thenReturn(3L, 2L);
        when(store.markReadIfUnread(r1, customerAccount, FIXED_NOW)).thenReturn(1);

        var service = new NotificationInboxServiceImpl(store, FIXED_CLOCK);
        assertEquals(3L, service.getUnreadCount(customerAccount).unreadCount());

        var marked = service.markRead(customerAccount, r1);
        assertEquals(r1, marked.receiptId());
        assertEquals(FIXED_NOW, marked.readAt());
        assertEquals(2L, marked.unreadCount());
    }

    @Test
    void tcUc68_04_and_06_mapsDynamicActionLabelsForHostAndCustomerNotifications() {
        UUID hostAccount = UUID.randomUUID();
        UUID rContract = UUID.randomUUID();
        UUID rBilling = UUID.randomUUID();
        UUID rInvoice = UUID.randomUUID();
        UUID rPayment = UUID.randomUUID();
        UUID rManual = UUID.randomUUID();

        var store = mock(NotificationInboxStore.class);
        when(store.countInbox(hostAccount, false)).thenReturn(5L);
        when(store.findInboxPage(hostAccount, false, 20, 0)).thenReturn(List.of(
            new InboxRow(rContract, UUID.randomUUID(), "HĐ sắp hết hạn", "Nội dung", "CONTRACT_EXPIRY", FIXED_NOW, null, "/rental-contracts?detailId=1"),
            new InboxRow(rBilling, UUID.randomUUID(), "Đến kỳ lập HĐ", "Nội dung", "BILLING_DUE", FIXED_NOW, null, "/invoices/host?view=schedule"),
            new InboxRow(rInvoice, UUID.randomUUID(), "Hóa đơn mới", "Nội dung", "NEW_INVOICE", FIXED_NOW, null, "/invoices/customer/1"),
            new InboxRow(rPayment, UUID.randomUUID(), "Đã thanh toán", "Nội dung", "PAYMENT_CONFIRMED", FIXED_NOW, null, "/invoices/customer/1"),
            new InboxRow(rManual, UUID.randomUUID(), "Thông báo", "<b>Chào</b><br>bạn", "MANUAL", FIXED_NOW, null, null)
        ));

        var service = new NotificationInboxServiceImpl(store, FIXED_CLOCK);
        var page = service.getInbox(hostAccount, false, 0, 20);

        assertEquals(5, page.content().size());
        assertEquals("Xem hợp đồng", page.content().get(0).actionLabel());
        assertEquals("Lập hóa đơn", page.content().get(1).actionLabel());
        assertEquals("Thanh toán ngay", page.content().get(2).actionLabel());
        assertEquals("Xem biên nhận", page.content().get(3).actionLabel());
        assertNull(page.content().get(4).actionLabel());
        assertEquals("Chào bạn", page.content().get(4).excerpt());
    }

    @Test
    void tcUc68_05_filtersUnreadOnlyAndMarksAllReadResettingBadgeToZero() {
        UUID accountId = UUID.randomUUID();
        var store = mock(NotificationInboxStore.class);
        when(store.countInbox(accountId, true)).thenReturn(2L);
        when(store.findInboxPage(accountId, true, 20, 0)).thenReturn(List.of(
            new InboxRow(UUID.randomUUID(), UUID.randomUUID(), "T1", "B1", "PAYMENT_DUE", FIXED_NOW, null, "/invoices/customer/1"),
            new InboxRow(UUID.randomUUID(), UUID.randomUUID(), "T2", "B2", "OVERDUE", FIXED_NOW, null, "/invoices/customer/2")
        ));
        when(store.markAllRead(accountId, FIXED_NOW)).thenReturn(2);

        var service = new NotificationInboxServiceImpl(store, FIXED_CLOCK);
        var unreadPage = service.getInbox(accountId, true, 0, 20);
        assertEquals(2, unreadPage.content().size());

        var res = service.markAllRead(accountId);
        assertEquals(2, res.updatedCount());
        assertEquals(0L, res.unreadCount());
    }

    @Test
    void tcUc68_07_returnsEmptyPageForNewAccount() {
        UUID newAccount = UUID.randomUUID();
        var store = mock(NotificationInboxStore.class);
        when(store.countInbox(newAccount, false)).thenReturn(0L);

        var service = new NotificationInboxServiceImpl(store, FIXED_CLOCK);
        var page = service.getInbox(newAccount, false, 0, 20);
        assertEquals(0L, page.totalElements());
        assertTrue(page.content().isEmpty());
        assertTrue(page.first());
        assertTrue(page.last());
    }

    @Test
    void tcUc68_08_idempotentMarkReadReturns200WithOriginalReadAt() {
        UUID accountId = UUID.randomUUID();
        UUID receiptId = UUID.randomUUID();
        Instant originalReadAt = Instant.parse("2026-11-30T10:00:00Z");

        var store = mock(NotificationInboxStore.class);
        when(store.markReadIfUnread(receiptId, accountId, FIXED_NOW)).thenReturn(0);
        when(store.findReceiptByIdAndAccountId(receiptId, accountId))
            .thenReturn(Optional.of(new ReceiptOwnershipRow(receiptId, originalReadAt)));
        when(store.countUnread(accountId)).thenReturn(1L);

        var service = new NotificationInboxServiceImpl(store, FIXED_CLOCK);
        var res = service.markRead(accountId, receiptId);

        assertEquals(receiptId, res.receiptId());
        assertEquals(originalReadAt, res.readAt());
        assertEquals(1L, res.unreadCount());
    }
}
