package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl;

import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.InvoiceIssuanceService;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.InvoiceQueryService;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.InvoiceDraftService;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.PaymentQRService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.ObjectMapper;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AccountRole;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.provisional.security.ProvisionalAccess;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.provisional.security.ProvisionalAccess.Actor;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.InvoiceFilters;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.InvoiceStore;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;

@Service
@RequiredArgsConstructor
@Slf4j
public class InvoiceQueryServiceImpl implements InvoiceQueryService {
    private static final int PAGE_SIZE = 20;
    private final InvoiceStore store;
    private final ProvisionalAccess access;
    private final InvoiceDraftService drafts;
    private final PaymentQRService qr;
    private final ObjectMapper json;


    @Transactional(readOnly = true)
    @Override
    public List<Map<String, Object>> locations() {
        return store.locations(access.require(AccountRole.HOST).hostId());
    }

    @Transactional(readOnly = true)
    @Override
    public Page list(AccountRole role, InvoiceFilters filters) {
        var actor = access.require(role);
        int page = filters.page() == null ? 0 : filters.page();
        if (page < 0) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Trang không hợp lệ.");
        var items = store.list(actor, filters, access.today(), (long) page * PAGE_SIZE);
        return new Page(items.stream().limit(PAGE_SIZE).toList(), page, items.size() > PAGE_SIZE);
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    @Override
    public Detail detail(AccountRole role, UUID id) {
        var actor = access.require(role);
        var invoice = store.detail(id, actor);
        if (invoice == null) throw inaccessible(store, id, actor);
        String lifecycle = (String) invoice.get("lifecycle");
        boolean issued = "ISSUED".equals(lifecycle);
        if (!issued && role == AccountRole.CUSTOMER) throw missing();

        var snapshotText = (String) invoice.remove("snapshot");
        var snapshot = snapshotText == null ? null : json.readValue(snapshotText, InvoiceIssuanceService.Snapshot.class);
        var payments = store.payments(id, actor);
        var paid = payments.stream().filter(payment -> "CONFIRMED".equals(payment.get("status")))
            .map(payment -> BigDecimal.valueOf(((Number) payment.get("amount")).longValue()))
            .reduce(BigDecimal.ZERO, BigDecimal::add);
        List<InvoiceIssuanceService.Line> lines = snapshot == null ? List.of() : snapshot.lines();
        BigDecimal total = snapshot == null ? null : BigDecimal.valueOf(snapshot.total());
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
                lines = calculation.lines().stream().map(line -> line.value()).toList();
            }
        }
        BigDecimal remaining = total == null ? null : total.subtract(paid).max(BigDecimal.ZERO);
        String status = !issued || remaining == null ? null : remaining.signum() == 0 ? "PAID"
            : paid.signum() == 0 ? "UNPAID" : "PARTIALLY_PAID";
        var dueDate = (java.sql.Date) invoice.get("due_date");
        var scheduledDate = (java.sql.Date) invoice.get("scheduled_billing_date");
        LocalDate today = access.today();
        invoice.put("dueDate", dueDate == null ? null : dueDate.toLocalDate());
        invoice.put("scheduledBillingDate", scheduledDate == null ? null : scheduledDate.toLocalDate());
        invoice.put("total", total);
        invoice.put("paid_amount", paid);
        invoice.put("remaining", issued ? remaining : null);
        invoice.put("payment_status", status);
        invoice.put("is_overdue", issued && dueDate != null && dueDate.toLocalDate().isBefore(today)
            && remaining != null && remaining.signum() > 0);
        if (snapshot != null) {
            invoice.put("room_code", snapshot.roomCode());
            invoice.put("building_name", snapshot.buildingName());
        }
        var transfer = qr.transfer(id, lifecycle, snapshot, (String) invoice.get("payment_reference"), remaining);
        return new Detail(invoice, lines, payments, transfer, issued && snapshot == null);
    }

    static ResponseStatusException inaccessible(InvoiceStore store, UUID id, Actor actor) {
        if (!store.exists(id)) return missing();
        log.warn("Invoice access denied for account {} and invoice {}", actor.accountId(), id);
        return new ResponseStatusException(HttpStatus.FORBIDDEN, "Bạn không có quyền truy cập vào hóa đơn này.");
    }

    private static ResponseStatusException missing() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Hóa đơn không tồn tại hoặc chưa được phát hành.");
    }
}
