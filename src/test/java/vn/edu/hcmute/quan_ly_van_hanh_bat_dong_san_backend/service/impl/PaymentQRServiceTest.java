package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl;

import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.InvoiceIssuanceService;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.PaymentQRService;

import com.google.zxing.BinaryBitmap;
import com.google.zxing.client.j2se.BufferedImageLuminanceSource;
import com.google.zxing.common.HybridBinarizer;
import com.google.zxing.qrcode.QRCodeReader;
import org.junit.jupiter.api.Test;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.PaymentInstructions;

import javax.imageio.ImageIO;
import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.util.Base64;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class PaymentQRServiceTest {
    private final PaymentQRService service = new PaymentQRServiceImpl();
    private final UUID invoice = UUID.randomUUID();

    @Test void payloadMatchesPublishedVietQrExample() {
        assertEquals("00020101021238560010A0000007270126000697041501121133666688880208QRIBFTTA"
                + "53037045405790005802VN62220818Ung Ho Quy Vac Xin63043ACF",
            PaymentQRServiceImpl.payload("970415", "113366668888", "79000", "Ung Ho Quy Vac Xin"));
    }

    @Test void imageEncodesOnlyOutstandingAmountAndKeepsAccountLeadingZeros() throws Exception {
        var transfer = service.transfer(invoice, "ISSUED", snapshot("970422", true), "INV001", BigDecimal.valueOf(2_500_000));
        assertEquals("READY", transfer.status());
        var image = ImageIO.read(new ByteArrayInputStream(Base64.getDecoder().decode(transfer.png())));
        var bitmap = new BinaryBitmap(new HybridBinarizer(new BufferedImageLuminanceSource(image)));
        String decoded = new QRCodeReader().decode(bitmap).getText();
        assertEquals(PaymentQRServiceImpl.payload("970422", "0123456789", "2500000", "INV001"), decoded);
        assertTrue(decoded.contains("01100123456789"));
        assertTrue(decoded.contains("54072500000"));
    }

    @Test void disabledTransfersAndImageFailurePreserveExpectedBehavior() {
        var amount = BigDecimal.valueOf(500);
        assertEquals("DRAFT", service.transfer(invoice, "DRAFT", null, null, null).status());
        assertEquals("MISSING_INSTRUCTIONS", service.transfer(invoice, "ISSUED", null, null, null).status());
        assertEquals("SETTLED", service.transfer(invoice, "ISSUED", snapshot("970422", true), "INV001", BigDecimal.ZERO).status());
        assertEquals("CASH_ONLY", service.transfer(invoice, "ISSUED", snapshot(null, false), "INV001", amount).status());
        var fallback = service.transfer(invoice, "ISSUED", snapshot(null, true), "INV001", amount);
        assertEquals("QR_UNAVAILABLE", fallback.status());
        assertEquals("0123456789", fallback.accountNumber());
        assertEquals("INV001", fallback.reference());
        assertEquals(amount, fallback.amount());
        assertNull(fallback.png());
    }

    private InvoiceIssuanceService.Snapshot snapshot(String bin, boolean transfer) {
        var bank = new PaymentInstructions.BankRecipient(UUID.randomUUID(), "Bank", "MB", "MB", "0123456789", "NGUYEN VAN A");
        var instructions = new PaymentInstructions(UUID.randomUUID(), 0, !transfer, transfer, null, transfer ? bank : null);
        return new InvoiceIssuanceService.Snapshot(3_500_000, List.of(), instructions, bin, "P101", "Building");
    }
}
