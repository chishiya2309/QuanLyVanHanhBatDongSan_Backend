package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.ObjectMapper;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AccountRole;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.PaymentProof;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.PaymentProof.MatchStatus;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.PaymentProof.OcrStatus;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.PaymentProof.ProofStatus;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.provisional.security.ProvisionalAccess;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.InvoiceQueryRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.InvoiceQueryRepository.DetailRow;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.InvoiceQueryRepository.PaymentRow;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.PaymentProofRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.HostNotificationService;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.InvoiceIssuanceService.Snapshot;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.PaymentProofService;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.PaymentProofStorageService;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.PaymentQRService;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.ReceiptOcrService;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.ReceiptOcrService.OcrReceiptResult;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.validation.ImageMagicBytesValidator;

import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class PaymentProofServiceImpl implements PaymentProofService {

    static final String MSG_INVOICE_UNAVAILABLE = "Hóa đơn này đã hoàn tất thanh toán hoặc không còn hiệu lực";
    static final String MSG_NO_HOST_BANK = "Chủ trọ chưa cập nhật tài khoản ngân hàng nhận chuyển khoản. Vui lòng liên hệ trực tiếp chủ trọ";
    static final String MSG_DUPLICATE_PROOF = "Biên lai này đã được sử dụng cho một giao dịch trước đó. Vui lòng kiểm tra lại";
    static final String MSG_PENDING_EXISTS = "Hóa đơn đang có biên lai chờ chủ trọ xác nhận. Vui lòng chọn gửi lại biên lai khác nếu bạn tải nhầm ảnh.";
    static final String MSG_SUBMIT_SUCCESS = "Đã gửi biên lai thành công! Chủ trọ sẽ xác nhận trong giây lát";

    private final InvoiceQueryRepository invoiceRepository;
    private final PaymentProofRepository proofRepository;
    private final ProvisionalAccess access;
    private final PaymentQRService paymentQRService;
    private final PaymentProofStorageService storageService;
    private final ReceiptOcrService ocrService;
    private final HostNotificationService hostNotificationService;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    @Override
    @Transactional(readOnly = true)
    public PaymentQRService.Transfer generateDynamicQr(UUID invoiceId, BigDecimal customAmount) {
        var actor = access.require(AccountRole.CUSTOMER);
        return generateDynamicQr(invoiceId, actor.hostId(), actor.customerId(), customAmount);
    }

    @Override
    @Transactional(readOnly = true)
    public PaymentQRService.Transfer generateDynamicQr(UUID invoiceId, UUID hostId, UUID customerId, BigDecimal customAmount) {
        InvoiceContext context = loadValidTransferContext(invoiceId, hostId, customerId);
        BigDecimal targetAmount = resolveTargetAmount(customAmount, context.remaining());
        PaymentQRService.Transfer transfer = paymentQRService.transfer(
                invoiceId,
                context.row().getLifecycle(),
                context.snapshot(),
                context.row().getPaymentReference(),
                targetAmount
        );
        if ("MISSING_INSTRUCTIONS".equals(transfer.status()) || "CASH_ONLY".equals(transfer.status())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, MSG_NO_HOST_BANK);
        }
        return transfer;
    }

    @Override
    @Transactional
    public SubmitProofResult submitProof(
            UUID invoiceId,
            MultipartFile file,
            BigDecimal expectedAmount,
            boolean confirmMismatch,
            boolean replacePending
    ) {
        var actor = access.require(AccountRole.CUSTOMER);
        return submitProof(invoiceId, actor.hostId(), actor.customerId(), file, expectedAmount, confirmMismatch, replacePending);
    }

    @Override
    @Transactional
    public SubmitProofResult submitProof(
            UUID invoiceId,
            UUID hostId,
            UUID customerId,
            MultipartFile file,
            BigDecimal expectedAmount,
            boolean confirmMismatch,
            boolean replacePending
    ) {
        InvoiceContext context = loadValidTransferContext(invoiceId, hostId, customerId);
        BigDecimal targetAmount = resolveTargetAmount(expectedAmount, context.remaining());

        var validatedImage = ImageMagicBytesValidator.validate(file);
        if (proofRepository.existsActiveByFileHash(validatedImage.sha256())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, MSG_DUPLICATE_PROOF);
        }

        var existingPending = proofRepository
                .findFirstByInvoiceIdAndStatusOrderByCreatedAtDesc(invoiceId, ProofStatus.PENDING_HOST_APPROVAL)
                .orElse(null);
        if (existingPending != null && !replacePending) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, MSG_PENDING_EXISTS);
        }
        if (replacePending && (existingPending == null || existingPending.getSubmittedAmount() != targetAmount.longValue())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Thông tin biên lai đang chờ đã thay đổi. Vui lòng tải lại hóa đơn.");
        }

        OcrReceiptResult ocr = ocrService.extract(validatedImage.bytes(), validatedImage.contentType());
        if (ocr.referenceCode() != null && !ocr.referenceCode().isBlank()
                && proofRepository.existsActiveByBankTransactionRef(ocr.referenceCode())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, MSG_DUPLICATE_PROOF);
        }

        MatchEvaluation match = evaluateMatch(ocr, targetAmount.longValue(), context);
        if (match.requiresConfirmation() && !confirmMismatch) {
            return new SubmitProofResult(
                    "MISMATCH_WARNING",
                    true,
                    match.warningMessage(),
                    null,
                    match.matchStatus(),
                    match.warningMessage(),
                    toOcrSummary(ocr)
            );
        }

        String storageKey = storageService.upload(
                hostId,
                invoiceId,
                validatedImage.bytes(),
                validatedImage.extension(),
                validatedImage.contentType()
        );

        UUID resolvedCustomerId = customerId != null
                ? customerId
                : invoiceRepository.findCustomerIdByInvoiceId(invoiceId).orElse(null);

        UUID newProofId = UUID.randomUUID();
        var now = clock.instant();
        PaymentProof saved;
        try {
            PaymentProof proof = PaymentProof.submit(
                    newProofId,
                    invoiceId,
                    hostId,
                    resolvedCustomerId,
                    targetAmount.longValue(),
                    storageKey,
                    validatedImage.sha256(),
                    ocr.referenceCode(),
                    ocr.status(),
                    ocr.extractedAmount(),
                    ocr.receiverAccount(),
                    ocr.transferContent(),
                    ocr.rawText(),
                    match.matchStatus(),
                    confirmMismatch && match.requiresConfirmation(),
                    match.warningMessage(),
                    now
            );
            saved = proofRepository.saveAndFlush(proof);
            if (existingPending != null && replacePending) {
                existingPending.markReplaced(newProofId, now);
                proofRepository.saveAndFlush(existingPending);
            }
        } catch (DataIntegrityViolationException ex) {
            storageService.deleteIfExists(storageKey);
            throw new ResponseStatusException(HttpStatus.CONFLICT, MSG_DUPLICATE_PROOF);
        } catch (RuntimeException ex) {
            storageService.deleteIfExists(storageKey);
            throw ex;
        }

        hostNotificationService.sendPaymentProofSubmitted(
                hostId,
                invoiceId,
                saved.getId(),
                context.row().getNumber(),
                context.row().getRoomCode(),
                saved.getSubmittedAmount(),
                saved.getMatchStatus().name(),
                saved.getMismatchDetail()
        );

        return new SubmitProofResult(
                "SUBMITTED",
                false,
                MSG_SUBMIT_SUCCESS,
                saved.getId(),
                saved.getMatchStatus(),
                saved.getMismatchDetail(),
                toOcrSummary(ocr)
        );
    }

    private InvoiceContext loadValidTransferContext(UUID invoiceId, UUID hostId, UUID customerId) {
        DetailRow row = invoiceRepository.findDetail(invoiceId, hostId, customerId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy hóa đơn."));

        if (!"ISSUED".equals(row.getLifecycle()) || row.getSnapshot() == null || row.getSnapshot().isBlank()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, MSG_INVOICE_UNAVAILABLE);
        }

        Snapshot snapshot = parseSnapshot(row.getSnapshot());
        List<PaymentRow> payments = invoiceRepository.findPaymentHistory(invoiceId, hostId, customerId);
        BigDecimal paid = payments.stream()
                .filter(p -> "CONFIRMED".equals(p.getStatus()))
                .map(PaymentRow::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        BigDecimal remaining = BigDecimal.valueOf(snapshot.total()).subtract(paid).max(BigDecimal.ZERO);
        if (remaining.signum() <= 0) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, MSG_INVOICE_UNAVAILABLE);
        }

        var instructions = snapshot.instructions();
        if (instructions == null || !instructions.allowTransfer() || instructions.bankRecipient() == null
                || isBlank(instructions.bankRecipient().accountNumber())
                || isBlank(instructions.bankRecipient().bankName())
                || isBlank(instructions.bankRecipient().accountHolder())
                || isBlank(row.getPaymentReference())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, MSG_NO_HOST_BANK);
        }

        return new InvoiceContext(row, snapshot, remaining);
    }

    private BigDecimal resolveTargetAmount(BigDecimal requestedAmount, BigDecimal remaining) {
        if (requestedAmount == null) {
            return remaining;
        }
        if (requestedAmount.signum() <= 0 || requestedAmount.compareTo(remaining) > 0) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Số tiền thanh toán phải lớn hơn 0 và không vượt quá dư nợ hiện tại."
            );
        }
        return requestedAmount;
    }

    private MatchEvaluation evaluateMatch(OcrReceiptResult ocr, long expectedAmount, InvoiceContext context) {
        if (ocr.status() == OcrStatus.OCR_UNAVAILABLE) {
            return new MatchEvaluation(MatchStatus.NEEDS_MANUAL_CHECK, false, null);
        }
        if (ocr.status() == OcrStatus.UNREADABLE) {
            return new MatchEvaluation(
                    MatchStatus.NEEDS_REVIEW,
                    true,
                    "Ảnh biên lai bị mờ hoặc không đọc được thông tin giao dịch. Bạn vẫn muốn gửi cho chủ trọ kiểm tra chứ?"
            );
        }

        List<String> mismatches = new ArrayList<>();
        if (ocr.extractedAmount() == null) {
            mismatches.add("không nhận diện được số tiền chuyển");
        } else if (ocr.extractedAmount() != expectedAmount) {
            long diff = Math.abs(ocr.extractedAmount() - expectedAmount);
            mismatches.add(String.format(
                    "số tiền trên ảnh là %sđ, lệch %sđ so với số tiền cần thanh toán (%sđ)",
                    formatVnd(ocr.extractedAmount()),
                    formatVnd(diff),
                    formatVnd(expectedAmount)
            ));
        }

        String expectedAccount = context.snapshot().instructions().bankRecipient().accountNumber();
        if (ocr.receiverAccount() != null && !ocr.receiverAccount().isBlank()
                && !normalizeDigits(ocr.receiverAccount()).equals(normalizeDigits(expectedAccount))) {
            mismatches.add("số tài khoản nhận trên ảnh không khớp tài khoản chủ trọ");
        }

        String expectedRef = context.row().getPaymentReference();
        if (ocr.transferContent() != null && !ocr.transferContent().isBlank()
                && !ocr.transferContent().toUpperCase(Locale.ROOT).contains(expectedRef.toUpperCase(Locale.ROOT))) {
            mismatches.add("nội dung chuyển khoản thiếu mã tham chiếu " + expectedRef);
        }

        if (mismatches.isEmpty()) {
            return new MatchEvaluation(MatchStatus.EXACT_MATCH, false, null);
        }

        String detail = "Hệ thống phát hiện: " + String.join("; ", mismatches)
                + ". Bạn vẫn muốn gửi cho chủ trọ kiểm tra chứ?";
        return new MatchEvaluation(MatchStatus.NEEDS_REVIEW, true, detail);
    }

    private Snapshot parseSnapshot(String rawSnapshot) {
        try {
            return objectMapper.readValue(rawSnapshot, Snapshot.class);
        } catch (Exception ex) {
            log.error("Failed to parse invoice issued_snapshot: {}", ex.getMessage());
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Dữ liệu hóa đơn không hợp lệ.");
        }
    }

    private static OcrSummary toOcrSummary(OcrReceiptResult ocr) {
        return new OcrSummary(
                ocr.status(),
                ocr.extractedAmount(),
                ocr.receiverAccount(),
                ocr.transferContent(),
                ocr.referenceCode()
        );
    }

    private static String normalizeDigits(String input) {
        return input == null ? "" : input.replaceAll("[^0-9]", "");
    }

    private static String formatVnd(long amount) {
        return NumberFormat.getInstance(Locale.forLanguageTag("vi-VN")).format(amount);
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private record InvoiceContext(DetailRow row, Snapshot snapshot, BigDecimal remaining) {}

    private record MatchEvaluation(MatchStatus matchStatus, boolean requiresConfirmation, String warningMessage) {}
}
