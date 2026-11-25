package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AccountRole;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.InvoiceFilters;

public interface InvoiceQueryService {
    default List<Map<String, Object>> locations() {
        return locations(AccountRole.HOST);
    }

    List<Map<String, Object>> locations(AccountRole role);

    Page list(AccountRole role, InvoiceFilters filters);

    Detail detail(AccountRole role, UUID id);

    record Summary(BigDecimal totalReceivable, BigDecimal totalPaid, BigDecimal totalRemaining,
                   long overdueCount, long issuedCount) {}

    record Page(List<Map<String, Object>> items, int page, boolean hasNext,
                Summary summary, String emptyMessage) {
        public Page(List<Map<String, Object>> items, int page, boolean hasNext) {
            this(items, page, hasNext, null, null);
        }
    }

    record Detail(Map<String, Object> invoice, List<InvoiceIssuanceService.Line> lines,
                  List<Map<String, Object>> payments, PaymentQRService.Transfer transfer,
                  boolean missingSnapshot, List<Map<String, Object>> pendingTransfers) {
        public Detail(Map<String, Object> invoice, List<InvoiceIssuanceService.Line> lines,
                      List<Map<String, Object>> payments, PaymentQRService.Transfer transfer,
                      boolean missingSnapshot) {
            this(invoice, lines, payments, transfer, missingSnapshot, List.of());
        }
    }
}
