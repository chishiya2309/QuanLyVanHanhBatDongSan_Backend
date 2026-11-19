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
        @Column(nullable = false) private UUID paymentId;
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
    }

    @Entity(name = "PaymentNotificationReceipt")
    @Table(name = "notification_receipts")
    static class Receipt {
        @Id private UUID id;
        @ManyToOne(fetch = FetchType.LAZY, optional = false)
        @JoinColumn(name = "notification_id")
        private Event notification;
        @Column(nullable = false) private UUID customerId;
        private Instant deliveredAt;

        protected Receipt() {}

        Receipt(Event notification, UUID customerId) {
            this.id = UUID.randomUUID();
            this.notification = notification;
            this.customerId = customerId;
        }

        UUID id() {
            return id;
        }
    }
}
