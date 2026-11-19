package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl;

import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.InvoiceIssuanceService;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.PaymentInstructionsFactory;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.ObjectMapper;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AccountRole;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.PaymentInstructions;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.provisional.security.ProvisionalAccess;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.provisional.service.ProvisionalChargeService;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.InvoiceStore;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.RoundingMode;
import java.sql.Date;
import java.time.Clock;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.*;

@Service
@RequiredArgsConstructor
public class InvoiceIssuanceServiceImpl implements InvoiceIssuanceService {
    private final InvoiceStore store;
    private final ProvisionalAccess access;
    private final ProvisionalChargeService provisional;
    private final PaymentInstructionsFactory instructionsFactory;
    private final ObjectMapper json;
    private final Clock clock;


    @Transactional
    @Override
    public UUID draft(UUID periodId) {
        var actor = access.require(AccountRole.HOST);
        var period = store.lockPeriod(periodId, actor.hostId());
        if (period == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy kỳ tính tiền.");
        UUID existing = store.findByPeriod(periodId);
        if (existing != null) return existing;
        requireOpen(period);
        UUID id = UUID.randomUUID();
        store.createDraft(id, periodId, number(id));
        return id;
    }

    @Transactional
    @Override
    public void issue(UUID invoiceId, LocalDate dueDate) {
        var actor = access.require(AccountRole.HOST);
        UUID periodId = store.scopedPeriod(invoiceId, actor.hostId());
        if (periodId == null) throw InvoiceQueryServiceImpl.inaccessible(store, invoiceId, actor);
        var period = store.lockPeriod(periodId, actor.hostId());
        if (period == null) throw InvoiceQueryServiceImpl.inaccessible(store, invoiceId, actor);
        String lifecycle = store.lockLifecycle(invoiceId);
        if ("ISSUED".equals(lifecycle)) return;
        requireOpen(period);
        if (dueDate == null || dueDate.isBefore(access.today())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Hạn thanh toán phải từ hôm nay trở đi.");
        }
        var snapshot = snapshot(period, periodId, true);
        String reference = new BigInteger(invoiceId.toString().replace("-", ""), 16).toString(36).toUpperCase(Locale.ROOT);
        store.issue(invoiceId, periodId, number(invoiceId), dueDate, reference, json.writeValueAsString(snapshot), clock.instant());
    }

    @Override
    public Snapshot snapshot(Map<String, Object> period, UUID periodId, boolean issuing) {
        var charges = provisional.getHostProvisionalDetail(periodId);
        var occupiedDays = BigDecimal.valueOf(days(period, "from_date", "to_date"));
        var cycleDays = BigDecimal.valueOf(days(period, "cycle_start", "cycle_end"));
        var fraction = occupiedDays.divide(cycleDays, 12, RoundingMode.HALF_UP);
        var rent = (BigDecimal) period.get("rent");
        long rentAmount = rent.multiply(occupiedDays).divide(cycleDays, 0, RoundingMode.HALF_UP).longValueExact();
        var lines = new ArrayList<Line>();
        lines.add(new Line("Tiền thuê", fraction, rent, rentAmount,
            Map.of("tenancyId", charges.tenancyId(), "cycleStart", charges.cycleStart(), "cycleEnd", charges.cycleEnd())));
        long total = rentAmount;
        for (var item : charges.items()) {
            if (issuing && item.amount() == null) throw new ResponseStatusException(HttpStatus.CONFLICT, "Kỳ còn dòng phí thiếu dữ liệu.");
            lines.add(new Line(item.itemName(), item.quantity(), item.unitPrice() == null ? null : BigDecimal.valueOf(item.unitPrice()),
                item.amount(), issuing ? item : null));
            if (item.amount() != null) total = Math.addExact(total, item.amount());
        }
        if (issuing && total < 0) throw new ResponseStatusException(HttpStatus.CONFLICT, "Tổng tiền hóa đơn không được âm.");
        var instructions = issuing ? instructionsFactory.create(charges.roomId()) : null;
        String bin = instructions == null || instructions.bankRecipient() == null ? null :
            store.bankBin(instructions.bankRecipient().bankCode());
        if (instructions != null && instructions.allowTransfer() && bin == null) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Ngân hàng nhận chưa có mã BIN.");
        }
        return new Snapshot(total, List.copyOf(lines), instructions, bin, charges.roomCode(), charges.buildingName());
    }

    private String number(UUID id) {
        return "HD" + id.toString().replace("-", "").toUpperCase(Locale.ROOT);
    }

    private long days(Map<String, Object> values, String start, String end) {
        return ChronoUnit.DAYS.between(((Date) values.get(start)).toLocalDate(), ((Date) values.get(end)).toLocalDate());
    }

    private void requireOpen(Map<String, Object> period) {
        if (!"OPEN".equals(period.get("status"))) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Kỳ tính tiền đã chốt.");
        }
    }
}
