package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl;

import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.ObjectMapper;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AccountRole;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.provisional.security.ProvisionalAccess;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.provisional.security.ProvisionalAccess.Actor;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.InvoiceFilters;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.InvoiceQueryRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.InvoiceQueryRepository.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.InvoiceStore;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.PaymentProofRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.PaymentProof.ProofStatus;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.InvoiceDraftService;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.InvoiceIssuanceService;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.InvoiceQueryService;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.PaymentQRService;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.*;

@Service
@Slf4j
public class InvoiceQueryServiceImpl implements InvoiceQueryService {
    private static final int PAGE_SIZE = 20;
    private static final String EMPTY_CUSTOMER_NO_ISSUED = "Bạn chưa có hóa đơn nào được phát hành";
    private static final String EMPTY_FILTER_RESULT = "Không tìm thấy hóa đơn nào phù hợp với điều kiện tìm kiếm";

    private final InvoiceQueryRepository repository;
    private final PaymentProofRepository paymentProofRepository;
    private final ProvisionalAccess access;
    private final InvoiceDraftService drafts;
    private final PaymentQRService qr;
    private final ObjectMapper json;
    private final Clock clock;
    private final TransactionTemplate auditTx;

    @org.springframework.beans.factory.annotation.Autowired
    public InvoiceQueryServiceImpl(InvoiceQueryRepository repository,
                                   PaymentProofRepository paymentProofRepository,
                                   ProvisionalAccess access,
                                   InvoiceDraftService drafts,
                                   PaymentQRService qr,
                                   ObjectMapper json,
                                   Clock clock,
                                   PlatformTransactionManager transactionManager) {
        this.repository = repository;
        this.paymentProofRepository = paymentProofRepository;
        this.access = access;
        this.drafts = drafts;
        this.qr = qr;
        this.json = json;
        this.clock = clock;
        this.auditTx = new TransactionTemplate(transactionManager);
        this.auditTx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    public InvoiceQueryServiceImpl(InvoiceQueryRepository repository,
                                   ProvisionalAccess access,
                                   InvoiceDraftService drafts,
                                   PaymentQRService qr,
                                   ObjectMapper json,
                                   Clock clock,
                                   PlatformTransactionManager transactionManager) {
        this(repository, null, access, drafts, qr, json, clock, transactionManager);
    }

    @Transactional(readOnly = true)
    @Override
    public List<Map<String, Object>> locations(AccountRole role) {
        var actor = access.require(role);
        var rows = role == AccountRole.CUSTOMER
            ? repository.findCustomerLocations(actor.hostId(), actor.customerId())
            : repository.findHostLocations(actor.hostId());
        return rows.stream().map(InvoiceQueryServiceImpl::mapLocation).toList();
    }

    @Transactional(readOnly = true)
    @Override
    public Page list(AccountRole role, InvoiceFilters filters) {
        var actor = access.require(role);
        InvoiceFilters effective = filters == null
            ? new InvoiceFilters(0, null, null, null, null, null, null, null, null)
            : filters;
        int page = effective.page() == null ? 0 : effective.page();
        if (page < 0) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Trang không hợp lệ.");

        LocalDate today = access.today();
        long offset = (long) page * PAGE_SIZE;
        LocalDate monthStart = effective.month() == null ? null : effective.month().atDay(1);
        LocalDate monthEnd = effective.month() == null ? null : effective.month().plusMonths(1).atDay(1);
        String paymentStatus = effective.paymentStatus() == null ? null : effective.paymentStatus().name();

        List<InvoiceRow> rows;
        Summary summary = null;
        String emptyMessage = null;

        if (role == AccountRole.CUSTOMER) {
            boolean hasCustomerFilters = effective.roomId() != null
                || monthStart != null
                || paymentStatus != null
                || Boolean.TRUE.equals(effective.debtOnly());

            rows = hasCustomerFilters
                ? repository.findCustomerFilteredPage(today, actor.hostId(), actor.customerId(),
                    effective.roomId(), monthStart, monthEnd, paymentStatus, effective.debtOnly(), offset)
                : repository.findCustomerIssuedPage(today, actor.hostId(), actor.customerId(), offset);

            if (rows.isEmpty()) {
                boolean hasAny = hasCustomerFilters
                    && repository.hasAnyCustomerIssuedInvoice(actor.hostId(), actor.customerId());
                emptyMessage = hasAny ? EMPTY_FILTER_RESULT : EMPTY_CUSTOMER_NO_ISSUED;
            }
        } else {
            String lifecycle = effective.lifecycle() == null ? null : effective.lifecycle().name();
            String search = effective.q() == null || effective.q().isBlank() ? null : effective.q().strip();

            rows = repository.findHostPage(today, actor.hostId(), effective.buildingId(), effective.roomId(),
                monthStart, monthEnd, lifecycle, paymentStatus, effective.overdue(), search, offset);

            var summaryRow = repository.summarizeHostInvoices(today, actor.hostId(), effective.buildingId(),
                effective.roomId(), monthStart, monthEnd, lifecycle, paymentStatus, effective.overdue(), search);
            summary = summaryRow == null
                ? new Summary(BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, 0L, 0L)
                : new Summary(
                    nonNull(summaryRow.getTotalReceivable()),
                    nonNull(summaryRow.getTotalPaid()),
                    nonNull(summaryRow.getTotalRemaining()),
                    summaryRow.getOverdueCount(),
                    summaryRow.getIssuedCount()
                );

            if (rows.isEmpty()) {
                emptyMessage = EMPTY_FILTER_RESULT;
            }
        }

        List<Map<String, Object>> items = rows.stream().limit(PAGE_SIZE).map(InvoiceQueryServiceImpl::mapRow).toList();
        return new Page(items, page, rows.size() > PAGE_SIZE, summary, emptyMessage);
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    @Override
    public Detail detail(AccountRole role, UUID id) {
        var actor = access.require(role);
        var row = repository.findDetail(id, actor.hostId(), actor.customerId()).orElse(null);
        if (row == null) throw inaccessible(role, id, actor);

        String lifecycle = row.getLifecycle();
        boolean issued = "ISSUED".equals(lifecycle);
        if (!issued && role == AccountRole.CUSTOMER) throw missing();

        InvoiceIssuanceService.Snapshot snapshot = parseSnapshot(row.getSnapshot());
        var payments = repository.findPaymentHistory(id, actor.hostId(), actor.customerId()).stream()
            .map(InvoiceQueryServiceImpl::mapPayment)
            .toList();

        BigDecimal paid = payments.stream()
            .filter(payment -> "CONFIRMED".equals(payment.get("status")))
            .map(payment -> (BigDecimal) payment.get("amount"))
            .reduce(BigDecimal.ZERO, BigDecimal::add);

        List<InvoiceIssuanceService.Line> lines = snapshot == null ? List.of() : snapshot.lines();
        BigDecimal total = snapshot == null ? null : BigDecimal.valueOf(snapshot.total());
        Map<String, Object> invoice = mapRow(row);

        if (!issued) {
            var review = drafts.review(id);
            var calculation = review.calculation();
            invoice.put("version", review.version());
            invoice.put("requiresRecalculation", review.requiresRecalculation());
            invoice.put("isStale", review.stale());
            invoice.put("changedSources", review.changedSources());
            invoice.put("canIssue", review.canIssue());
            invoice.put("calculationMessage", review.message());
            invoice.put("calculation", calculation);
            invoice.put("calculationStatus", calculation == null ? null : calculation.status());
            if (calculation != null) {
                total = calculation.total() == null ? null : BigDecimal.valueOf(calculation.total());
                lines = calculation.lines().stream().map(InvoiceDraftService.Line::value).toList();
            }
        }

        BigDecimal remaining = total == null ? null : total.subtract(paid).max(BigDecimal.ZERO);
        String paymentStatus = !issued || remaining == null ? null : remaining.signum() == 0 ? "PAID"
            : paid.signum() == 0 ? "UNPAID" : "PARTIALLY_PAID";

        LocalDate dueDate = row.getDueDate();
        LocalDate today = access.today();
        boolean isOverdue = issued && dueDate != null && dueDate.isBefore(today)
            && remaining != null && remaining.signum() > 0;
        long overdueDays = isOverdue ? ChronoUnit.DAYS.between(dueDate, today) : 0L;

        invoice.put("dueDate", dueDate);
        invoice.put("scheduledBillingDate", row.getScheduledBillingDate());
        invoice.put("total", total);
        invoice.put("paid_amount", paid);
        invoice.put("remaining", issued ? remaining : null);
        invoice.put("payment_status", paymentStatus);
        invoice.put("is_overdue", isOverdue);
        invoice.put("overdue_days", overdueDays);

        if (snapshot != null) {
            invoice.put("room_code", snapshot.roomCode());
            invoice.put("building_name", snapshot.buildingName());
            if (snapshot.customer() != null && snapshot.customer().fullName() != null) {
                invoice.put("customer_name", snapshot.customer().fullName());
            }
            if (snapshot.contract() != null) {
                if (snapshot.contract().contractNumber() != null) {
                    invoice.put("contract_number", snapshot.contract().contractNumber());
                }
                if (snapshot.contract().rentalStatus() != null) {
                    invoice.put("rental_status", snapshot.contract().rentalStatus());
                }
            }
        }

        var transfer = qr.transfer(id, lifecycle, snapshot, row.getPaymentReference(), remaining);

        List<Map<String, Object>> pendingTransfers = List.of();
        if (issued && row.getPaymentReference() != null && !row.getPaymentReference().isBlank()
            && remaining != null && remaining.signum() > 0) {
            pendingTransfers = repository.findPendingBankTransfers(actor.hostId(), row.getPaymentReference()).stream()
                .map(InvoiceQueryServiceImpl::mapPendingTransfer)
                .toList();
        }
        if (!pendingTransfers.isEmpty()) {
            invoice.put("pending_transfer_notice", "Đang có giao dịch chuyển khoản chờ chủ nhà đối soát.");
        }

        if (paymentProofRepository != null && issued && remaining != null && remaining.signum() > 0) {
            paymentProofRepository.findFirstByInvoiceIdAndStatusOrderByCreatedAtDesc(id, ProofStatus.PENDING_HOST_APPROVAL)
                .ifPresent(pendingProof -> {
                    invoice.put("display_status", "PENDING_CONFIRMATION");
                    invoice.put("pending_proof_notice", "Đang chờ chủ trọ xác nhận");
                    invoice.put("pending_proof_id", pendingProof.getId());
                    invoice.put("pending_proof_amount", pendingProof.getSubmittedAmount());
                });
        }

        return new Detail(invoice, lines, payments, transfer, issued && snapshot == null, pendingTransfers);
    }

    private ResponseStatusException inaccessible(AccountRole role, UUID id, Actor actor) {
        String existingLifecycle = repository.findLifecycleById(id).orElse(null);
        if (existingLifecycle == null) {
            return missing();
        }
        if (role == AccountRole.CUSTOMER && !"ISSUED".equals(existingLifecycle)) {
            return missing();
        }
        log.warn("SECURITY_AUDIT invoice_access_denied actorAccountId={} role={} hostId={} customerId={} invoiceId={}",
            actor.accountId(), role, actor.hostId(), actor.customerId(), id);
        try {
            auditTx.executeWithoutResult(tx -> repository.insertSecurityAudit(
                UUID.randomUUID(),
                actor.accountId(),
                role.name(),
                actor.hostId(),
                actor.customerId(),
                "INVOICE",
                id,
                "INVOICE_ACCESS_DENIED",
                "Truy cập hóa đơn ngoài phạm vi quyền hạn bị từ chối.",
                clock.instant()
            ));
        } catch (RuntimeException auditEx) {
            log.warn("Failed to persist security audit log for invoice {}", id, auditEx);
        }
        return new ResponseStatusException(HttpStatus.FORBIDDEN, "Bạn không có quyền truy cập vào hóa đơn này.");
    }

    static ResponseStatusException inaccessible(InvoiceStore store, UUID id, Actor actor) {
        if (!store.exists(id)) {
            return missing();
        }
        log.warn("SECURITY_AUDIT invoice_access_denied actorAccountId={} hostId={} customerId={} invoiceId={}",
            actor.accountId(), actor.hostId(), actor.customerId(), id);
        return new ResponseStatusException(HttpStatus.FORBIDDEN, "Bạn không có quyền truy cập vào hóa đơn này.");
    }

    private static ResponseStatusException missing() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Hóa đơn không tồn tại hoặc chưa được phát hành.");
    }

    private InvoiceIssuanceService.Snapshot parseSnapshot(String raw) {
        if (raw == null || raw.isBlank()) return null;
        try {
            return json.readValue(raw, InvoiceIssuanceService.Snapshot.class);
        } catch (RuntimeException ex) {
            log.warn("Failed to parse issued_snapshot JSON", ex);
            return null;
        }
    }

    private static Map<String, Object> mapLocation(LocationRow row) {
        var map = new LinkedHashMap<String, Object>();
        map.put("building_id", row.getBuildingId());
        map.put("building_name", row.getBuildingName());
        map.put("room_id", row.getRoomId());
        map.put("room_code", row.getRoomCode());
        return map;
    }

    private static Map<String, Object> mapRow(InvoiceRow row) {
        var map = new LinkedHashMap<String, Object>();
        map.put("id", row.getId());
        map.put("period_id", row.getPeriodId());
        map.put("number", row.getNumber());
        map.put("due_date", row.getDueDate());
        map.put("issued_at", row.getIssuedAt());
        map.put("issued_by", row.getIssuedBy());
        map.put("lifecycle", row.getLifecycle());
        map.put("payment_reference", row.getPaymentReference());
        map.put("draft_created_at", row.getDraftCreatedAt());
        map.put("past_due_confirmed", Boolean.TRUE.equals(row.getPastDueConfirmed()));
        map.put("past_due_reason", row.getPastDueReason());
        map.put("confirmed_payment_mode", row.getConfirmedPaymentMode());
        map.put("from_date", row.getFromDate());
        map.put("to_date", row.getToDate());
        map.put("cycle_start", row.getCycleStart());
        map.put("cycle_end", row.getCycleEnd());
        map.put("scheduled_billing_date", row.getScheduledBillingDate());
        map.put("room_id", row.getRoomId());
        map.put("room_code", row.getRoomCode());
        map.put("building_id", row.getBuildingId());
        map.put("building_name", row.getBuildingName());
        map.put("customer_name", row.getCustomerName());
        map.put("contract_number", row.getContractNumber());
        map.put("rental_status", row.getRentalStatus());
        map.put("total", row.getTotal());
        map.put("paid_amount", row.getPaidAmount());
        map.put("remaining", row.getRemaining());
        map.put("payment_status", row.getPaymentStatus());
        map.put("is_overdue", Boolean.TRUE.equals(row.getIsOverdue()));
        map.put("overdue_days", row.getOverdueDays() == null ? 0 : row.getOverdueDays());
        return map;
    }

    private static Map<String, Object> mapPayment(PaymentRow row) {
        var map = new LinkedHashMap<String, Object>();
        map.put("id", row.getId());
        map.put("paid_at", row.getPaidAt());
        map.put("amount", row.getAmount());
        map.put("method", row.getMethod());
        map.put("status", row.getStatus());
        map.put("receipt_id", row.getReceiptId());
        map.put("note", row.getNote());
        String cancelReason = row.getCancelReason() != null ? row.getCancelReason()
            : "VOIDED".equals(row.getStatus()) ? row.getNote() : null;
        map.put("cancel_reason", cancelReason);
        return map;
    }

    private static Map<String, Object> mapPendingTransfer(PendingTransferRow row) {
        var map = new LinkedHashMap<String, Object>();
        map.put("id", row.getId());
        map.put("amount", row.getAmount());
        map.put("occurred_at", row.getOccurredAt());
        map.put("received_at", row.getReceivedAt());
        map.put("status", row.getStatus());
        map.put("content", row.getContent());
        map.put("source_name", row.getSourceName());
        return map;
    }

    private static BigDecimal nonNull(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }
}
