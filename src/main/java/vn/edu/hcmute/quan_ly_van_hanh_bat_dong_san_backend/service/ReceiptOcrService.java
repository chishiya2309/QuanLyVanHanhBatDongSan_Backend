package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service;

import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.PaymentProof.OcrStatus;

public interface ReceiptOcrService {

    OcrReceiptResult extract(byte[] imageBytes, String contentType);

    record OcrReceiptResult(
            Long extractedAmount,
            String referenceCode,
            String receiverAccount,
            String transferContent,
            String rawText,
            Double confidence,
            OcrStatus status
    ) {
        public static OcrReceiptResult unavailable(String reason) {
            return new OcrReceiptResult(null, null, null, null, reason, 0.0, OcrStatus.OCR_UNAVAILABLE);
        }

        public static OcrReceiptResult unreadable(String rawText) {
            return new OcrReceiptResult(null, null, null, null, rawText, 0.0, OcrStatus.UNREADABLE);
        }
    }
}
