package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl;

import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.ObjectMapper;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AccountRole;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.provisional.security.ProvisionalAccess;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.InvoiceStore;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.PaymentPolicyStore;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.InvoiceDraftService;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.InvoiceIssuanceService;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.PaymentInstructionsFactory;

import java.math.BigInteger;
import java.sql.Date;
import java.time.Clock;
import java.time.LocalDate;
import java.util.Locale;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class InvoiceIssuanceServiceImpl implements InvoiceIssuanceService {
    private final InvoiceStore store;
    private final ProvisionalAccess access;
    private final InvoiceDraftService drafts;
    private final PaymentInstructionsFactory instructionsFactory;
    private final PaymentPolicyStore paymentPolicies;
    private final ObjectMapper json;
    private final Clock clock;

    @Override
    public UUID draft(UUID periodId) {
        return drafts.create(periodId, null, false).invoiceId();
    }

    @Transactional
    @Override
    public void issue(UUID invoiceId, LocalDate dueDate, boolean confirmPastDue) {
        var actor = access.require(AccountRole.HOST);
        UUID periodId = store.scopedPeriod(invoiceId, actor.hostId());
        if (periodId == null) throw InvoiceQueryServiceImpl.inaccessible(store, invoiceId, actor);
        var context = store.draftDefaults(periodId, actor.hostId());
        if (context == null) throw InvoiceQueryServiceImpl.inaccessible(store, invoiceId, actor);
        UUID room = (UUID) context.get("room_id");
        // Meter and room-policy writers acquire the room before the billing period.
        paymentPolicies.room(actor.hostId(), room, true);
        var period = store.lockPeriod(periodId, actor.hostId());
        var state = store.draftState(invoiceId);
        if (period == null || state == null) throw InvoiceQueryServiceImpl.inaccessible(store, invoiceId, actor);
        if ("ISSUED".equals(state.get("lifecycle"))) return;
        if (!"OPEN".equals(period.get("status")))
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Kỳ tính tiền đã chốt.");
        var review = drafts.review(invoiceId);
        if (review.requiresRecalculation() || review.calculation().status() != InvoiceDraftService.Status.COMPLETE)
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Hãy tính lại và xử lý các lỗi hóa đơn trước khi phát hành.");

        LocalDate savedDue = state.get("due_date") instanceof Date date ? date.toLocalDate() : null;
        LocalDate due = dueDate == null ? savedDue : dueDate;
        boolean acknowledged = confirmPastDue || due != null && due.equals(savedDue)
            && Boolean.TRUE.equals(state.get("draft_past_due_confirmed"));
        if (due == null || due.getYear() < 1 || due.getYear() > 9999 || due.isBefore(access.today()) && !acknowledged)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Hãy nhập ngày đến hạn hợp lệ hoặc xác nhận ngày đã qua.");

        var calculation = review.calculation();
        var instructions = calculation.total() == 0 ? null : instructionsFactory.create(room);
        String bin = instructions == null || instructions.bankRecipient() == null ? null
            : store.bankBin(instructions.bankRecipient().bankCode());
        if (instructions != null && instructions.allowTransfer() && bin == null)
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Ngân hàng nhận chưa có mã BIN.");
        var snapshot = new Snapshot(calculation.total(), calculation.lines().stream().map(InvoiceDraftService.Line::value).toList(),
            instructions, bin, (String) context.get("room_code"), (String) context.get("building_name"));
        var current = drafts.review(invoiceId);
        if (current.requiresRecalculation())
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Dữ liệu nguồn đã thay đổi. Hãy tính lại hóa đơn.");
        String compactId = invoiceId.toString().replace("-", "");
        String reference = new BigInteger(compactId, 16).toString(36).toUpperCase(Locale.ROOT);
        store.issue(invoiceId, periodId, "HD" + compactId.toUpperCase(Locale.ROOT), due, reference,
            json.writeValueAsString(snapshot), clock.instant());
    }
}
