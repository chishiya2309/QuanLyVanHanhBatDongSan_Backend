package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.notification;

import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.config.AuthProperties;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.InvoiceNotificationTrigger;

import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class NewInvoiceInAppChannelAdapter implements InvoiceNotificationTrigger.ChannelAdapter {
    private final EntityManager entities;
    private final AuthProperties authProperties;
    private final Clock clock;

    @Override
    public InvoiceNotificationTrigger.Channel channel() {
        return InvoiceNotificationTrigger.Channel.IN_APP;
    }

    @Override
    @Transactional
    public void send(InvoiceNotificationTrigger.DeliveryPayload payload) {
        if (payload.customerAccountId() == null) {
            return;
        }
        Instant now = clock.instant();
        String eventKey = "NEW_INVOICE:" + payload.invoiceId();
        var content = NewInvoiceContentFormatter.format(payload, authProperties.frontendOrigin());

        List<NotificationEntities.Event> existing = entities.createQuery(
            "select e from PaymentNotification e where e.eventKey = :eventKey",
            NotificationEntities.Event.class
        ).setParameter("eventKey", eventKey).getResultList();

        NotificationEntities.Event event;
        if (existing.isEmpty()) {
            event = NotificationEntities.Event.newInvoice(
                payload.hostId(),
                payload.invoiceId(),
                eventKey,
                content.title(),
                content.plainBody(),
                content.actionUrl(),
                now
            );
            entities.persist(event);
        } else {
            event = existing.getFirst();
        }

        List<NotificationEntities.Receipt> existingReceipts = entities.createQuery(
            "select r from PaymentNotificationReceipt r where r.notification.id = :nid and r.customerId = :cid",
            NotificationEntities.Receipt.class
        ).setParameter("nid", event.id()).setParameter("cid", payload.customerId()).getResultList();

        NotificationEntities.Receipt receipt;
        if (existingReceipts.isEmpty()) {
            receipt = new NotificationEntities.Receipt(event, payload.customerId(), payload.customerAccountId(), now);
            entities.persist(receipt);
            entities.flush();
            recordAttempt(receipt.id(), 1, now);
        } else {
            receipt = existingReceipts.getFirst();
            Number maxAttempt = (Number) entities.createNativeQuery(
                "select coalesce(max(attempt_no), 0) from notification_delivery_attempts where receipt_id = ?1"
            ).setParameter(1, receipt.id()).getSingleResult();
            recordAttempt(receipt.id(), maxAttempt.intValue() + 1, now);
        }
    }

    private void recordAttempt(UUID receiptId, int attemptNo, Instant now) {
        OffsetDateTime ts = OffsetDateTime.ofInstant(now, ZoneOffset.UTC);
        entities.createNativeQuery("""
            insert into notification_delivery_attempts(
                receipt_id, attempt_no, channel, status, scheduled_at, delivered_at
            ) values (?1, ?2, 'IN_APP', 'SUCCEEDED', ?3, ?4)
            """)
            .setParameter(1, receiptId)
            .setParameter(2, attemptNo)
            .setParameter(3, ts)
            .setParameter(4, ts)
            .executeUpdate();
    }
}
