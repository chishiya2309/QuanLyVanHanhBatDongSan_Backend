package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl;

import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.BadRequestException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.HostNotification;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.SessionIdentity;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.HostNotificationRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.AuthorizationService;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.HostNotificationService;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.HostNotificationSseService;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.LocalDate;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

@Service
@Slf4j
public class HostNotificationServiceImpl implements HostNotificationService {
    private static final int PAGE_SIZE = 20;

    private final HostNotificationRepository notifications;
    private final AuthorizationService authorizationService;
    private final HostNotificationSseService sseService;
    private final Clock clock;

    @org.springframework.beans.factory.annotation.Autowired
    public HostNotificationServiceImpl(
            HostNotificationRepository notifications,
            AuthorizationService authorizationService,
            HostNotificationSseService sseService,
            Clock clock
    ) {
        this.notifications = notifications;
        this.authorizationService = authorizationService;
        this.sseService = sseService;
        this.clock = clock;
    }

    public HostNotificationServiceImpl(
            HostNotificationRepository notifications,
            AuthorizationService authorizationService,
            Clock clock
    ) {
        this(notifications, authorizationService, null, clock);
    }

    @Override
    @Transactional(readOnly = true)
    public HostNotificationPage getInbox(SessionIdentity identity, int page) {
        if (page < 0) {
            throw new BadRequestException("Trang không hợp lệ.");
        }
        UUID hostId = HostExpirySettingsServiceImpl.hostId(identity, authorizationService);
        Page<HostNotification> result = notifications.findAllByHostIdOrderByCreatedAtDescIdDesc(
                hostId, PageRequest.of(page, PAGE_SIZE)
        );
        return new HostNotificationPage(
                result.getContent().stream().map(n -> new HostNotificationItem(
                        n.getId(), n.getType(), n.getTitle(), n.getBody(),
                        n.getMetadata(), n.getRunDate(), n.isRead(), n.getCreatedAt()
                )).toList(),
                page,
                result.hasNext()
        );
    }

    @Override
    @Transactional
    public void markAsRead(SessionIdentity identity, UUID notificationId) {
        UUID hostId = HostExpirySettingsServiceImpl.hostId(identity, authorizationService);
        if (notifications.markAsRead(notificationId, hostId) == 0) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy thông báo.");
        }
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void sendAutoDraftSummary(UUID hostId, AutoDraftHostSummary summary) {
        if (summary == null || !summary.hasAnythingToReport()) {
            return;
        }
        String hash = computeHash(summary);
        if (notifications.existsByHostIdAndTypeAndRunDateAndSummaryHash(
                hostId, HostNotification.TYPE_AUTO_DRAFT_SUMMARY, summary.runDate(), hash)) {
            return;
        }

        String title = "Tổng kết lập hóa đơn nháp tự động ngày " + summary.runDate();
        StringBuilder body = new StringBuilder();
        body.append("Đã tạo ").append(summary.createdCount()).append(" hóa đơn nháp.");
        if (!summary.waitingMeterRooms().isEmpty()) {
            body.append(" Chờ nhập chỉ số: ").append(String.join(", ", summary.waitingMeterRooms())).append(".");
        }
        if (!summary.errorRooms().isEmpty()) {
            body.append(" Phòng lỗi cần kiểm tra: ").append(String.join(", ", summary.errorRooms())).append(".");
        }
        if (!summary.expiredContracts().isEmpty()) {
            body.append(" Hợp đồng hết hạn cần gia hạn/thanh lý: ")
                    .append(String.join(", ", summary.expiredContracts())).append(".");
        }

        Map<String, Object> metadata = new LinkedHashMap<>();
        metadata.put("runDate", summary.runDate().toString());
        metadata.put("createdCount", summary.createdCount());
        metadata.put("waitingMeterRooms", summary.waitingMeterRooms());
        metadata.put("errorRooms", summary.errorRooms());
        metadata.put("expiredContracts", summary.expiredContracts());

        HostNotification notification = HostNotification.autoDraftSummary(
                hostId, summary.runDate(), title, body.toString(), metadata, hash, clock.instant()
        );
        notifications.save(notification);
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void sendPaymentProofSubmitted(
            UUID hostId,
            UUID invoiceId,
            UUID proofId,
            String invoiceNumber,
            String roomCode,
            long submittedAmount,
            String matchStatus,
            String mismatchWarning
    ) {
        var now = clock.instant();
        var runDate = LocalDate.ofInstant(now, clock.getZone());
        String roomLabel = roomCode != null && !roomCode.isBlank() ? roomCode : "Phòng";
        String invoiceLabel = invoiceNumber != null && !invoiceNumber.isBlank() ? invoiceNumber : invoiceId.toString();
        String title = "Biên lai chuyển khoản mới - " + roomLabel;
        StringBuilder body = new StringBuilder();
        body.append("Khách thuê vừa gửi biên lai thanh toán hóa đơn ").append(invoiceLabel)
                .append(" số tiền ").append(String.format("%,d", submittedAmount)).append("đ.");
        if (mismatchWarning != null && !mismatchWarning.isBlank()) {
            body.append(" Lưu ý: ").append(mismatchWarning);
        }

        Map<String, Object> metadata = new LinkedHashMap<>();
        metadata.put("proofId", proofId.toString());
        metadata.put("invoiceId", invoiceId.toString());
        metadata.put("invoiceNumber", invoiceLabel);
        metadata.put("roomCode", roomLabel);
        metadata.put("submittedAmount", submittedAmount);
        metadata.put("matchStatus", matchStatus);
        if (mismatchWarning != null && !mismatchWarning.isBlank()) {
            metadata.put("mismatchWarning", mismatchWarning);
        }
        metadata.put("action", "ONE_TAP_APPROVE");
        metadata.put("oneTapApproveUrl", "/api/v1/host/payment-proofs/" + proofId + "/approve");

        HostNotification saved = notifications.save(HostNotification.paymentProofSubmitted(
                hostId, runDate, title, body.toString(), metadata, now
        ));

        HostNotificationItem item = new HostNotificationItem(
                saved.getId(), saved.getType(), saved.getTitle(), saved.getBody(),
                saved.getMetadata(), saved.getRunDate(), saved.isRead(), saved.getCreatedAt()
        );
        if (sseService != null) {
            sseService.dispatch(hostId, "payment-proof-submitted", item);
        }
    }

    private static String computeHash(AutoDraftHostSummary summary) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            String raw = summary.runDate() + "|" + summary.createdCount()
                    + "|" + String.join(",", summary.waitingMeterRooms())
                    + "|" + String.join(",", summary.errorRooms())
                    + "|" + String.join(",", summary.expiredContracts());
            return HexFormat.of().formatHex(md.digest(raw.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
