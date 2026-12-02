package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.ObjectMapper;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AccountRole;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.InvoicePaymentLink;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.PaymentProof.ProofStatus;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.provisional.security.ProvisionalAccess;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.InvoicePaymentLinkRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.InvoiceQueryRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.InvoiceQueryRepository.DetailRow;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.InvoiceQueryRepository.PaymentRow;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.PaymentProofRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.InvoiceIssuanceService.Snapshot;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.PaymentProofService;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.PaymentProofService.SubmitProofResult;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.PaymentQRService;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.PublicPaymentLinkService;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.validation.ImageMagicBytesValidator;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Service
@RequiredArgsConstructor
@Slf4j
public class PublicPaymentLinkServiceImpl implements PublicPaymentLinkService {

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();
    private static final Duration DEFAULT_LINK_TTL = Duration.ofDays(30);
    private static final Duration RATE_LIMIT_WINDOW = Duration.ofMinutes(1);
    private static final int MAX_UPLOADS_PER_WINDOW = 10;

    private final InvoicePaymentLinkRepository linkRepository;
    private final InvoiceQueryRepository invoiceRepository;
    private final PaymentProofRepository proofRepository;
    private final PaymentProofService paymentProofService;
    private final PaymentQRService paymentQRService;
    private final ProvisionalAccess access;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    private final ConcurrentHashMap<String, RateBucket> uploadRateBuckets = new ConcurrentHashMap<>();

    @Override
    @Transactional
    public CreatedLink createLink(UUID invoiceId) {
        var actor = access.require(AccountRole.HOST);
        DetailRow row = invoiceRepository.findDetail(invoiceId, actor.hostId(), null)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy hóa đơn."));
        if (!"ISSUED".equals(row.getLifecycle())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, PaymentProofServiceImpl.MSG_INVOICE_UNAVAILABLE);
        }

        byte[] tokenBytes = new byte[32]; // 256-bit opaque token
        SECURE_RANDOM.nextBytes(tokenBytes);
        String rawToken = Base64.getUrlEncoder().withoutPadding().encodeToString(tokenBytes);
        String tokenHash = ImageMagicBytesValidator.sha256Hex(rawToken.getBytes(StandardCharsets.UTF_8));

