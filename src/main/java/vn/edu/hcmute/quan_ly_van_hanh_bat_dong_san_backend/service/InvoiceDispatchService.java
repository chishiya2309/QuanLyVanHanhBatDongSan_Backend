package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service;

import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.InvoiceDispatchRequests.BatchSendInvoiceRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.InvoiceDispatchRequests.BatchSendPreviewRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.InvoiceDispatchRequests.SendInvoiceRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.InvoiceDispatchResponses.BatchSendPreviewResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.InvoiceDispatchResponses.BatchSendResultResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.InvoiceDispatchResponses.InvoiceDispatchHistoryItemResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.InvoiceDispatchResponses.SendInvoiceDispatchResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.InvoiceDispatchResponses.SendInvoicePreviewResponse;

import java.util.List;
import java.util.UUID;

public interface InvoiceDispatchService {

    record InvoiceDispatchQueuedEvent(UUID dispatchId) {}

    SendInvoicePreviewResponse getSendPreview(UUID invoiceId);

    SendInvoiceDispatchResponse sendInvoice(UUID invoiceId, SendInvoiceRequest request);

    BatchSendPreviewResponse previewBatchSend(BatchSendPreviewRequest request);

    BatchSendResultResponse sendInvoiceBatch(BatchSendInvoiceRequest request);

    List<InvoiceDispatchHistoryItemResponse> getDispatchHistory(UUID invoiceId);

    SendInvoiceDispatchResponse sendInvoiceDefaultChannels(UUID invoiceId);
}
