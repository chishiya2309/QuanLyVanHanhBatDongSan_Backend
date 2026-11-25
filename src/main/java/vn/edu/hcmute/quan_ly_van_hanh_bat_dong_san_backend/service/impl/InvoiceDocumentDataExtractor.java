package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.ObjectMapper;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.DocumentMessages;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.ResourceNotFoundException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.DocumentData;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.Host;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.TemplateType;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.HostRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.InvoiceQueryRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.InvoiceQueryRepository.DetailRow;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.InvoiceQueryRepository.PaymentRow;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.DocumentDataExtractor;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.InvoiceDraftService;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.InvoiceIssuanceService;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.PaymentQRService;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.VietnameseNumberToWordsConverter;

import java.math.BigDecimal;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.*;

@Slf4j
@Component
@RequiredArgsConstructor
public class InvoiceDocumentDataExtractor implements DocumentDataExtractor {

    private static final ZoneId VN_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final String EMPTY_FALLBACK = "—";
    private static final String CORE_DATA_ERROR =
            "Không thể kết xuất tài liệu do mẫu biểu bị lỗi cấu trúc hoặc thiếu dữ liệu hóa đơn. Vui lòng kiểm tra lại mẫu biểu";

    private static final DecimalFormat CURRENCY_FMT;

    static {
        DecimalFormatSymbols symbols = new DecimalFormatSymbols(Locale.GERMAN);
        CURRENCY_FMT = new DecimalFormat("#,##0", symbols);
    }

    private final InvoiceQueryRepository invoiceQueryRepository;
    private final InvoiceDraftService invoiceDraftService;
    private final PaymentQRService paymentQRService;
    private final HostRepository hostRepository;
    private final ObjectMapper objectMapper;

    @Override
    public boolean supports(TemplateType type) {
        return type == TemplateType.INVOICE;
    }

    @Override
    public DocumentData extract(UUID invoiceId, UUID hostId) {
        DetailRow row = invoiceQueryRepository.findDetail(invoiceId, hostId, null)
                .orElseThrow(() -> new ResourceNotFoundException(DocumentMessages.DOCUMENT_SOURCE_NOT_FOUND));
        List<PaymentRow> payments = invoiceQueryRepository.findPaymentHistory(invoiceId, hostId, null);
        BigDecimal paid = sumConfirmedPayments(payments);

        if ("ISSUED".equals(row.getLifecycle())) {
            InvoiceIssuanceService.Snapshot snapshot = parseSnapshot(row.getSnapshot());
            return extractFromIssued(hostId, row, snapshot, paid, true);
        }
        InvoiceDraftService.Review draftReview = invoiceDraftService.review(invoiceId);
        return extractFromDraft(hostId, row, draftReview, paid);
    }

