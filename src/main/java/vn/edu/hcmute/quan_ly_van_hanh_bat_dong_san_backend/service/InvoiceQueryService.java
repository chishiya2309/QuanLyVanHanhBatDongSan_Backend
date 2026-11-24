package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AccountRole;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.InvoiceFilters;

public interface InvoiceQueryService {
    List<Map<String, Object>> locations();

    Page list(AccountRole role, InvoiceFilters filters);

    Detail detail(AccountRole role, UUID id);

    record Page(List<Map<String, Object>> items, int page, boolean hasNext) {}
    record Detail(Map<String, Object> invoice, List<InvoiceIssuanceService.Line> lines,
                  List<Map<String, Object>> payments, PaymentQRService.Transfer transfer, boolean missingSnapshot) {}
}
