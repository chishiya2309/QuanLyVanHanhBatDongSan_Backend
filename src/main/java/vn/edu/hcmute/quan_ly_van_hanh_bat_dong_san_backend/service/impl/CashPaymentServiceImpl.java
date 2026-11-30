package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl;

import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.CashPaymentService;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.InvoiceCashLedger;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.NotificationService;
import lombok.RequiredArgsConstructor;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.ObjectMapper;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AccountRole;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.FundingSource;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.Payment;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.FundingType;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.provisional.security.ProvisionalAccess;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.InvoiceRequests.Request;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.CashPaymentFailure;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.InvoicePaymentStatus;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.CashPaymentRepository.InvoiceContext;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.CashPaymentStore;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class CashPaymentServiceImpl implements CashPaymentService {
    private static final String STALE =
        "Dữ liệu hóa đơn vừa được cập nhật từ một giao dịch khác. Vui lòng kiểm tra lại số dư nợ mới nhất trước khi tiếp tục.";
    private final CashPaymentStore store;
    private final EntityManager entities;
    private final ProvisionalAccess access;
    private final InvoiceCashLedger ledger;
    private final NotificationService notificationService;
    private final ObjectMapper json;
    private final Clock clock;

    private record Balance(long total, long paid) {
        long remaining() { return Math.max(0, total - paid); }
    }

    @Transactional(readOnly = true)
    @Override
    public Context context(UUID invoiceId) {
        var actor = access.require(AccountRole.HOST);
        var invoice = store.invoice(invoiceId, actor.hostId());
        Balance balance = eligible(invoice);
        if (entities.createQuery("""
            select s.id from FundingSource s where s.host.id=:host and s.type=:type and s.active=true
            """, UUID.class).setParameter("host", actor.hostId()).setParameter("type", FundingType.CASH)
            .setMaxResults(1).getResultList().isEmpty()) {
            throw conflict("CASH_PAYMENT_NO_SOURCE", "Bạn cần ít nhất một nguồn tiền mặt đang hoạt động.");
        }
        return new Context(invoiceId, invoice.getNumber(), invoice.getRoomId(),
            invoice.getRoomCode(), balance.total(), balance.paid(), balance.remaining(),
            invoice.getDefaultSourceId(), clock.instant());
    }

    @Transactional
    @Override
    public Result record(UUID invoiceId, String key, Request request) {
        var actor = access.require(AccountRole.HOST);
        var scopedInvoice = store.invoice(invoiceId, actor.hostId());
        if (key == null || key.isBlank() || key.length() > 128) throw bad("Idempotency-Key phải có từ 1 đến 128 ký tự.");
        long amount = wholeVnd(request.amount());
        if (amount <= 0) throw new CashPaymentFailure(HttpStatus.BAD_REQUEST, "CASH_PAYMENT_INVALID_AMOUNT", "Số tiền thanh toán phải lớn hơn 0 đồng.");
        long expected = wholeVnd(request.expectedRemaining());
        var normalized = new Request(BigDecimal.valueOf(amount), request.fundingSourceId(), request.paidAt(),
            BigDecimal.valueOf(expected), request.note());
        String body = json.writeValueAsString(normalized);
        if (!store.reserve(actor.hostId(), key, invoiceId, body)) {
            String result = store.replay(actor.hostId(), key, invoiceId, body);
            if (result == null) throw conflict("CASH_PAYMENT_KEY_CONFLICT", "Idempotency-Key đã được sử dụng cho yêu cầu khác.");
            return json.readValue(result, Result.class);
        }
        if (!store.lockInvoice(invoiceId, actor.hostId())) throw conflict("CASH_PAYMENT_STALE", STALE);
        store.lockRoom(scopedInvoice.getRoomId());
        var invoice = store.invoice(invoiceId, actor.hostId());
        if ("ISSUED".equals(invoice.getLifecycle()) && invoice.getTotal() != null
            && balance(invoice).remaining() != expected) throw conflict("CASH_PAYMENT_STALE", STALE);
        Balance balance = eligible(invoice);
        if (amount > balance.remaining()) {
            throw new CashPaymentFailure(HttpStatus.BAD_REQUEST, "CASH_PAYMENT_EXCEEDS_REMAINING", "Số tiền thanh toán tiền mặt không được vượt quá số dư nợ còn lại của hóa đơn (tối đa "
                + balance.remaining() + " VND). Vui lòng trả lại tiền thừa cho khách và nhập đúng số tiền cần thanh toán.");
        }
        Instant now = clock.instant();
        if (request.paidAt().isAfter(now)) throw bad("Thời điểm thanh toán không được nằm trong tương lai.");
        var source = lockSource(actor.hostId(), request.fundingSourceId());
        UUID customer = invoice.getCustomerId();

        boolean partial = amount < balance.remaining();
        String number = invoice.getNumber();
        String entryNote = partial ? "Thu thanh toán đợt " + installment(invoiceId, actor.hostId())
            + " cho hóa đơn " + number : "Thu tiền thanh toán hóa đơn " + number + " - Phòng " + invoice.getRoomCode();
        Instant paidAt = request.paidAt().truncatedTo(ChronoUnit.MICROS);
        var payment = new Payment(actor.hostId(), source, invoiceId, amount, paidAt, request.note());
        entities.persist(payment);
        entities.flush();
        UUID entry = ledger.record(payment.getId(), new InvoiceCashLedger.Scope(invoice.getAreaId(),
            invoice.getBuildingId(), invoice.getRoomId()), entryNote, now);
        entities.flush();
        Balance updated = balance(store.invoice(invoiceId, actor.hostId()));
        InvoicePaymentStatus nextStatus = updated.remaining() == 0
            ? InvoicePaymentStatus.PAID
            : InvoicePaymentStatus.PARTIALLY_PAID;
        UUID receipt = notificationService.notifyPaymentConfirmed(new NotificationService.PaymentConfirmedEvent(
            payment.getId(),
            invoiceId,
            actor.hostId(),
            customer,
            number,
            invoice.getRoomCode(),
            invoice.getBuildingName(),
            BigDecimal.valueOf(amount),
            NotificationService.PaymentMethodType.CASH,
            paidAt,
            BigDecimal.valueOf(updated.paid()),
            BigDecimal.valueOf(updated.remaining()),
            nextStatus,
            invoice.getDueDate()
        ));
        var result = new Result(payment.getId(), entry, receipt, amount, paidAt, updated.paid(), updated.remaining(),
            nextStatus);
        store.saveResult(actor.hostId(), key, json.writeValueAsString(result));
        return result;
    }

    private FundingSource lockSource(UUID host, UUID source) {
        var matches = entities.createQuery("""
            select s from FundingSource s where s.id=:source and s.host.id=:host and s.type=:type
            """, FundingSource.class).setParameter("source", source).setParameter("host", host)
            .setParameter("type", FundingType.CASH).setLockMode(LockModeType.PESSIMISTIC_WRITE).getResultList();
        if (matches.isEmpty()) throw bad("Nguồn tiền mặt được chọn không hợp lệ.");
        FundingSource selected = matches.getFirst();
        if (!selected.isActive()) {
            throw conflict("CASH_PAYMENT_SOURCE_INACTIVE", "Nguồn tiền mặt được chọn đang ngừng hoạt động. Vui lòng chọn một nguồn tiền mặt đang hoạt động khác.");
        }
        return selected;
    }

    private long installment(UUID invoice, UUID host) {
        return entities.createQuery("""
            select count(p)+1 from FundingPayment p where p.invoiceId=:invoice and p.hostId=:host and p.status='CONFIRMED'
            """, Long.class).setParameter("invoice", invoice).setParameter("host", host).getSingleResult();
    }

    private static Balance eligible(InvoiceContext invoice) {
        if (!"ISSUED".equals(invoice.getLifecycle())) {
            throw conflict("CASH_PAYMENT_DRAFT", "Hóa đơn đang ở trạng thái nháp, vui lòng phát hành hóa đơn trước khi ghi nhận thanh toán.");
        }
        if (invoice.getTotal() == null) throw conflict("CASH_PAYMENT_MISSING_SNAPSHOT", "Hóa đơn chưa có dữ liệu phát hành.");
        Balance balance = balance(invoice);
        if (balance.remaining() == 0) {
            throw conflict("CASH_PAYMENT_SETTLED", "Hóa đơn này đã được thanh toán đầy đủ, không còn số dư nợ để thanh toán.");
        }
        if (!Boolean.TRUE.equals(invoice.getAllowCash())) {
            throw conflict("CASH_PAYMENT_DISABLED", "Phòng này không áp dụng phương thức thanh toán tiền mặt theo chính sách đã thiết lập.");
        }
        return balance;
    }

    private static Balance balance(InvoiceContext invoice) {
        return new Balance(invoice.getTotal(), invoice.getPaid().longValueExact());
    }

    private static long wholeVnd(BigDecimal value) {
        try {
            return value.longValueExact();
        } catch (ArithmeticException _) {
            throw bad("Số tiền phải là số nguyên VND trong phạm vi hợp lệ.");
        }
    }

    private static ResponseStatusException bad(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }

    private static ResponseStatusException conflict(String code, String message) {
        return new CashPaymentFailure(HttpStatus.CONFLICT, code, message);
    }
}
