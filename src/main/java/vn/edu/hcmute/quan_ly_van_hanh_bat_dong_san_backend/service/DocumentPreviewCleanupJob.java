package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class DocumentPreviewCleanupJob {

    private final PreviewSessionManager previewSessionManager;

    @Scheduled(fixedRate = 900_000) // 15 minutes
    public void cleanup() {
        try {
            previewSessionManager.cleanupExpired();
            log.debug("Đã hoàn tất dọn dẹp các phiên xem trước tài liệu hết hạn");
        } catch (Exception e) {
            log.error("Lỗi khi dọn dẹp phiên xem trước: {}", e.getMessage(), e);
        }
    }
}
