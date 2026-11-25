package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.PaymentInstructions;

public interface InvoiceIssuanceService {
    UUID draft(UUID periodId);

    default void issue(UUID invoiceId, LocalDate dueDate) {
        issue(invoiceId, dueDate, false);
    }

    void issue(UUID invoiceId, LocalDate dueDate, boolean confirmPastDue);

    record Line(String name, BigDecimal quantity, BigDecimal unitPrice, Long amount, Object basis) {}
    record Snapshot(long total, List<Line> lines, PaymentInstructions instructions, String bankBin,
                    String roomCode, String buildingName) {}
}