    public DocumentData extractFromIssued(UUID hostId,
                                          DetailRow row,
                                          InvoiceIssuanceService.Snapshot snapshot,
                                          BigDecimal paidAmount,
                                          boolean embedQr) {
        if (snapshot == null || blank(snapshot.invoiceNumber()) || snapshot.lines() == null || snapshot.total() < 0) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, CORE_DATA_ERROR);
        }

        BigDecimal total = BigDecimal.valueOf(snapshot.total());
        BigDecimal paid = paidAmount == null ? BigDecimal.ZERO : paidAmount;
        BigDecimal remaining = total.subtract(paid).max(BigDecimal.ZERO);
        String paymentStatus = resolvePaymentStatus(total, paid, remaining);

        Map<String, String> values = new LinkedHashMap<>();
        populatePartyValues(values, hostId, row, snapshot);

        values.put("ma_hoa_don", valOrDash(snapshot.invoiceNumber()));
        values.put("ngay_lap", formatInstantDate(snapshot.issuedAt() != null ? snapshot.issuedAt() : row.getIssuedAt()));
        values.put("ky_thanh_toan", formatPeriod(row.getFromDate(), row.getToDate()));
        values.put("han_thanh_toan", formatLocalDate(snapshot.dueDate() != null ? snapshot.dueDate() : row.getDueDate()));
        values.put("tong_tien", formatMoney(total));
        values.put("tong_tien_bang_chu", VietnameseNumberToWordsConverter.convert(total));
        values.put("da_thanh_toan", formatMoney(paid));
        values.put("con_no", formatMoney(remaining));
        values.put("trang_thai_thanh_toan", paymentStatus);
        values.put("ma_thanh_toan", valOrDash(row.getPaymentReference()));
        values.put("noi_dung_thanh_toan", valOrDash(row.getPaymentReference()));

        // Snapshot metadata for UC53 5a cache comparison
        values.put("_paid_amount_raw", paid.toPlainString());
        values.put("_remaining_raw", remaining.toPlainString());
        values.put("_payment_status_code", resolvePaymentStatusCode(total, paid, remaining));

        Map<String, byte[]> images = new LinkedHashMap<>();
        String bankName = EMPTY_FALLBACK;
        String accountNo = EMPTY_FALLBACK;
        String accountHolder = EMPTY_FALLBACK;
        values.put("qr_thanh_toan", "");

        if (snapshot.instructions() != null && snapshot.instructions().bankRecipient() != null) {
            var bank = snapshot.instructions().bankRecipient();
            bankName = valOrDash(bank.bankName());
            accountNo = valOrDash(bank.accountNumber());
            accountHolder = valOrDash(bank.accountHolder());
        }

        if (embedQr && remaining.signum() > 0) {
            PaymentQRService.Transfer transfer = paymentQRService.transfer(
                    row.getId(), row.getLifecycle(), snapshot, row.getPaymentReference(), remaining);
            if ("READY".equals(transfer.status()) && transfer.png() != null && !transfer.png().isBlank()) {
                try {
                    images.put("qr_thanh_toan", Base64.getDecoder().decode(transfer.png()));
                    bankName = valOrDash(transfer.bankName());
                    accountNo = valOrDash(transfer.accountNumber());
                    accountHolder = valOrDash(transfer.accountHolder());
                    values.put("noi_dung_thanh_toan", valOrDash(transfer.reference()));
                } catch (IllegalArgumentException ex) {
                    log.warn("Failed to decode VietQR PNG for invoice {}", row.getId(), ex);
                }
            }
        }

        values.put("ngan_hang_thu_huong", bankName);
        values.put("chu_nha_ngan_hang", bankName);
        values.put("so_tai_khoan", accountNo);
        values.put("chu_nha_stk", accountNo);
        values.put("chu_tai_khoan", accountHolder);
        values.put("chu_nha_chu_tk", accountHolder);

        Map<String, List<Map<String, String>>> tables = new LinkedHashMap<>();
        tables.put("chi_tiet_chi_phi", buildLineRows(snapshot.lines()));

        return DocumentData.builder()
                .type(TemplateType.INVOICE)
                .values(values)
                .tables(tables)
                .images(images)
                .build();
    }

    public DocumentData extractFromDraft(UUID hostId,
                                         DetailRow row,
                                         InvoiceDraftService.Review review,
                                         BigDecimal paidAmount) {
        if (review == null || review.calculation() == null || review.calculation().lines() == null) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, CORE_DATA_ERROR);
        }
        var calc = review.calculation();
        BigDecimal total = calc.total() == null ? BigDecimal.ZERO : BigDecimal.valueOf(calc.total());
        BigDecimal paid = paidAmount == null ? BigDecimal.ZERO : paidAmount;
        BigDecimal remaining = total.subtract(paid).max(BigDecimal.ZERO);

        Map<String, String> values = new LinkedHashMap<>();
        populatePartyValues(values, hostId, row, null);

        values.put("ma_hoa_don", valOrDash(row.getNumber() != null ? row.getNumber() : "BẢN NHÁP"));
        values.put("ngay_lap", formatLocalDate(LocalDate.now(VN_ZONE)));
        values.put("ky_thanh_toan", formatPeriod(row.getFromDate(), row.getToDate()));
        values.put("han_thanh_toan", formatLocalDate(review.dueDate() != null ? review.dueDate() : row.getDueDate()));
        values.put("tong_tien", formatMoney(total));
        values.put("tong_tien_bang_chu", VietnameseNumberToWordsConverter.convert(total));
        values.put("da_thanh_toan", formatMoney(paid));
        values.put("con_no", formatMoney(remaining));
        values.put("trang_thai_thanh_toan", "Bản nháp");
        values.put("ma_thanh_toan", EMPTY_FALLBACK);
        values.put("noi_dung_thanh_toan", "Bản xem trước hóa đơn nháp");
        values.put("qr_thanh_toan", "");
        values.put("ngan_hang_thu_huong", EMPTY_FALLBACK);
        values.put("so_tai_khoan", EMPTY_FALLBACK);
        values.put("chu_tai_khoan", EMPTY_FALLBACK);

        List<InvoiceIssuanceService.Line> lines = calc.lines().stream()
                .map(InvoiceDraftService.Line::value)
                .toList();

        Map<String, List<Map<String, String>>> tables = new LinkedHashMap<>();
        tables.put("chi_tiet_chi_phi", buildLineRows(lines));

        return DocumentData.builder()
                .type(TemplateType.INVOICE)
                .values(values)
                .tables(tables)
                .images(Collections.emptyMap())
                .build();
    }

    public static BigDecimal sumConfirmedPayments(List<PaymentRow> payments) {
        if (payments == null || payments.isEmpty()) return BigDecimal.ZERO;
        return payments.stream()
                .filter(p -> "CONFIRMED".equals(p.getStatus()) && p.getAmount() != null)
                .map(PaymentRow::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    public static String resolvePaymentStatusCode(BigDecimal total, BigDecimal paid, BigDecimal remaining) {
        if (total.signum() == 0 || remaining.signum() == 0) return "PAID";
        if (paid.signum() == 0) return "UNPAID";
        return "PARTIALLY_PAID";
    }

    private static String resolvePaymentStatus(BigDecimal total, BigDecimal paid, BigDecimal remaining) {
        return switch (resolvePaymentStatusCode(total, paid, remaining)) {
            case "PAID" -> "Đã tất toán";
            case "PARTIALLY_PAID" -> "Thanh toán một phần";
            default -> "Chưa thanh toán";
        };
    }

    private void populatePartyValues(Map<String, String> values,
                                     UUID hostId,
                                     DetailRow row,
                                     InvoiceIssuanceService.Snapshot snapshot) {
        Host host = hostRepository.findById(hostId).orElse(null);

        String hostName = snapshot != null && snapshot.host() != null && !blank(snapshot.host().businessName())
                ? snapshot.host().businessName()
                : (host != null ? host.getBusinessName() : null);
        String hostPhone = snapshot != null && snapshot.host() != null && !blank(snapshot.host().businessPhone())
                ? snapshot.host().businessPhone()
                : (host != null ? host.getBusinessPhone() : null);
        String hostEmail = snapshot != null && snapshot.host() != null && !blank(snapshot.host().businessEmail())
                ? snapshot.host().businessEmail()
                : (host != null ? host.getBusinessEmail() : null);

        values.put("chu_nha_ten", valOrDash(hostName));
        values.put("chu_nha_sdt", valOrDash(hostPhone));
        values.put("chu_nha_email", valOrDash(hostEmail));
        values.put("chu_nha_cccd", EMPTY_FALLBACK);
        values.put("chu_nha_cccd_ngay_cap", EMPTY_FALLBACK);
        values.put("chu_nha_dia_chi", snapshot != null && snapshot.building() != null
                ? valOrDash(snapshot.building().address()) : EMPTY_FALLBACK);

        String customerName = snapshot != null && snapshot.customer() != null && !blank(snapshot.customer().fullName())
                ? snapshot.customer().fullName()
                : row.getCustomerName();
        String customerPhone = snapshot != null && snapshot.customer() != null ? snapshot.customer().phone() : null;
        String customerEmail = snapshot != null && snapshot.customer() != null ? snapshot.customer().email() : null;

        values.put("khach_thue_ten", valOrDash(customerName));
        values.put("khach_thue_sdt", valOrDash(customerPhone));
        values.put("khach_thue_email", valOrDash(customerEmail));
        values.put("khach_thue_cccd", EMPTY_FALLBACK);
        values.put("khach_thue_cccd_ngay_cap", EMPTY_FALLBACK);
        values.put("khach_thue_cccd_noi_cap", EMPTY_FALLBACK);
        values.put("khach_thue_dia_chi", EMPTY_FALLBACK);

        String roomCode = snapshot != null && !blank(snapshot.roomCode()) ? snapshot.roomCode() : row.getRoomCode();
        String buildingName = snapshot != null && !blank(snapshot.buildingName()) ? snapshot.buildingName() : row.getBuildingName();
        String buildingAddr = snapshot != null && snapshot.building() != null ? snapshot.building().address() : null;

        values.put("phong_so", valOrDash(roomCode));
        values.put("tang", EMPTY_FALLBACK);
        values.put("dien_tich", EMPTY_FALLBACK);
        values.put("toa_nha_ten", valOrDash(buildingName));
        values.put("toa_nha_dia_chi", valOrDash(buildingAddr));
    }

    private List<Map<String, String>> buildLineRows(List<InvoiceIssuanceService.Line> lines) {
        List<Map<String, String>> rows = new ArrayList<>();
        int stt = 1;
        for (InvoiceIssuanceService.Line line : lines) {
            Map<String, String> item = new LinkedHashMap<>();
            item.put("stt", String.valueOf(stt++));
            item.put("ten_khoan_phi", valOrDash(line.name()));
            item.put("dien_giai_phi", formatBasis(line.basis()));
            item.put("so_luong", line.quantity() != null ? line.quantity().stripTrailingZeros().toPlainString() : EMPTY_FALLBACK);
            item.put("don_gia", line.unitPrice() != null ? formatMoney(line.unitPrice()) : EMPTY_FALLBACK);
            item.put("thanh_tien", line.amount() != null ? formatMoney(BigDecimal.valueOf(line.amount())) : EMPTY_FALLBACK);
            rows.add(item);
        }
        return rows;
    }

    private String formatBasis(Object basis) {
        if (basis == null) return EMPTY_FALLBACK;
        if (basis instanceof String s) return valOrDash(s);
        if (basis instanceof Map<?, ?> map) {
            Object start = map.get("startIndex") != null ? map.get("startIndex") : map.get("start_index");
            Object end = map.get("endIndex") != null ? map.get("endIndex") : map.get("end_index");
            Object consumption = map.get("consumption");
            if (start != null && end != null) {
                String cons = consumption != null ? " (tiêu thụ " + consumption + ")" : "";
                return "Chỉ số: " + start + " -> " + end + cons;
            }
            if (map.get("description") != null) return String.valueOf(map.get("description"));
            if (map.get("reason") != null) return String.valueOf(map.get("reason"));
        }
        return valOrDash(String.valueOf(basis));
    }

    private InvoiceIssuanceService.Snapshot parseSnapshot(String raw) {
        if (blank(raw)) return null;
        try {
            return objectMapper.readValue(raw, InvoiceIssuanceService.Snapshot.class);
        } catch (RuntimeException ex) {
            log.warn("Failed to parse issued_snapshot JSON for export", ex);
            return null;
        }
    }

    private static String formatMoney(BigDecimal amount) {
        return amount == null ? EMPTY_FALLBACK : CURRENCY_FMT.format(amount);
    }

    private static String formatLocalDate(LocalDate date) {
        return date == null ? EMPTY_FALLBACK : DATE_FMT.format(date);
    }

    private static String formatInstantDate(Instant instant) {
        return instant == null ? EMPTY_FALLBACK : DATE_FMT.format(instant.atZone(VN_ZONE).toLocalDate());
    }

    private static String formatPeriod(LocalDate from, LocalDate to) {
        if (from == null || to == null) return EMPTY_FALLBACK;
        return DATE_FMT.format(from) + " - " + DATE_FMT.format(to);
    }

    private static String valOrDash(String value) {
        return blank(value) ? EMPTY_FALLBACK : value.strip();
    }

    private static boolean blank(String value) {
        return value == null || value.isBlank();
    }
}
