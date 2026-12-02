package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.PaymentProof.OcrStatus;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.ReceiptOcrService;

@Service
@ConditionalOnProperty(name = "app.ocr.enabled", havingValue = "false", matchIfMissing = true)
public class StubReceiptOcrServiceImpl implements ReceiptOcrService {

    @Override
    public OcrReceiptResult extract(byte[] imageBytes, String contentType) {
        return new OcrReceiptResult(
                null,
                null,
                null,
                null,
                "STUB_OCR_MODE",
                0.0,
                OcrStatus.OCR_UNAVAILABLE
        );
    }
}
