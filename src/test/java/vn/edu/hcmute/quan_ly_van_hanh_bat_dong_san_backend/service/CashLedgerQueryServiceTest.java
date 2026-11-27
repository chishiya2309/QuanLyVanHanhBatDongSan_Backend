package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service;

import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AccountRole;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.CashLedgerFilter;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.CashLedgerPage;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.BadRequestException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.FundingFailure;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.CashEntryAttachment;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.SecurityAuditLog;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.Principal;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.SessionIdentity;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.CashEntryAttachmentJpaRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.CashEntryJpaRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.CashLedgerRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.FundingSourceRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.SecurityAuditLogJpaRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl.CashLedgerQueryServiceImpl;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CashLedgerQueryServiceTest {
    @Mock private EntityManager entities;
    @Mock private CashEntryJpaRepository entryRepo;
    @Mock private CashEntryAttachmentJpaRepository attachmentRepo;
    @Mock private SecurityAuditLogJpaRepository auditLogRepo;
    @Mock private FundingSourceRepository sourceRepo;
    @Mock private CashLedgerRepository legacyLedgerRepo;
    @Mock private FileStorageService fileStorageService;
    @Mock private org.springframework.transaction.PlatformTransactionManager transactionManager;
    @Mock private Query mockQuery;

    private CashLedgerQueryServiceImpl service;
    private SessionIdentity hostIdentity;
    private UUID hostId;

    @BeforeEach
    void setUp() {
        Clock fixedClock = Clock.fixed(Instant.parse("2026-11-15T05:00:00Z"), ZoneId.of("Asia/Ho_Chi_Minh"));
        service = new CashLedgerQueryServiceImpl(entities, entryRepo, attachmentRepo, auditLogRepo,
                sourceRepo, legacyLedgerRepo, fileStorageService, transactionManager, fixedClock);
        hostId = UUID.randomUUID();
        var principal = new Principal(UUID.randomUUID(), AccountRole.HOST, hostId, null);
        hostIdentity = new SessionIdentity(UUID.randomUUID(), principal, "host");
    }

    @Test
    void searchEntries_invalidDateRange_throwsE5a() {
        var filter = new CashLedgerFilter(
                java.time.LocalDate.of(2026, 11, 20),
                java.time.LocalDate.of(2026, 11, 10),
                null, List.of(), null, null, null, null, null, null, null, null, null, null);

        BadRequestException ex = assertThrows(BadRequestException.class,
                () -> service.searchEntries(hostIdentity, filter, 0, 20, null));
        assertEquals("Khoảng thời gian không hợp lệ. Ngày bắt đầu phải nhỏ hơn hoặc bằng ngày kết thúc", ex.getMessage());
    }

    @Test
    void searchEntries_defaultCurrentMonth_andNoDataState_returnsZeroSummary() {
        var filter = new CashLedgerFilter(null, null, null, List.of(), null, null,
                null, null, null, null, null, null, null, null);

        when(entities.createNativeQuery(anyString())).thenReturn(mockQuery);
        when(mockQuery.setParameter(anyString(), any())).thenReturn(mockQuery);
        when(mockQuery.getSingleResult()).thenReturn(new Object[]{0L, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO});
        when(entryRepo.existsByHostId(hostId)).thenReturn(false);

        CashLedgerPage page = service.searchEntries(hostIdentity, filter, 0, 20, null);

        assertEquals("NO_DATA", page.emptyState());
        assertEquals("Chưa có giao dịch thu chi nào được ghi nhận trong sổ quỹ", page.emptyMessage());
        assertEquals(BigDecimal.ZERO, page.summary().totalIncome());
        assertEquals(BigDecimal.ZERO, page.summary().estimatedProfit());

        verify(mockQuery).setParameter("start", Instant.parse("2026-10-31T17:00:00Z"));
        verify(mockQuery).setParameter("end", Instant.parse("2026-11-30T17:00:00Z"));
    }

    @Test
    void searchEntries_noMatchState_returnsNoMatchMessage() {
        var filter = new CashLedgerFilter(null, null, "OUT", List.of(), null, null,
                null, null, null, null, null, null, null, null);

        when(entities.createNativeQuery(anyString())).thenReturn(mockQuery);
        when(mockQuery.setParameter(anyString(), any())).thenReturn(mockQuery);
        when(mockQuery.getSingleResult()).thenReturn(new Object[]{0L, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO});
        when(entryRepo.existsByHostId(hostId)).thenReturn(true);

        CashLedgerPage page = service.searchEntries(hostIdentity, filter, 0, 20, null);

        assertEquals("NO_MATCH", page.emptyState());
        assertEquals("Không tìm thấy giao dịch thu chi nào phù hợp với bộ lọc", page.emptyMessage());
    }

    @Test
    void getEntryDetail_crossTenantEntry_recordsAuditLogAndThrows403() {
        UUID otherEntryId = UUID.randomUUID();
        when(entryRepo.findByIdAndHostId(otherEntryId, hostId)).thenReturn(Optional.empty());
        when(entryRepo.existsById(otherEntryId)).thenReturn(true);

        FundingFailure ex = assertThrows(FundingFailure.class,
                () -> service.getEntryDetail(hostIdentity, otherEntryId));

        assertEquals(HttpStatus.FORBIDDEN, ex.getStatus());
        assertEquals("Bạn không có quyền truy cập vào sổ thu chi này", ex.getMessage());
        verify(auditLogRepo).save(any(SecurityAuditLog.class));
    }

    @Test
    void downloadAttachment_pathTraversal_throwsBadRequest() {
        UUID entryId = UUID.randomUUID();
        UUID attId = UUID.randomUUID();
        var att = CashEntryAttachment.create(hostId, entryId, "secret.png", "image/png", 100L,
                "../../etc/passwd", Instant.now());

        when(entryRepo.findByIdAndHostId(entryId, hostId)).thenReturn(Optional.of(mock(vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.CashEntry.class)));
        when(attachmentRepo.findByIdAndEntryIdAndHostId(attId, entryId, hostId)).thenReturn(Optional.of(att));

        assertThrows(BadRequestException.class, () -> service.downloadAttachment(hostIdentity, entryId, attId, false));
        verifyNoInteractions(fileStorageService);
    }
}
