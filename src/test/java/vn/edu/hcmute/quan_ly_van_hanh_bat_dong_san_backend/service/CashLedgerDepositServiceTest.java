package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import tools.jackson.databind.ObjectMapper;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AccountRole;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.FundingType;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.CashLedgerRequests.Method;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.CashLedgerRequests.Payment;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.BadRequestException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.ConflictException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.CashEntry;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.CashEntry.Classification;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.FundingSource;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.Host;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.Principal;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.SessionIdentity;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.CashLedgerRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.CashLedgerRepository.Scope;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.CashLedgerWriteRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.CashLedgerWriteRepository.DepositTarget;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.FundingSourceRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.security.FundingAccess;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl.CashLedgerServiceImpl;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CashLedgerDepositServiceTest {

    @Mock private FundingAccess access;
    @Mock private FundingSourceRepository sources;
    @Mock private CashLedgerRepository ledger;
    @Mock private CashLedgerWriteRepository writer;

    private CashLedgerServiceImpl service;
    private final Instant now = Instant.parse("2026-11-28T10:00:00Z");
    private final UUID hostId = UUID.randomUUID();
    private final UUID accountId = UUID.randomUUID();
    private final UUID sourceId = UUID.randomUUID();
    private final UUID areaId = UUID.randomUUID();
    private final UUID buildingId = UUID.randomUUID();
    private final UUID roomId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        service = new CashLedgerServiceImpl(
                access, sources, ledger, writer, Clock.fixed(now, ZoneOffset.UTC), new ObjectMapper());
        var principal = new Principal(accountId, AccountRole.HOST, hostId, null);
        var identity = new SessionIdentity(UUID.randomUUID(), principal, "host@example.com");
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(identity, null, List.of()));
        when(access.requireHost()).thenReturn(hostId);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @SuppressWarnings("unchecked")
    private void stubConfirmExecute() {
        when(writer.confirm(eq(hostId), anyString(), anyString(), anyString(), any(Supplier.class)))
                .thenAnswer(inv -> ((Supplier<UUID>) inv.getArgument(4)).get());
    }

    @Test
    void receiveDeposit_mainFlow_createsNonProfitInEntryWithPropertySnapshotAndNote() {
        UUID depositId = UUID.randomUUID();
        UUID expectedEntryId = UUID.randomUUID();
        stubConfirmExecute();
        when(writer.depositTarget(hostId, depositId))
                .thenReturn(new DepositTarget(BigDecimal.valueOf(3_000_000), roomId, "HDC-20261128-0001", "Phòng 101", "RESERVED"));
        when(writer.confirmedByOrigin(hostId, "deposit_id", depositId, "DEPOSIT_RECEIPT"))
                .thenReturn(BigDecimal.ZERO);
        var cashSource = FundingSource.create(sourceId, mock(Host.class), "Quỹ tiền mặt", FundingType.CASH, null);
        when(sources.lock(hostId, sourceId)).thenReturn(Optional.of(cashSource));
        when(ledger.scope(hostId, null, null, roomId)).thenReturn(new Scope(areaId, buildingId, roomId));
        when(writer.depositCategory("DEPOSIT_RECEIPT"))
                .thenReturn(new Classification("IN", "DEPOSIT_RECEIPT", "DEPOSIT_RECEIPT", false));
        when(writer.insert(any(CashEntry.class))).thenReturn(expectedEntryId);

        UUID result = service.receiveDeposit("key-1", depositId,
                new Payment(sourceId, 1_500_000L, Method.CASH, now.minusSeconds(60), "Đợt 1"));

        assertEquals(expectedEntryId, result);
        ArgumentCaptor<CashEntry> captor = ArgumentCaptor.forClass(CashEntry.class);
        verify(writer).insert(captor.capture());
        CashEntry entry = captor.getValue();
        assertEquals("IN", entry.getDirection());
        assertEquals("DEPOSIT_RECEIPT", entry.getOrigin());
        assertEquals("DEPOSIT_RECEIPT", entry.getCategoryCode());
        assertFalse(entry.isAffectsProfit());
        assertEquals(1_500_000L, entry.getAmount());
        assertEquals(depositId, entry.getDepositId());
        assertEquals(areaId, entry.getAreaId());
        assertEquals(buildingId, entry.getBuildingId());
        assertEquals(roomId, entry.getRoomId());
        assertTrue(entry.getNote().contains("HDC-20261128-0001"));
        assertTrue(entry.getNote().contains("Phòng 101"));
    }

    @Test
    void receiveRentalDeposit_directRental_linksRentalContractId() {
        UUID rentalId = UUID.randomUUID();
        UUID expectedEntryId = UUID.randomUUID();
        stubConfirmExecute();
        when(writer.rentalDepositTarget(hostId, rentalId))
                .thenReturn(new DepositTarget(BigDecimal.valueOf(5_000_000), roomId, "HDT-20261128-0001", "Phòng 202", "ACTIVE"));
        when(writer.confirmedByOrigin(hostId, "rental_contract_id", rentalId, "DEPOSIT_RECEIPT"))
                .thenReturn(BigDecimal.ZERO);
        var bankSource = FundingSource.create(sourceId, mock(Host.class), "Vietcombank", FundingType.BANK, null);
        when(sources.lock(hostId, sourceId)).thenReturn(Optional.of(bankSource));
        when(ledger.scope(hostId, null, null, roomId)).thenReturn(new Scope(areaId, buildingId, roomId));
        when(writer.depositCategory("DEPOSIT_RECEIPT"))
                .thenReturn(new Classification("IN", "DEPOSIT_RECEIPT", "DEPOSIT_RECEIPT", false));
        when(writer.insert(any(CashEntry.class))).thenReturn(expectedEntryId);

        UUID result = service.receiveRentalDeposit("key-r1", rentalId,
                new Payment(sourceId, 5_000_000L, Method.BANK_TRANSFER, now.minusSeconds(30), null));

        assertEquals(expectedEntryId, result);
        ArgumentCaptor<CashEntry> captor = ArgumentCaptor.forClass(CashEntry.class);
        verify(writer).insert(captor.capture());
        assertEquals(rentalId, captor.getValue().getRentalContractId());
        assertNull(captor.getValue().getDepositId());
        assertFalse(captor.getValue().isAffectsProfit());
    }

    @Test
    void refundDeposit_fullRefund_marksSettlementSettled() {
        UUID settlementId = UUID.randomUUID();
        UUID expectedEntryId = UUID.randomUUID();
        stubConfirmExecute();
        when(writer.settlementTarget(hostId, settlementId))
                .thenReturn(new DepositTarget(BigDecimal.valueOf(2_000_000), roomId, "HDT-20261128-0001", "Phòng 101", "CONFIRMED"));
        when(writer.confirmedByOrigin(hostId, "settlement_id", settlementId, "DEPOSIT_REFUND"))
                .thenReturn(BigDecimal.ZERO);
        var cashSource = FundingSource.create(sourceId, mock(Host.class), "Quỹ tiền mặt", FundingType.CASH, null);
        when(sources.lock(hostId, sourceId)).thenReturn(Optional.of(cashSource));
        when(ledger.scope(hostId, null, null, roomId)).thenReturn(new Scope(areaId, buildingId, roomId));
        when(writer.depositCategory("DEPOSIT_REFUND"))
                .thenReturn(new Classification("OUT", "DEPOSIT_REFUND", "DEPOSIT_REFUND", false));
        when(writer.insert(any(CashEntry.class))).thenReturn(expectedEntryId);

        UUID result = service.refundDeposit("key-ref-1", settlementId,
                new Payment(sourceId, 2_000_000L, Method.CASH, now.minusSeconds(10), "Hoàn đủ"));

        assertEquals(expectedEntryId, result);
        verify(writer).markSettlementSettled(hostId, settlementId);
    }

    @Test
    void refundCancelledDeposit_exceedingReceived_throwsE1aConflict() {
        UUID depositId = UUID.randomUUID();
        stubConfirmExecute();
        when(writer.depositTarget(hostId, depositId))
                .thenReturn(new DepositTarget(BigDecimal.valueOf(3_000_000), roomId, "HDC-20261128-0001", "Phòng 101", "CANCELLED"));
        when(writer.confirmedByOrigin(hostId, "deposit_id", depositId, "DEPOSIT_RECEIPT"))
                .thenReturn(BigDecimal.valueOf(1_000_000));
        when(writer.confirmedByOrigin(hostId, "deposit_id", depositId, "DEPOSIT_REFUND"))
                .thenReturn(BigDecimal.ZERO);

        assertThrows(ConflictException.class, () -> service.refundCancelledDeposit("key-can-1", depositId,
                new Payment(sourceId, 1_500_000L, Method.CASH, now.minusSeconds(10), null)));
        verify(writer, never()).insert(any());
    }

    @Test
    void receiveDeposit_methodMismatchOrInactiveSource_throwsE1bBadRequest() {
        UUID depositId = UUID.randomUUID();
        stubConfirmExecute();
        when(writer.depositTarget(hostId, depositId))
                .thenReturn(new DepositTarget(BigDecimal.valueOf(3_000_000), roomId, "HDC-20261128-0001", "Phòng 101", "RESERVED"));
        when(writer.confirmedByOrigin(hostId, "deposit_id", depositId, "DEPOSIT_RECEIPT"))
                .thenReturn(BigDecimal.ZERO);
        var bankSource = FundingSource.create(sourceId, mock(Host.class), "Vietcombank", FundingType.BANK, null);
        when(sources.lock(hostId, sourceId)).thenReturn(Optional.of(bankSource));

        // CASH method on BANK source -> E1b
        assertThrows(BadRequestException.class, () -> service.receiveDeposit("key-mm", depositId,
                new Payment(sourceId, 1_000_000L, Method.CASH, now.minusSeconds(10), null)));

        // Inactive source -> E1b
        bankSource.changeStatus(false);
        assertThrows(BadRequestException.class, () -> service.receiveDeposit("key-inact", depositId,
                new Payment(sourceId, 1_000_000L, Method.BANK_TRANSFER, now.minusSeconds(10), null)));
        verify(writer, never()).insert(any());
    }

    @Test
    void receiveDeposit_futureOccurredAt_throwsE1cBadRequest() {
        UUID depositId = UUID.randomUUID();
        stubConfirmExecute();

        assertThrows(BadRequestException.class, () -> service.receiveDeposit("key-fut", depositId,
                new Payment(sourceId, 1_000_000L, Method.CASH, now.plusSeconds(300), null)));
        verify(writer, never()).insert(any());
    }

    @Test
    void receiveDeposit_idempotentReplay_returnsExistingEntryIdWithoutInsert() {
        UUID depositId = UUID.randomUUID();
        UUID existingId = UUID.randomUUID();
        when(writer.confirm(eq(hostId), eq("DEPOSIT_RECEIPT"), eq("idem-key-1"), anyString(), any()))
                .thenReturn(existingId);

        UUID result = service.receiveDeposit("idem-key-1", depositId,
                new Payment(sourceId, 1_000_000L, Method.CASH, now.minusSeconds(10), null));

        assertEquals(existingId, result);
        verify(writer, never()).insert(any());
    }
}
