package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.client.j2se.MatrixToImageWriter;
import com.google.zxing.qrcode.QRCodeWriter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.InvoiceIssuanceService;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.PaymentQRService;

import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

@Service
@Slf4j
public class PaymentQRServiceImpl implements PaymentQRService {
    private static final String MSG_DRAFT = "Hóa đơn đang ở trạng thái bản nháp, chưa phát hành chính thức để thanh toán.";
    private static final String MSG_SETTLED = "Hóa đơn đã được thanh toán đầy đủ.";
    private static final String MSG_CASH_ONLY = "Hóa đơn áp dụng phương thức thanh toán tiền mặt. Vui lòng thanh toán trực tiếp cho Chủ nhà.";
    private static final String MSG_MISSING = "Chưa có thông tin chuyển khoản hợp lệ. Vui lòng liên hệ Chủ nhà.";
    private static final String MSG_QR_UNAVAILABLE = "Không thể tạo ảnh mã QR lúc này, vui lòng chuyển khoản thủ công theo thông tin bên dưới.";
    private static final String MSG_READY = "Quét mã QR hoặc chuyển khoản thủ công theo thông tin thụ hưởng và nội dung bên dưới.";

    @Override
    public Transfer transfer(UUID invoice, String lifecycle, InvoiceIssuanceService.Snapshot snapshot,
                             String reference, BigDecimal remaining) {
        if ("DRAFT".equals(lifecycle)) return unavailable("DRAFT", MSG_DRAFT);
        if (snapshot == null) {
            log.warn("Missing issued snapshot for invoice {}", invoice);
            return unavailable("MISSING_INSTRUCTIONS", MSG_MISSING);
        }
        if (remaining == null || remaining.signum() <= 0) return unavailable("SETTLED", MSG_SETTLED);
        var instructions = snapshot.instructions();
        if (instructions == null) return unavailable("MISSING_INSTRUCTIONS", MSG_MISSING);
        if (!instructions.allowTransfer()) return unavailable("CASH_ONLY", MSG_CASH_ONLY);
        var recipient = instructions.bankRecipient();
        if (recipient == null || blank(recipient.accountNumber()) || blank(recipient.accountHolder())
            || blank(recipient.bankName()) || blank(reference)) {
            log.warn("Missing transfer instructions for invoice {}", invoice);
            return unavailable("MISSING_INSTRUCTIONS", MSG_MISSING);
        }
        String png = null;
        try {
            var payload = payload(snapshot.bankBin(), recipient.accountNumber(), remaining.toPlainString(), reference);
            var matrix = new QRCodeWriter().encode(payload, BarcodeFormat.QR_CODE, 320, 320, Map.of(EncodeHintType.MARGIN, 4));
            var output = new ByteArrayOutputStream();
            MatrixToImageWriter.writeToStream(matrix, "PNG", output);
            png = Base64.getEncoder().encodeToString(output.toByteArray());
        } catch (Exception e) {
            log.warn("Offline QR rendering failed for invoice {}", invoice);
        }
        String status = png == null ? "QR_UNAVAILABLE" : "READY";
        String message = png == null ? MSG_QR_UNAVAILABLE : MSG_READY;
        return new Transfer(status, recipient.bankName(), recipient.accountNumber(),
            recipient.accountHolder(), reference, remaining, png, message);
    }

    static String payload(String bin, String account, String amount, String reference) {
        if (bin == null || !bin.matches("[0-9]{6}") || !account.matches("[A-Za-z0-9]{1,19}")
            || !amount.matches("[0-9]{1,13}") || !reference.matches("[A-Za-z0-9 ]{1,25}")) {
            throw new IllegalArgumentException("Invalid VietQR field");
        }
        String recipient = field("00", bin) + field("01", account);
        String merchant = field("00", "A000000727") + field("01", recipient) + field("02", "QRIBFTTA");
        String body = "000201010212" + field("38", merchant) + "5303704" + field("54", amount)
            + "5802VN" + field("62", field("08", reference)) + "6304";
        int crc = 0xffff;
        for (byte value : body.getBytes(StandardCharsets.US_ASCII)) {
            crc ^= (value & 0xff) << 8;
            for (int bit = 0; bit < 8; bit++) {
                crc = ((crc << 1) ^ ((crc & 0x8000) == 0 ? 0 : 0x1021)) & 0xffff;
            }
        }
        return body + String.format(Locale.ROOT, "%04X", crc);
    }

    private static String field(String id, String value) {
        return id + String.format(Locale.ROOT, "%02d", value.length()) + value;
    }

    private static boolean blank(String value) {
        return value == null || value.isBlank();
    }

    private Transfer unavailable(String status, String message) {
        return new Transfer(status, null, null, null, null, null, null, message);
    }
}
