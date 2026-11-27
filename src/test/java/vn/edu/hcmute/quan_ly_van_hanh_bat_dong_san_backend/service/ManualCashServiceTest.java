package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.transaction.PlatformTransactionManager;
import tools.jackson.databind.ObjectMapper;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.FundingType;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.CashLedgerRequests.Manual;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.CashLedgerRequests.Method;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.BadRequestException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.FundingFailure;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.CashEntry;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.FundingSource;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.Host;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.CashAttachmentStagingJpaRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.CashEntryAttachmentJpaRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.CashEntryJpaRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.CashLedgerRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.CashLedgerWriteRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.FundingSourceRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl.ManualCashServiceImpl;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ManualCashServiceTest {

    @Mock private FundingSourceRepository sources;
    @Mock private CashLedgerRepository ledger;
    @Mock private CashLedgerWriteRepository writer;
    @Mock private CashEntryJpaRepository entryRepo;
    @Mock private CashEntryAttachmentJpaRepository attachmentRepo;
    @Mock private CashAttachmentStagingJpaRepository stagingRepo;
    @Mock private FileStorageService fileStorageService;
    @Mock private PlatformTransactionManager transactionManager;

    private ManualCashServiceImpl service;
    private final Instant now = Instant.parse("2026-11-27T12:00:00Z");
    private final UUID hostId = UUID.randomUUID();
    private final UUID accountId = UUID.randomUUID();
    private final UUID sourceId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        Clock fixedClock = Clock.fixed(now, ZoneOffset.UTC);
        service = new ManualCashServiceImpl(
                sources, ledger, writer, entryRepo, attachmentRepo, stagingRepo,
                fileStorageService, transactionManager, fixedClock, new ObjectMapper()
        );
    }

    @Test
    void createManualEntry_rejectsZeroOrNegativeAmount_E2a() {
        var req = new Manual(sourceId, 0L, Method.CASH, now.minusSeconds(60),
                "REPAIR", "OUT", null, null, null, "Test", List.of(), false);

        var ex = assertThrows(BadRequestException.class,
                () -> service.createManualEntry(hostId, accountId, "key-1", req));
        assertEquals("Số tiền giao dịch phải lớn hơn 0 VND", ex.getMessage());
    }

    @Test
    void createManualEntry_rejectsFutureOccurredAt_E2c() {
        var req = new Manual(sourceId, 350_000L, Method.CASH, now.plusSeconds(60),
                "REPAIR", "OUT", null, null, null, "Test", List.of(), false);

        var ex = assertThrows(BadRequestException.class,
                () -> service.createManualEntry(hostId, accountId, "key-1", req));
        assertTrue(ex.getMessage().contains("vượt quá thời điểm hiện tại"));
    }

    @Test
    void createManualEntry_rejectsDirectionMismatchWithCategory_E2c() {
        stubWriterConfirm();
        when(writer.category("REPAIR"))
                .thenReturn(new CashEntry.Classification("OUT", "MANUAL", "REPAIR", true));

        var req = new Manual(sourceId, 350_000L, Method.CASH, now.minusSeconds(60),
                "REPAIR", "IN", null, null, null, "Test", List.of(), false);

        var ex = assertThrows(BadRequestException.class,
                () -> service.createManualEntry(hostId, accountId, "key-1", req));
        assertTrue(ex.getMessage().contains("không khớp với hướng dòng tiền"));
    }

    @Test
    void createManualEntry_rejectsInactiveOrIncompatibleMethodSource_E2b() {
        stubWriterConfirm();
        when(writer.category("REPAIR"))
                .thenReturn(new CashEntry.Classification("OUT", "MANUAL", "REPAIR", true));
        when(ledger.scope(hostId, null, null, null))
                .thenReturn(new CashLedgerRepository.Scope(null, null, null));

        FundingSource cashSource = FundingSource.create(sourceId, mock(Host.class), "Quỹ tiền mặt", FundingType.CASH, null);
        when(sources.lock(hostId, sourceId)).thenReturn(Optional.of(cashSource));

        var wrongMethodReq = new Manual(sourceId, 350_000L, Method.BANK_TRANSFER, now.minusSeconds(60),
                "REPAIR", "OUT", null, null, null, "Test", List.of(), false);

        assertThrows(BadRequestException.class,
                () -> service.createManualEntry(hostId, accountId, "key-1", wrongMethodReq));

        cashSource.changeStatus(false);
        var inactiveReq = new Manual(sourceId, 350_000L, Method.CASH, now.minusSeconds(60),
                "REPAIR", "OUT", null, null, null, "Test", List.of(), false);

        assertThrows(BadRequestException.class,
                () -> service.createManualEntry(hostId, accountId, "key-2", inactiveReq));
    }

    @Test
    void createManualEntry_requiresOverdraftConfirmation_whenExceedingBalance_7a() {
        stubWriterConfirm();
        when(writer.category("REPAIR"))
                .thenReturn(new CashEntry.Classification("OUT", "MANUAL", "REPAIR", true));
        when(ledger.scope(hostId, null, null, null))
                .thenReturn(new CashLedgerRepository.Scope(null, null, null));
        FundingSource cashSource = FundingSource.create(sourceId, mock(Host.class), "Quỹ tiền mặt", FundingType.CASH, null);
        when(sources.lock(hostId, sourceId)).thenReturn(Optional.of(cashSource));
        when(writer.availableBalance(hostId, sourceId)).thenReturn(BigDecimal.valueOf(100_000));

        var req = new Manual(sourceId, 350_000L, Method.CASH, now.minusSeconds(60),
                "REPAIR", "OUT", null, null, null, "Chi vượt quỹ", List.of(), false);

        FundingFailure failure = assertThrows(FundingFailure.class,
                () -> service.createManualEntry(hostId, accountId, "key-overdraft", req));
        assertEquals("OVERDRAFT_CONFIRMATION_REQUIRED", failure.getCode());
    }

    @Test
    void stageAttachments_rejectsUnsupportedTypeAndOversizedFile_E4a() {
        var invalidTypeFile = new MockMultipartFile(
                "files", "malware.exe", "application/octet-stream", new byte[]{0x4D, 0x5A, 0x00});
        assertThrows(BadRequestException.class,
                () -> service.stageAttachments(hostId, List.of(invalidTypeFile)));

        byte[] tenMb = new byte[10 * 1024 * 1024];
        var oversizedFile = new MockMultipartFile("files", "big.pdf", "application/pdf", tenMb);
        assertThrows(BadRequestException.class,
                () -> service.stageAttachments(hostId, List.of(oversizedFile)));
    }

    @SuppressWarnings("unchecked")
    private void stubWriterConfirm() {
        when(writer.confirm(eq(hostId), eq("MANUAL"), any(), any(), any()))
                .thenAnswer(invocation -> ((Supplier<UUID>) invocation.getArgument(4)).get());
    }
}
