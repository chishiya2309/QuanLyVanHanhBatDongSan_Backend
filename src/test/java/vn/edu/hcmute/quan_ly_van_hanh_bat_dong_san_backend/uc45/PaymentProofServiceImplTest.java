package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.uc45;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.ObjectMapper;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AccountRole;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.PaymentProof;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.PaymentProof.MatchStatus;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.PaymentProof.OcrStatus;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.PaymentProof.ProofStatus;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.PaymentInstructions;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.provisional.security.ProvisionalAccess;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.InvoiceQueryRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.InvoiceQueryRepository.DetailRow;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.PaymentProofRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.HostNotificationService;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.InvoiceIssuanceService.Snapshot;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.PaymentProofStorageService;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.PaymentQRService;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.ReceiptOcrService;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.ReceiptOcrService.OcrReceiptResult;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl.PaymentProofServiceImpl;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl.PaymentQRServiceImpl;

import java.math.BigDecimal;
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
class PaymentProofServiceImplTest {

    @Mock private InvoiceQueryRepository invoiceRepository;
    @Mock private PaymentProofRepository proofRepository;
    @Mock private ProvisionalAccess access;
    @Mock private PaymentProofStorageService storageService;
    @Mock private ReceiptOcrService ocrService;
    @Mock private HostNotificationService hostNotificationService;

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final PaymentQRService paymentQRService = new PaymentQRServiceImpl();
    private final Clock clock = Clock.fixed(Instant.parse("2026-12-01T10:00:00Z"), ZoneOffset.UTC);

    private PaymentProofServiceImpl service;

