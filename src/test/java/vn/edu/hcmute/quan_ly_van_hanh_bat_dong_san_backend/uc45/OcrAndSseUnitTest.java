package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.uc45;

import org.junit.jupiter.api.Test;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import tools.jackson.databind.ObjectMapper;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.config.ReceiptOcrProperties;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.PaymentProof.OcrStatus;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl.HostNotificationSseServiceImpl;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl.VisionReceiptOcrServiceImpl;

import java.time.Duration;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class OcrAndSseUnitTest {

    @Test
    void visionOcrDegradesGracefullyWithoutApiKey() {
        var props = new ReceiptOcrProperties(true, "", "gemini-2.5-flash", "https://generativelanguage.googleapis.com", Duration.ofSeconds(6));
        var service = new VisionReceiptOcrServiceImpl(props, new ObjectMapper());
        var result = service.extract(new byte[]{1, 2, 3}, "image/png");
        assertEquals(OcrStatus.OCR_UNAVAILABLE, result.status());
    }

    @Test
    void sseServiceSubscribesAndDispatchesWithoutError() {
        var sseService = new HostNotificationSseServiceImpl();
        UUID hostId = UUID.randomUUID();
        SseEmitter emitter = sseService.subscribe(hostId);
        assertNotNull(emitter);
        assertDoesNotThrow(() -> sseService.dispatch(hostId, "payment-proof-submitted", Map.of("proofId", "123")));
    }
}
