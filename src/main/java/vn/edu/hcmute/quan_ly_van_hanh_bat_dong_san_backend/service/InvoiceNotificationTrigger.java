package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service;

import java.util.Map;
import java.util.UUID;

public interface InvoiceNotificationTrigger {
    enum Channel { IN_APP, EMAIL, PUSH }

    record DeliveryPayload(
        UUID outboxId,
        UUID invoiceId,
        UUID hostId,
        UUID customerId,
        String customerName,
        String customerEmail,
        UUID customerAccountId,
        Map<String, Object> invoiceData
    ) {}

    interface ChannelAdapter {
        Channel channel();
        void send(DeliveryPayload payload);
    }

    record InvoiceIssuedNotificationEvent(UUID outboxId) {}

    void dispatch(UUID outboxId);

    void dispatchPendingBatch();
}
