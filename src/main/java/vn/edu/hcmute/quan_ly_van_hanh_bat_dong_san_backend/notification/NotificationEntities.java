package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.notification;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

final class NotificationEntities {
    private NotificationEntities() {}

    @Entity(name = "PaymentNotification")
    @Table(name = "notifications")
    static class Event {
        @Id private UUID id;
        @Column(name = "payment_id") private UUID paymentId;
        @Column(name = "host_id") private UUID hostId;
        @Column(name = "invoice_id") private UUID invoiceId;
        @Column(name = "event_key", length = 255) private String eventKey;
        @Column(name = "action_url", length = 500) private String actionUrl;
        @Column(nullable = false, length = 40) private String type;
        @Column(nullable = false, length = 150) private String title;
        @Column(nullable = false, columnDefinition = "text") private String body;
        @Column(nullable = false) private Instant createdAt;

        protected Event() {}

        Event(UUID paymentId, String body, Instant now) {
            this.id = UUID.randomUUID();
            this.paymentId = paymentId;
            this.type = "PAYMENT_CONFIRMED";
            this.title = "Xác nhận thanh toán";
            this.body = body;
            this.createdAt = now;
        }

        static Event newInvoice(UUID hostId, UUID invoiceId, String eventKey, String title, String body,
                                String actionUrl, Instant now) {
            var event = new Event();
            event.id = UUID.randomUUID();
            event.hostId = hostId;
            event.invoiceId = invoiceId;
            event.eventKey = eventKey;
            event.type = "NEW_INVOICE";
            event.title = title;
            event.body = body;
            event.actionUrl = actionUrl;
            event.createdAt = now;
            return event;
        }

        UUID id() {
            return id;
        }
    }

    @Entity(name = "PaymentNotificationReceipt")
    @Table(name = "notification_receipts")
    static class Receipt {
        @Id private UUID id;
        @ManyToOne(fetch = FetchType.LAZY, optional = false)
        @JoinColumn(name = "notification_id")
        private Event notification;
        @Column(nullable = false) private UUID customerId;
        @Column(name = "account_id") private UUID accountId;
        private Instant deliveredAt;
        @Column(name = "read_at") private Instant readAt;

        protected Receipt() {}

        Receipt(Event notification, UUID customerId) {
            this.id = UUID.randomUUID();
            this.notification = notification;
            this.customerId = customerId;
        }

        Receipt(Event notification, UUID customerId, UUID accountId, Instant deliveredAt) {
            this.id = UUID.randomUUID();
            this.notification = notification;
            this.customerId = customerId;
            this.accountId = accountId;
            this.deliveredAt = deliveredAt;
        }

        UUID id() {
            return id;
        }
    }
}
