package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AccountRole;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.InvoiceLifecycle;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.InvoicePaymentStatus;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.InvoiceFilters;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.provisional.security.ProvisionalAccess;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.provisional.security.ProvisionalAccess.Actor;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.InvoiceQueryRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.InvoiceQueryRepository.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.InvoiceDraftService;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.InvoiceIssuanceService;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.PaymentQRService;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class InvoiceQueryServiceTest {

    @Mock
    private InvoiceQueryRepository repository;

    @Mock
    private ProvisionalAccess access;

    @Mock
    private InvoiceDraftService drafts;

    @Mock
    private PaymentQRService qr;

    @Mock
    private PlatformTransactionManager transactionManager;

    private final ObjectMapper json = JsonMapper.builder().build();
    private final Clock clock = Clock.fixed(Instant.parse("2026-04-15T10:00:00Z"), ZoneOffset.UTC);

    private InvoiceQueryServiceImpl service;

    private final UUID accountId = UUID.randomUUID();
    private final UUID hostId = UUID.randomUUID();
    private final UUID customerId = UUID.randomUUID();
    private final LocalDate today = LocalDate.of(2026, 4, 15);

    @BeforeEach
    void setUp() {
        lenient().when(transactionManager.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
        lenient().when(access.today()).thenReturn(today);
        service = new InvoiceQueryServiceImpl(repository, access, drafts, qr, json, clock, transactionManager);
    }

    @Test
    void locations_delegatesByRole() {
        Actor host = new Actor(accountId, hostId, null, AccountRole.HOST);
        Actor customer = new Actor(accountId, hostId, customerId, AccountRole.CUSTOMER);
        when(access.require(AccountRole.HOST)).thenReturn(host);
        when(access.require(AccountRole.CUSTOMER)).thenReturn(customer);

        LocationRow loc = mock(LocationRow.class);
        UUID bId = UUID.randomUUID();
        UUID rId = UUID.randomUUID();
        when(loc.getBuildingId()).thenReturn(bId);
        when(loc.getBuildingName()).thenReturn("Tòa A");
        when(loc.getRoomId()).thenReturn(rId);
        when(loc.getRoomCode()).thenReturn("P101");

        when(repository.findHostLocations(hostId)).thenReturn(List.of(loc));
        when(repository.findCustomerLocations(hostId, customerId)).thenReturn(List.of(loc));

        var hostLocs = service.locations(AccountRole.HOST);
        var custLocs = service.locations(AccountRole.CUSTOMER);

        assertEquals(1, hostLocs.size());
        assertEquals("P101", hostLocs.get(0).get("room_code"));
        assertEquals(1, custLocs.size());
        verify(repository).findHostLocations(hostId);
        verify(repository).findCustomerLocations(hostId, customerId);
    }

    @Test
    void list_customerUnfiltered_uses4ArgQueryAndEmptyMessage1bWhenNoIssuedInvoices() {
        Actor customer = new Actor(accountId, hostId, customerId, AccountRole.CUSTOMER);
        when(access.require(AccountRole.CUSTOMER)).thenReturn(customer);
        when(repository.findCustomerIssuedPage(today, hostId, customerId, 0L)).thenReturn(List.of());

        var page = service.list(AccountRole.CUSTOMER, new InvoiceFilters(0, null, null, null, null, null, null, null, null));

        assertTrue(page.items().isEmpty());
        assertFalse(page.hasNext());
        assertNull(page.summary());
        assertEquals("Bạn chưa có hóa đơn nào được phát hành", page.emptyMessage());
        verify(repository).findCustomerIssuedPage(today, hostId, customerId, 0L);
        verify(repository, never()).findCustomerFilteredPage(any(), any(), any(), any(), any(), any(), any(), any(), anyLong());
    }

    @Test
    void list_customerFiltered_returnsEmptyMessage4aWhenCustomerHasIssuedInvoicesElsewhere() {
        Actor customer = new Actor(accountId, hostId, customerId, AccountRole.CUSTOMER);
        when(access.require(AccountRole.CUSTOMER)).thenReturn(customer);
        UUID roomId = UUID.randomUUID();
        when(repository.findCustomerFilteredPage(eq(today), eq(hostId), eq(customerId), eq(roomId),
            eq(LocalDate.of(2026, 4, 1)), eq(LocalDate.of(2026, 5, 1)), eq("UNPAID"), eq(true), eq(0L)))
            .thenReturn(List.of());
        when(repository.hasAnyCustomerIssuedInvoice(hostId, customerId)).thenReturn(true);

        var filters = new InvoiceFilters(0, null, roomId, YearMonth.of(2026, 4),
            InvoiceLifecycle.DRAFT, InvoicePaymentStatus.UNPAID, null, null, true);
        var page = service.list(AccountRole.CUSTOMER, filters);

        assertTrue(page.items().isEmpty());
        assertEquals("Không tìm thấy hóa đơn nào phù hợp với điều kiện tìm kiếm", page.emptyMessage());
    }

    @Test
    void list_hostReturnsSummaryAndHasNextWhen21Rows() {
        Actor host = new Actor(accountId, hostId, null, AccountRole.HOST);
        when(access.require(AccountRole.HOST)).thenReturn(host);

        List<InvoiceRow> rows = java.util.stream.IntStream.range(0, 21)
            .mapToObj(i -> mockInvoiceRow(UUID.randomUUID(), "ISSUED", 5))
            .toList();
        when(repository.findHostPage(eq(today), eq(hostId), isNull(), isNull(), isNull(), isNull(),
            isNull(), isNull(), isNull(), isNull(), eq(0L))).thenReturn(rows);

        SummaryRow summaryRow = mock(SummaryRow.class);
        when(summaryRow.getTotalReceivable()).thenReturn(new BigDecimal("10000000"));
        when(summaryRow.getTotalPaid()).thenReturn(new BigDecimal("4000000"));
        when(summaryRow.getTotalRemaining()).thenReturn(new BigDecimal("6000000"));
        when(summaryRow.getOverdueCount()).thenReturn(2L);
        when(summaryRow.getIssuedCount()).thenReturn(5L);
        when(repository.summarizeHostInvoices(eq(today), eq(hostId), isNull(), isNull(), isNull(), isNull(),
            isNull(), isNull(), isNull(), isNull())).thenReturn(summaryRow);

        var page = service.list(AccountRole.HOST, null);

        assertEquals(20, page.items().size());
        assertTrue(page.hasNext());
        assertEquals(5, page.items().get(0).get("overdue_days"));
        assertNotNull(page.summary());
        assertEquals(new BigDecimal("6000000"), page.summary().totalRemaining());
        assertEquals(2L, page.summary().overdueCount());
        assertEquals(5L, page.summary().issuedCount());
    }

    @Test
    void detail_hostDraft5a_loadsDraftReviewAndLines() {
        Actor host = new Actor(accountId, hostId, null, AccountRole.HOST);
        when(access.require(AccountRole.HOST)).thenReturn(host);
        UUID invoiceId = UUID.randomUUID();

        DetailRow row = mockDetailRow(invoiceId, "DRAFT", null, LocalDate.of(2026, 4, 20), null);
        when(repository.findDetail(invoiceId, hostId, null)).thenReturn(Optional.of(row));
        when(repository.findPaymentHistory(invoiceId, hostId, null)).thenReturn(List.of());

        var calcLine = new InvoiceIssuanceService.Line("Tiền phòng", BigDecimal.ONE, BigDecimal.valueOf(3_000_000),
            3_000_000L, "Cố định");
        var calc = new InvoiceDraftService.Calculation(InvoiceDraftService.Status.COMPLETE, 3_000_000L, 3_000_000L,
            List.of(new InvoiceDraftService.Line("rent", calcLine)), List.of(), "fp-1", Map.of(), List.of());
        var review = new InvoiceDraftService.Review(2L, LocalDate.of(2026, 4, 20), false, false, true,
            "Sẵn sàng phát hành", List.of(), calc);
        when(drafts.review(invoiceId)).thenReturn(review);

        var transfer = new PaymentQRService.Transfer("DRAFT", null, null, null, null, null, null,
            "Hóa đơn chưa phát hành, chưa có thông tin chuyển khoản.");
        when(qr.transfer(eq(invoiceId), eq("DRAFT"), isNull(), isNull(), eq(new BigDecimal("3000000"))))
            .thenReturn(transfer);

        var detail = service.detail(AccountRole.HOST, invoiceId);

        assertEquals("DRAFT", detail.invoice().get("lifecycle"));
        assertEquals(new BigDecimal("3000000"), detail.invoice().get("total"));
        assertEquals(1, detail.lines().size());
        assertFalse(detail.missingSnapshot());
        assertEquals("Hóa đơn chưa phát hành, chưa có thông tin chuyển khoản.", detail.transfer().instructionMessage());
    }

    @Test
    void detail_issuedWithSnapshot_prefersSnapshotAndIncludesVoidedReasonAndPendingTransfers() {
        Actor customer = new Actor(accountId, hostId, customerId, AccountRole.CUSTOMER);
        when(access.require(AccountRole.CUSTOMER)).thenReturn(customer);
        UUID invoiceId = UUID.randomUUID();

        String snapshotJson = """
            {
              "invoiceId": "%s",
              "invoiceNumber": "INV-202604-0001",
              "issuedAt": "2026-04-01T08:00:00Z",
              "dueDate": "2026-04-10",
              "total": 2000000,
              "subtotal": 2000000,
              "lines": [
                {"name": "Tiền phòng", "quantity": 1, "unitPrice": 2000000, "amount": 2000000, "basis": "1 x 2.000.000"}
              ],
              "customer": {"fullName": "Nguyễn Văn A (Snapshot)"},
              "contract": {"contractNumber": "HD-001", "rentalStatus": "TERMINATED"},
              "roomCode": "P101",
              "buildingName": "Tòa A"
            }
            """.formatted(invoiceId);

        DetailRow row = mockDetailRow(invoiceId, "ISSUED", snapshotJson, LocalDate.of(2026, 4, 10), "TT P101");
        when(repository.findDetail(invoiceId, hostId, customerId)).thenReturn(Optional.of(row));

        PaymentRow confirmed = mock(PaymentRow.class);
        when(confirmed.getId()).thenReturn(UUID.randomUUID());
        when(confirmed.getPaidAt()).thenReturn(Instant.parse("2026-04-05T09:00:00Z"));
        when(confirmed.getAmount()).thenReturn(new BigDecimal("500000"));
        when(confirmed.getMethod()).thenReturn("BANK_TRANSFER");
        when(confirmed.getStatus()).thenReturn("CONFIRMED");
        when(confirmed.getNote()).thenReturn("Đợt 1");

        PaymentRow voided = mock(PaymentRow.class);
        when(voided.getId()).thenReturn(UUID.randomUUID());
        when(voided.getPaidAt()).thenReturn(Instant.parse("2026-04-04T09:00:00Z"));
        when(voided.getAmount()).thenReturn(new BigDecimal("500000"));
        when(voided.getMethod()).thenReturn("CASH");
        when(voided.getStatus()).thenReturn("VOIDED");
        when(voided.getCancelReason()).thenReturn("Nhập nhầm số tiền");

        when(repository.findPaymentHistory(invoiceId, hostId, customerId)).thenReturn(List.of(confirmed, voided));

        PendingTransferRow pending = mock(PendingTransferRow.class);
        when(pending.getId()).thenReturn(UUID.randomUUID());
        when(pending.getAmount()).thenReturn(new BigDecimal("1500000"));
        when(pending.getStatus()).thenReturn("NEEDS_REVIEW");
        when(pending.getContent()).thenReturn("CK tien phong");
        when(pending.getSourceName()).thenReturn("Vietcombank");
        when(repository.findPendingBankTransfers(hostId, "TT P101")).thenReturn(List.of(pending));

        when(qr.transfer(eq(invoiceId), eq("ISSUED"), any(), eq("TT P101"), eq(new BigDecimal("1500000"))))
            .thenReturn(new PaymentQRService.Transfer(
                "READY", "Vietcombank", "0123456789", "CHU NHA", "TT P101",
                new BigDecimal("1500000"), "data:image/png;base64,AAA",
                "Quét mã VietQR hoặc chuyển khoản đúng nội dung để hệ thống tự động đối soát."));

        var detail = service.detail(AccountRole.CUSTOMER, invoiceId);

        assertEquals("Nguyễn Văn A (Snapshot)", detail.invoice().get("customer_name"));
        assertEquals("HD-001", detail.invoice().get("contract_number"));
        assertEquals("TERMINATED", detail.invoice().get("rental_status"));
        assertEquals("PARTIALLY_PAID", detail.invoice().get("payment_status"));
        assertEquals(new BigDecimal("1500000"), detail.invoice().get("remaining"));
        assertEquals(true, detail.invoice().get("is_overdue"));
        assertEquals(5L, detail.invoice().get("overdue_days"));
        assertFalse(detail.missingSnapshot());
        assertEquals(1, detail.lines().size());
        assertEquals(2, detail.payments().size());
        assertEquals("Nhập nhầm số tiền", detail.payments().get(1).get("cancel_reason"));
        assertEquals(1, detail.pendingTransfers().size());
        assertNotNull(detail.invoice().get("pending_transfer_notice"));
    }

    @Test
    void detail_issuedZeroVndAndMissingSnapshot_setsMissingSnapshotFlag() {
        Actor host = new Actor(accountId, hostId, null, AccountRole.HOST);
        when(access.require(AccountRole.HOST)).thenReturn(host);
        UUID invoiceId = UUID.randomUUID();

        DetailRow row = mockDetailRow(invoiceId, "ISSUED", null, LocalDate.of(2026, 4, 20), "TT P101");
        when(repository.findDetail(invoiceId, hostId, null)).thenReturn(Optional.of(row));
        when(repository.findPaymentHistory(invoiceId, hostId, null)).thenReturn(List.of());
        when(qr.transfer(eq(invoiceId), eq("ISSUED"), isNull(), eq("TT P101"), isNull()))
            .thenReturn(new PaymentQRService.Transfer("SETTLED", null, null, null, null, null, null,
                "Hóa đơn đã thanh toán đủ."));

        var detail = service.detail(AccountRole.HOST, invoiceId);
        assertTrue(detail.missingSnapshot());
        assertTrue(detail.lines().isEmpty());
        verify(repository, never()).findPendingBankTransfers(any(), any());
    }

    @Test
    void detail_customerAccessingDraft_throws404E1bWithoutSecurityAudit() {
        Actor customer = new Actor(accountId, hostId, customerId, AccountRole.CUSTOMER);
        when(access.require(AccountRole.CUSTOMER)).thenReturn(customer);
        UUID invoiceId = UUID.randomUUID();

        when(repository.findDetail(invoiceId, hostId, customerId)).thenReturn(Optional.empty());
        when(repository.findLifecycleById(invoiceId)).thenReturn(Optional.of("DRAFT"));

        var ex = assertThrows(ResponseStatusException.class, () -> service.detail(AccountRole.CUSTOMER, invoiceId));
        assertEquals(HttpStatus.NOT_FOUND, ex.getStatusCode());
        verify(repository, never()).insertSecurityAudit(any(), any(), any(), any(), any(), any(), any(), any(), any(), any());
    }

    @Test
    void detail_crossTenantAccess_throws403E1aAndPersistsSecurityAudit() {
        Actor customer = new Actor(accountId, hostId, customerId, AccountRole.CUSTOMER);
        when(access.require(AccountRole.CUSTOMER)).thenReturn(customer);
        UUID invoiceId = UUID.randomUUID();

        when(repository.findDetail(invoiceId, hostId, customerId)).thenReturn(Optional.empty());
        when(repository.findLifecycleById(invoiceId)).thenReturn(Optional.of("ISSUED"));

        var ex = assertThrows(ResponseStatusException.class, () -> service.detail(AccountRole.CUSTOMER, invoiceId));
        assertEquals(HttpStatus.FORBIDDEN, ex.getStatusCode());
        verify(repository).insertSecurityAudit(any(), eq(accountId), eq("CUSTOMER"), eq(hostId), eq(customerId),
            eq("INVOICE"), eq(invoiceId), eq("INVOICE_ACCESS_DENIED"), anyString(), eq(clock.instant()));
    }

    private InvoiceRow mockInvoiceRow(UUID id, String lifecycle, int overdueDays) {
        InvoiceRow r = mock(InvoiceRow.class);
        lenient().when(r.getId()).thenReturn(id);
        lenient().when(r.getPeriodId()).thenReturn(UUID.randomUUID());
        lenient().when(r.getLifecycle()).thenReturn(lifecycle);
        lenient().when(r.getOverdueDays()).thenReturn(overdueDays);
        lenient().when(r.getIsOverdue()).thenReturn(overdueDays > 0);
        return r;
    }

    private DetailRow mockDetailRow(UUID id, String lifecycle, String snapshot, LocalDate dueDate, String paymentRef) {
        DetailRow r = mock(DetailRow.class);
        lenient().when(r.getId()).thenReturn(id);
        lenient().when(r.getPeriodId()).thenReturn(UUID.randomUUID());
        lenient().when(r.getLifecycle()).thenReturn(lifecycle);
        lenient().when(r.getSnapshot()).thenReturn(snapshot);
        lenient().when(r.getDueDate()).thenReturn(dueDate);
        lenient().when(r.getPaymentReference()).thenReturn(paymentRef);
        lenient().when(r.getNumber()).thenReturn("INV-202604-0001");
        lenient().when(r.getRoomCode()).thenReturn("P101");
        lenient().when(r.getBuildingName()).thenReturn("Tòa A");
        lenient().when(r.getCustomerName()).thenReturn("Nguyễn Văn A");
        lenient().when(r.getContractNumber()).thenReturn("HD-001");
        lenient().when(r.getRentalStatus()).thenReturn("ACTIVE");
        return r;
    }
}