        Instant now = clock.instant();
        Instant expiresAt = now.plus(DEFAULT_LINK_TTL);
        InvoicePaymentLink saved = linkRepository.save(
                InvoicePaymentLink.create(invoiceId, actor.hostId(), tokenHash, expiresAt, now)
        );
        return new CreatedLink(saved.getId(), rawToken, saved.getExpiresAt().toString());
    }

    @Override
    @Transactional(readOnly = true)
    public PublicInvoiceView getPaymentView(String rawToken) {
        InvoicePaymentLink link = resolveActiveLink(rawToken);
        DetailRow row = invoiceRepository.findDetail(link.getInvoiceId(), link.getHostId(), null)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Liên kết thanh toán không hợp lệ."));

        if (!"ISSUED".equals(row.getLifecycle()) || row.getSnapshot() == null) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, PaymentProofServiceImpl.MSG_INVOICE_UNAVAILABLE);
        }

        Snapshot snapshot = parseSnapshot(row.getSnapshot());
        List<PaymentRow> payments = invoiceRepository.findPaymentHistory(link.getInvoiceId(), link.getHostId(), null);
        BigDecimal total = BigDecimal.valueOf(snapshot.total());
        BigDecimal paid = payments.stream()
                .filter(p -> "CONFIRMED".equals(p.getStatus()))
                .map(PaymentRow::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal remaining = total.subtract(paid).max(BigDecimal.ZERO);

        if (remaining.signum() <= 0) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, PaymentProofServiceImpl.MSG_INVOICE_UNAVAILABLE);
        }

        var pendingProof = proofRepository
                .findFirstByInvoiceIdAndStatusOrderByCreatedAtDesc(link.getInvoiceId(), ProofStatus.PENDING_HOST_APPROVAL)
                .orElse(null);

        var transfer = paymentQRService.transfer(
                link.getInvoiceId(),
                row.getLifecycle(),
                snapshot,
                row.getPaymentReference(),
                remaining
        );

        String customerName = snapshot.customer() != null ? snapshot.customer().fullName() : row.getCustomerName();
        return new PublicInvoiceView(
                row.getNumber(),
                snapshot.roomCode() != null ? snapshot.roomCode() : row.getRoomCode(),
                snapshot.buildingName() != null ? snapshot.buildingName() : row.getBuildingName(),
                maskName(customerName),
                row.getFromDate(),
                row.getToDate(),
                row.getDueDate(),
                total,
                paid,
                remaining,
                pendingProof != null ? "PENDING_CONFIRMATION" : "AWAITING_PAYMENT",
                pendingProof != null ? "Đang chờ chủ trọ xác nhận" : null,
                pendingProof != null ? pendingProof.getSubmittedAmount() : null,
                transfer
        );
    }

    @Override
    @Transactional(readOnly = true)
    public PaymentQRService.Transfer generateDynamicQr(String rawToken, BigDecimal customAmount) {
        InvoicePaymentLink link = resolveActiveLink(rawToken);
        return paymentProofService.generateDynamicQr(link.getInvoiceId(), link.getHostId(), null, customAmount);
    }

    @Override
    @Transactional
    public SubmitProofResult submitProof(
            String rawToken,
            String clientIp,
            MultipartFile file,
            BigDecimal expectedAmount,
            boolean confirmMismatch,
            boolean replacePending
    ) {
        InvoicePaymentLink link = resolveActiveLink(rawToken);
        enforceRateLimit(clientIp, link.getTokenHash());
        return paymentProofService.submitProof(
                link.getInvoiceId(),
                link.getHostId(),
                null,
                file,
                expectedAmount,
                confirmMismatch,
                replacePending
        );
    }

    private InvoicePaymentLink resolveActiveLink(String rawToken) {
        if (rawToken == null || rawToken.isBlank()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Liên kết thanh toán không hợp lệ.");
        }
        String tokenHash = ImageMagicBytesValidator.sha256Hex(rawToken.strip().getBytes(StandardCharsets.UTF_8));
        InvoicePaymentLink link = linkRepository.findByTokenHash(tokenHash)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Liên kết thanh toán không tồn tại hoặc đã hết hạn."));
        if (!link.isUsable(clock.instant())) {
            throw new ResponseStatusException(HttpStatus.GONE, "Liên kết thanh toán đã hết hạn hoặc bị thu hồi.");
        }
        return link;
    }

    private void enforceRateLimit(String clientIp, String tokenHash) {
        String key = (clientIp == null ? "unknown" : clientIp) + ":" + tokenHash;
        Instant now = clock.instant();
        RateBucket bucket = uploadRateBuckets.compute(key, (_, existing) -> {
            if (existing == null || now.isAfter(existing.windowStart().plus(RATE_LIMIT_WINDOW))) {
                return new RateBucket(now, 1);
            }
            return new RateBucket(existing.windowStart(), existing.count() + 1);
        });
        if (bucket.count() > MAX_UPLOADS_PER_WINDOW) {
            throw new ResponseStatusException(
                    HttpStatus.TOO_MANY_REQUESTS,
                    "Bạn đã gửi quá nhiều yêu cầu trong thời gian ngắn. Vui lòng thử lại sau ít phút."
            );
        }
    }

    static String maskName(String fullName) {
        if (fullName == null || fullName.isBlank()) {
            return "Khách thuê";
        }
        String[] parts = fullName.trim().split("\\s+");
        if (parts.length == 1) {
            return parts[0].charAt(0) + "***";
        }
        StringBuilder sb = new StringBuilder(parts[0]);
        for (int i = 1; i < parts.length - 1; i++) {
            sb.append(' ').append(parts[i].charAt(0)).append("***");
        }
        sb.append(' ').append(parts[parts.length - 1]);
        return sb.toString();
    }

    private Snapshot parseSnapshot(String rawSnapshot) {
        try {
            return objectMapper.readValue(rawSnapshot, Snapshot.class);
        } catch (Exception ex) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Dữ liệu hóa đơn không hợp lệ.");
        }
    }

    private record RateBucket(Instant windowStart, int count) {}
}