    private final UUID hostId = UUID.randomUUID();
    private final UUID customerId = UUID.randomUUID();
    private final UUID invoiceId = UUID.randomUUID();
    private final byte[] validPng = new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 1, 2, 3, 4};

    @BeforeEach
    void setUp() {
        service = new PaymentProofServiceImpl(
                invoiceRepository,
                proofRepository,
                access,
                paymentQRService,
                storageService,
                ocrService,
                hostNotificationService,
                objectMapper,
                clock
        );
    }

    @Test
    void generateDynamicQrSupportsFullAndPartialPayment() throws Exception {
        mockCustomerActor();
        DetailRow row = mockIssuedDetailRow(3_500_000L, true);
        when(invoiceRepository.findDetail(invoiceId, hostId, customerId)).thenReturn(Optional.of(row));
        when(invoiceRepository.findPaymentHistory(invoiceId, hostId, customerId)).thenReturn(List.of());

        var fullQr = service.generateDynamicQr(invoiceId, null);
        assertEquals("READY", fullQr.status());
        assertEquals(BigDecimal.valueOf(3_500_000L), fullQr.amount());
        assertNotNull(fullQr.png());

        var partialQr = service.generateDynamicQr(invoiceId, BigDecimal.valueOf(1_500_000L));
        assertEquals("READY", partialQr.status());
        assertEquals(BigDecimal.valueOf(1_500_000L), partialQr.amount());
    }

    @Test
    void generateDynamicQrRejectsSettledInvoiceAndMissingBank() throws Exception {
        mockCustomerActor();
        DetailRow noBankRow = mockIssuedDetailRow(3_500_000L, false);
        when(invoiceRepository.findDetail(invoiceId, hostId, customerId)).thenReturn(Optional.of(noBankRow));
        when(invoiceRepository.findPaymentHistory(invoiceId, hostId, customerId)).thenReturn(List.of());

        ResponseStatusException noBankEx = assertThrows(ResponseStatusException.class,
                () -> service.generateDynamicQr(invoiceId, null));
        assertEquals(400, noBankEx.getStatusCode().value());

        DetailRow draftRow = mock(DetailRow.class);
        when(draftRow.getLifecycle()).thenReturn("DRAFT");
        when(invoiceRepository.findDetail(invoiceId, hostId, customerId)).thenReturn(Optional.of(draftRow));

        ResponseStatusException draftEx = assertThrows(ResponseStatusException.class,
                () -> service.generateDynamicQr(invoiceId, null));
        assertEquals(409, draftEx.getStatusCode().value());
    }

    @Test
    void submitProofBlocksDuplicateFileHashAndBankRef() throws Exception {
        mockCustomerActor();
        DetailRow row = mockIssuedDetailRow(3_500_000L, true);
        when(invoiceRepository.findDetail(invoiceId, hostId, customerId)).thenReturn(Optional.of(row));
        when(invoiceRepository.findPaymentHistory(invoiceId, hostId, customerId)).thenReturn(List.of());
        when(proofRepository.existsActiveByFileHash(anyString())).thenReturn(true);

        MockMultipartFile file = new MockMultipartFile("file", "bill.png", "image/png", validPng);
        ResponseStatusException dupHashEx = assertThrows(ResponseStatusException.class,
                () -> service.submitProof(invoiceId, file, null, false, false));
        assertEquals(409, dupHashEx.getStatusCode().value());

        when(proofRepository.existsActiveByFileHash(anyString())).thenReturn(false);
        when(proofRepository.findFirstByInvoiceIdAndStatusOrderByCreatedAtDesc(invoiceId, ProofStatus.PENDING_HOST_APPROVAL))
                .thenReturn(Optional.empty());
        when(ocrService.extract(any(), anyString())).thenReturn(new OcrReceiptResult(
                3_500_000L, "FT99999", "0123456789", "P101 T12 HD045", "raw", 0.95, OcrStatus.SUCCESS
        ));
        when(proofRepository.existsActiveByBankTransactionRef("FT99999")).thenReturn(true);

        ResponseStatusException dupRefEx = assertThrows(ResponseStatusException.class,
                () -> service.submitProof(invoiceId, file, null, false, false));
        assertEquals(409, dupRefEx.getStatusCode().value());
    }

    @Test
    void exactOcrMatchStillRequiresHostApproval() throws Exception {
        mockCustomerActor();
        var invoice = mockIssuedDetailRow(3_500_000L, true);
        when(invoiceRepository.findDetail(invoiceId, hostId, customerId)).thenReturn(Optional.of(invoice));
        when(invoiceRepository.findPaymentHistory(invoiceId, hostId, customerId)).thenReturn(List.of());
        when(ocrService.extract(any(), anyString())).thenReturn(new OcrReceiptResult(
                3_500_000L, "FT12345", "0123456789", "P101 T12 HD045", "raw", 0.99, OcrStatus.SUCCESS));
        when(storageService.upload(any(), any(), any(), any(), any())).thenReturn("payment-proofs/match.png");
        when(proofRepository.saveAndFlush(any(PaymentProof.class))).thenAnswer(inv -> inv.getArgument(0));

        var file = new MockMultipartFile("file", "bill.png", "image/png", validPng);
        var response = service.submitProof(invoiceId, file, null, false, false);

        assertEquals(MatchStatus.EXACT_MATCH, response.matchStatus());
        verify(proofRepository).saveAndFlush(argThat(proof ->
                proof.getStatus() == ProofStatus.PENDING_HOST_APPROVAL));
        verify(invoiceRepository).findDetail(invoiceId, hostId, customerId);
        verify(invoiceRepository).findPaymentHistory(invoiceId, hostId, customerId);
        verifyNoMoreInteractions(invoiceRepository);
    }

    @Test
    void submitProofHandlesMismatchConfirmationAndResubmission() throws Exception {
        mockCustomerActor();
        DetailRow row = mockIssuedDetailRow(3_500_000L, true);
        when(invoiceRepository.findDetail(invoiceId, hostId, customerId)).thenReturn(Optional.of(row));
        when(invoiceRepository.findPaymentHistory(invoiceId, hostId, customerId)).thenReturn(List.of());
        when(proofRepository.existsActiveByFileHash(anyString())).thenReturn(false);
        when(ocrService.extract(any(), anyString())).thenReturn(new OcrReceiptResult(
                3_000_000L, "FT12345", "0123456789", "P101 T12 HD045", "raw", 0.9, OcrStatus.SUCCESS
        ));
        when(proofRepository.existsActiveByBankTransactionRef("FT12345")).thenReturn(false);

        MockMultipartFile file = new MockMultipartFile("file", "bill.png", "image/png", validPng);
        var warning = service.submitProof(invoiceId, file, null, false, false);
        assertEquals("MISMATCH_WARNING", warning.status());
        assertTrue(warning.requiresConfirmation());
        verify(storageService, never()).upload(any(), any(), any(), any(), any());

        PaymentProof oldPending = PaymentProof.submit(
                UUID.randomUUID(), invoiceId, hostId, customerId, 3_500_000L,
                "old-key", "old-hash", null, OcrStatus.OCR_UNAVAILABLE, null, null, null, null,
                MatchStatus.NEEDS_MANUAL_CHECK, false, null, clock.instant()
        );
        when(proofRepository.findFirstByInvoiceIdAndStatusOrderByCreatedAtDesc(invoiceId, ProofStatus.PENDING_HOST_APPROVAL))
                .thenReturn(Optional.of(oldPending));
        when(storageService.upload(eq(hostId), eq(invoiceId), any(), eq("png"), eq("image/png")))
                .thenReturn("payment-proofs/key.png");
        when(proofRepository.saveAndFlush(any(PaymentProof.class))).thenAnswer(inv -> inv.getArgument(0));

        var submitted = service.submitProof(invoiceId, file, null, true, true);
        assertEquals("SUBMITTED", submitted.status());
        assertEquals(ProofStatus.REPLACED, oldPending.getStatus());
        assertEquals(MatchStatus.NEEDS_REVIEW, submitted.matchStatus());
        verify(hostNotificationService).sendPaymentProofSubmitted(
                eq(hostId), eq(invoiceId), any(), eq("HD045"), eq("P101"), eq(3_500_000L), eq("NEEDS_REVIEW"), anyString()
        );
    }

    @Test
    void submitProofDegradesGracefullyWhenOcrUnavailableAndCleansUpStorageOnDbFailure() throws Exception {
        mockCustomerActor();
        DetailRow row = mockIssuedDetailRow(3_500_000L, true);
        when(invoiceRepository.findDetail(invoiceId, hostId, customerId)).thenReturn(Optional.of(row));
        when(invoiceRepository.findPaymentHistory(invoiceId, hostId, customerId)).thenReturn(List.of());
        when(proofRepository.existsActiveByFileHash(anyString())).thenReturn(false);
        when(ocrService.extract(any(), anyString())).thenReturn(OcrReceiptResult.unavailable("TIMEOUT"));
        when(storageService.upload(any(), any(), any(), any(), any())).thenReturn("payment-proofs/tmp.png");
        when(proofRepository.saveAndFlush(any(PaymentProof.class))).thenAnswer(inv -> inv.getArgument(0));

        MockMultipartFile file = new MockMultipartFile("file", "bill.png", "image/png", validPng);
        var res = service.submitProof(invoiceId, file, null, false, false);
        assertEquals("SUBMITTED", res.status());
        assertEquals(MatchStatus.NEEDS_MANUAL_CHECK, res.matchStatus());

        when(proofRepository.saveAndFlush(any(PaymentProof.class)))
                .thenThrow(new DataIntegrityViolationException("duplicate"));
        assertThrows(ResponseStatusException.class,
                () -> service.submitProof(invoiceId, file, null, false, false));
        verify(storageService).deleteIfExists("payment-proofs/tmp.png");
    }

    private void mockCustomerActor() {
        var actor = new ProvisionalAccess.Actor(UUID.randomUUID(), hostId, customerId, AccountRole.CUSTOMER);
        when(access.require(AccountRole.CUSTOMER)).thenReturn(actor);
    }

    private DetailRow mockIssuedDetailRow(long total, boolean withBank) throws Exception {
        PaymentInstructions instructions = withBank
                ? new PaymentInstructions(UUID.randomUUID(), 1L, true, true, null,
                        new PaymentInstructions.BankRecipient(UUID.randomUUID(), "MB", "MB", "MBBank", "0123456789", "NGUYEN VAN A"))
                : new PaymentInstructions(UUID.randomUUID(), 1L, true, false, null, null);
        Snapshot snapshot = new Snapshot(total, List.of(), instructions, "970422", "P101", "Nhà trọ A");
        String json = objectMapper.writeValueAsString(snapshot);

        DetailRow row = mock(DetailRow.class);
        lenient().when(row.getLifecycle()).thenReturn("ISSUED");
        lenient().when(row.getSnapshot()).thenReturn(json);
        lenient().when(row.getPaymentReference()).thenReturn("P101 T12 HD045");
        lenient().when(row.getNumber()).thenReturn("HD045");
        lenient().when(row.getRoomCode()).thenReturn("P101");
        return row;
    }
}
