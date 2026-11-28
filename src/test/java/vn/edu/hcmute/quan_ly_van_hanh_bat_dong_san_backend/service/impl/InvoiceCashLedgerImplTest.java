package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.FundingType;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.CashPaymentFailure;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.BankDetails;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.CashEntry;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.FundingSource;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.Host;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.Payment;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.CashEntryJpaRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.CashPaymentRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.FundingSourceRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.InvoiceCashLedger;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class InvoiceCashLedgerImplTest {
    private static final Instant PAID_AT = Instant.parse("2026-11-28T10:00:00Z");
    private static final Instant RECORDED_AT = Instant.parse("2026-11-28T10:05:00Z");

    @Mock
    private CashPaymentRepository cashPaymentRepository;
    @Mock
    private CashEntryJpaRepository cashEntryJpaRepository;
    @Mock
    private FundingSourceRepository fundingSourceRepository;

    private InvoiceCashLedgerImpl ledger;
    private UUID hostId;
    private UUID invoiceId;
    private UUID paymentId;
    private UUID areaId;
    private UUID buildingId;
    private UUID roomId;

    @BeforeEach
    void setUp() {
        ledger = new InvoiceCashLedgerImpl(cashPaymentRepository, cashEntryJpaRepository, fundingSourceRepository);
        hostId = UUID.randomUUID();
        invoiceId = UUID.randomUUID();
        paymentId = UUID.randomUUID();
        areaId = UUID.randomUUID();
        buildingId = UUID.randomUUID();
        roomId = UUID.randomUUID();
        TransactionSynchronizationManager.setActualTransactionActive(true);
    }

    @AfterEach
    void tearDown() {
        TransactionSynchronizationManager.setActualTransactionActive(false);
        TransactionSynchronizationManager.clear();
    }

    @Test
    void recordCashPaymentMainFlowPersistsImmutableEntry() {
        FundingSource cashSource = activeSource(FundingType.CASH);
        Payment payment = confirmedPayment(cashSource, 1_500_000L, "CASH");
        when(cashPaymentRepository.lockById(paymentId)).thenReturn(Optional.of(payment));
        when(cashEntryJpaRepository.findByPayment_Id(paymentId)).thenReturn(Optional.empty());
        when(fundingSourceRepository.lock(hostId, cashSource.getId())).thenReturn(Optional.of(cashSource));
        when(cashEntryJpaRepository.save(any(CashEntry.class))).thenAnswer(inv -> {
            CashEntry saved = inv.getArgument(0);
            ReflectionTestUtils.setField(saved, "id", UUID.randomUUID());
            return saved;
        });

        UUID entryId = ledger.record(paymentId, new InvoiceCashLedger.Scope(areaId, buildingId, roomId),
                "Thu tiền thanh toán hóa đơn HD001 - Phòng P101", RECORDED_AT);

        assertNotNull(entryId);
        ArgumentCaptor<CashEntry> captor = ArgumentCaptor.forClass(CashEntry.class);
        verify(cashEntryJpaRepository).save(captor.capture());
        CashEntry saved = captor.getValue();
        assertEquals("IN", saved.getDirection());
        assertEquals("INVOICE_PAYMENT", saved.getOrigin());
        assertEquals("BUSINESS_REVENUE", saved.getCategoryCode());
        assertTrue(saved.isAffectsProfit());
        assertEquals(1_500_000L, saved.getAmount());
        assertEquals(PAID_AT, saved.getOccurredAt());
        assertEquals(RECORDED_AT, saved.getRecordedAt());
        assertEquals(RECORDED_AT, saved.getConfirmedAt());
        assertEquals("CASH", saved.getMethod());
        assertEquals(areaId, saved.getAreaId());
        assertEquals(buildingId, saved.getBuildingId());
        assertEquals(roomId, saved.getRoomId());
        assertSame(payment, saved.getPayment());
    }

    @Test
    void recordBankTransferManualConfirmation1aSucceeds() {
        FundingSource bankSource = activeSource(FundingType.BANK);
        Payment payment = confirmedPayment(bankSource, 2_000_000L, "BANK_TRANSFER");
        when(cashPaymentRepository.lockById(paymentId)).thenReturn(Optional.of(payment));
        when(cashEntryJpaRepository.findByPayment_Id(paymentId)).thenReturn(Optional.empty());
        when(fundingSourceRepository.lock(hostId, bankSource.getId())).thenReturn(Optional.of(bankSource));
        when(cashEntryJpaRepository.save(any(CashEntry.class))).thenAnswer(inv -> {
            CashEntry saved = inv.getArgument(0);
            ReflectionTestUtils.setField(saved, "id", UUID.randomUUID());
            return saved;
        });

        UUID entryId = ledger.record(paymentId, new InvoiceCashLedger.Scope(areaId, buildingId, roomId),
                "Thu chuyển khoản hóa đơn HD002", RECORDED_AT);

        assertNotNull(entryId);
        ArgumentCaptor<CashEntry> captor = ArgumentCaptor.forClass(CashEntry.class);
        verify(cashEntryJpaRepository).save(captor.capture());
        assertEquals("BANK_TRANSFER", captor.getValue().getMethod());
        assertSame(bankSource, captor.getValue().getSource());
    }

    @Test
    void recordCommonServiceInvoice3aAllowsNullRoomId() {
        FundingSource cashSource = activeSource(FundingType.CASH);
        Payment payment = confirmedPayment(cashSource, 500_000L, "CASH");
        when(cashPaymentRepository.lockById(paymentId)).thenReturn(Optional.of(payment));
        when(cashEntryJpaRepository.findByPayment_Id(paymentId)).thenReturn(Optional.empty());
        when(fundingSourceRepository.lock(hostId, cashSource.getId())).thenReturn(Optional.of(cashSource));
        when(cashEntryJpaRepository.save(any(CashEntry.class))).thenAnswer(inv -> {
            CashEntry saved = inv.getArgument(0);
            ReflectionTestUtils.setField(saved, "id", UUID.randomUUID());
            return saved;
        });

        ledger.record(paymentId, new InvoiceCashLedger.Scope(areaId, buildingId, null),
                "Thu thanh toán đợt 1 cho hóa đơn DV001", RECORDED_AT);

        ArgumentCaptor<CashEntry> captor = ArgumentCaptor.forClass(CashEntry.class);
        verify(cashEntryJpaRepository).save(captor.capture());
        assertEquals(areaId, captor.getValue().getAreaId());
        assertEquals(buildingId, captor.getValue().getBuildingId());
        assertNull(captor.getValue().getRoomId());
    }

    @Test
    void recordDuplicatePayment3bReturnsExistingEntryWithoutSaving() {
        FundingSource cashSource = activeSource(FundingType.CASH);
        Payment payment = confirmedPayment(cashSource, 1_000_000L, "CASH");
        UUID existingId = UUID.randomUUID();
        CashEntry existing = new CashEntry(payment, areaId, buildingId, roomId, "Existing", RECORDED_AT);
        ReflectionTestUtils.setField(existing, "id", existingId);

        when(cashPaymentRepository.lockById(paymentId)).thenReturn(Optional.of(payment));
        when(cashEntryJpaRepository.findByPayment_Id(paymentId)).thenReturn(Optional.of(existing));

        UUID returnedId = ledger.record(paymentId, new InvoiceCashLedger.Scope(areaId, buildingId, roomId),
                "Duplicate", RECORDED_AT);

        assertEquals(existingId, returnedId);
        verify(cashEntryJpaRepository, never()).save(any());
        verify(fundingSourceRepository, never()).lock(any(), any());
    }

    @Test
    void recordInactiveFundingSourceE1aThrowsConflictFailure() {
        FundingSource inactiveSource = activeSource(FundingType.CASH);
        inactiveSource.changeStatus(false);
        Payment payment = confirmedPayment(inactiveSource, 1_000_000L, "CASH");
        when(cashPaymentRepository.lockById(paymentId)).thenReturn(Optional.of(payment));
        when(cashEntryJpaRepository.findByPayment_Id(paymentId)).thenReturn(Optional.empty());
        when(fundingSourceRepository.lock(hostId, inactiveSource.getId())).thenReturn(Optional.of(inactiveSource));

        assertThrows(CashPaymentFailure.class, () ->
                ledger.record(paymentId, new InvoiceCashLedger.Scope(areaId, buildingId, roomId), "Note", RECORDED_AT));
        verify(cashEntryJpaRepository, never()).save(any());
    }

    @Test
    void recordUnconfirmedPaymentOrMissingTransactionE1bThrows() {
        FundingSource cashSource = activeSource(FundingType.CASH);
        Payment pending = confirmedPayment(cashSource, 1_000_000L, "CASH");
        ReflectionTestUtils.setField(pending, "status", "PENDING");
        when(cashPaymentRepository.lockById(paymentId)).thenReturn(Optional.of(pending));

        assertThrows(IllegalArgumentException.class, () ->
                ledger.record(paymentId, new InvoiceCashLedger.Scope(areaId, buildingId, roomId), "Note", RECORDED_AT));

        TransactionSynchronizationManager.setActualTransactionActive(false);
        assertThrows(IllegalStateException.class, () ->
                ledger.record(paymentId, new InvoiceCashLedger.Scope(areaId, buildingId, roomId), "Note", RECORDED_AT));
        verify(cashEntryJpaRepository, never()).save(any());
    }

    private FundingSource activeSource(FundingType type) {
        Host host = mock(Host.class);
        BankDetails details = type == FundingType.BANK ? new BankDetails("VCB", "123456789", "HOST") : null;
        return FundingSource.create(UUID.randomUUID(), host, "Source-" + type, type, details);
    }

    private Payment confirmedPayment(FundingSource source, long amount, String method) {
        Payment payment = new Payment(hostId, source, invoiceId, amount, PAID_AT, "Payment note");
        ReflectionTestUtils.setField(payment, "id", paymentId);
        ReflectionTestUtils.setField(payment, "method", method);
        return payment;
    }
}
