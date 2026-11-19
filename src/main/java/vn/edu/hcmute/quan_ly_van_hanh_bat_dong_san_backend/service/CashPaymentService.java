package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service;

import java.time.Instant;
import java.util.UUID;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.InvoicePaymentStatus;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.InvoiceRequests.Request;

public interface CashPaymentService {
    Context context(UUID invoiceId);

    Result record(UUID invoiceId, String key, Request request);

    record Context(UUID invoiceId, String invoiceNumber, UUID roomId, String roomCode,
                          long total, long paidAmount, long remaining, UUID defaultFundingSourceId, Instant paidAt) {}
    record Result(UUID paymentId, UUID cashEntryId, UUID notificationReceiptId, long amount,
                         Instant paidAt, long paidAmount, long remaining, InvoicePaymentStatus paymentStatus) {}
}
