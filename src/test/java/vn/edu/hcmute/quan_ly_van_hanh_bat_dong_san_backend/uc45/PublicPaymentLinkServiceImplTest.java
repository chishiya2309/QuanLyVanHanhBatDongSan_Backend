package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.uc45;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.ObjectMapper;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.InvoicePaymentLink;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.PaymentInstructions;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.provisional.security.ProvisionalAccess;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.InvoicePaymentLinkRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.InvoiceQueryRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.InvoiceQueryRepository.DetailRow;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.PaymentProofRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.InvoiceIssuanceService.CustomerSummary;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.InvoiceIssuanceService.Snapshot;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.PaymentProofService;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.PaymentQRService;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl.PaymentQRServiceImpl;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl.PublicPaymentLinkServiceImpl;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.validation.ImageMagicBytesValidator;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PublicPaymentLinkServiceImplTest {

    @Mock private InvoicePaymentLinkRepository linkRepository;
    @Mock private InvoiceQueryRepository invoiceRepository;
    @Mock private PaymentProofRepository proofRepository;
    @Mock private PaymentProofService paymentProofService;
    @Mock private ProvisionalAccess access;

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final PaymentQRService paymentQRService = new PaymentQRServiceImpl();
    private final Clock clock = Clock.fixed(Instant.parse("2026-12-01T10:00:00Z"), ZoneOffset.UTC);

    private PublicPaymentLinkServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new PublicPaymentLinkServiceImpl(
                linkRepository, invoiceRepository, proofRepository,
                paymentProofService, paymentQRService, access, objectMapper, clock
        );
    }

    @Test
    void masksCustomerPiiAndRejectsExpiredOrRateLimitedRequests() throws Exception {
        UUID invoiceId = UUID.randomUUID();
        UUID hostId = UUID.randomUUID();
        String rawToken = "valid-opaque-token";
        String tokenHash = ImageMagicBytesValidator.sha256Hex(rawToken.getBytes(StandardCharsets.UTF_8));
        InvoicePaymentLink activeLink = InvoicePaymentLink.create(
                invoiceId, hostId, tokenHash, clock.instant().plusSeconds(3600), clock.instant()
        );
        when(linkRepository.findByTokenHash(tokenHash)).thenReturn(Optional.of(activeLink));

        Snapshot snapshot = new Snapshot(
                2_000_000L,
                List.of(),
                new PaymentInstructions(UUID.randomUUID(), 1L, true, true, null,
                        new PaymentInstructions.BankRecipient(UUID.randomUUID(), "MB", "MB", "MBBank", "0123456789", "HOST")),
                "970422",
                "P101",
                "Nhà trọ A",
                invoiceId,
                "HD045",
                clock.instant(),
                UUID.randomUUID(),
                null,
                null,
                null,
                null,
                null,
                null,
                new CustomerSummary(UUID.randomUUID(), "Nguyễn Văn An", "0909123456", "an@example.com"),
                null, null, null, null, null, null, null, null
        );
        DetailRow row = mock(DetailRow.class);
        when(row.getLifecycle()).thenReturn("ISSUED");
        when(row.getSnapshot()).thenReturn(objectMapper.writeValueAsString(snapshot));
        when(row.getNumber()).thenReturn("HD045");
        when(row.getPaymentReference()).thenReturn("P101 HD045");

        when(invoiceRepository.findDetail(invoiceId, hostId, null)).thenReturn(Optional.of(row));
        when(invoiceRepository.findPaymentHistory(invoiceId, hostId, null)).thenReturn(List.of());
        when(proofRepository.findFirstByInvoiceIdAndStatusOrderByCreatedAtDesc(eq(invoiceId), any()))
                .thenReturn(Optional.empty());

        var view = service.getPaymentView(rawToken);
        assertEquals("Nguyễn V*** An", view.maskedCustomerName());
        assertEquals("READY", view.transfer().status());

        // Expired token
        String expiredRaw = "expired-token";
        String expiredHash = ImageMagicBytesValidator.sha256Hex(expiredRaw.getBytes(StandardCharsets.UTF_8));
        InvoicePaymentLink expiredLink = InvoicePaymentLink.create(
                invoiceId, hostId, expiredHash, clock.instant().minusSeconds(10), clock.instant().minusSeconds(100)
        );
        when(linkRepository.findByTokenHash(expiredHash)).thenReturn(Optional.of(expiredLink));
        ResponseStatusException gone = assertThrows(ResponseStatusException.class,
                () -> service.getPaymentView(expiredRaw));
        assertEquals(410, gone.getStatusCode().value());

        // Rate limit after 10 uploads
        MockMultipartFile file = new MockMultipartFile("file", "a.png", "image/png", new byte[]{1, 2, 3});
        when(paymentProofService.submitProof(any(), any(), any(), any(), any(), anyBoolean(), anyBoolean()))
                .thenReturn(new PaymentProofService.SubmitProofResult("SUBMITTED", false, "OK", UUID.randomUUID(), null, null, null));
        for (int i = 0; i < 10; i++) {
            service.submitProof(rawToken, "1.2.3.4", file, null, false, false);
        }
        ResponseStatusException limited = assertThrows(ResponseStatusException.class,
                () -> service.submitProof(rawToken, "1.2.3.4", file, null, false, false));
        assertEquals(429, limited.getStatusCode().value());
    }
}
