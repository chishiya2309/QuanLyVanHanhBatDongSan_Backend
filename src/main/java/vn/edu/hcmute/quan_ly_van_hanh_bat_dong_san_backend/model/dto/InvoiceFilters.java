package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto;

import java.time.YearMonth;
import java.util.UUID;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.InvoiceLifecycle;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.InvoicePaymentStatus;

public record InvoiceFilters(Integer page, UUID buildingId, UUID roomId, YearMonth month,
                             InvoiceLifecycle lifecycle, InvoicePaymentStatus paymentStatus,
                             Boolean overdue, String q, Boolean debtOnly) {
    public InvoiceFilters(Integer page, UUID buildingId, UUID roomId, YearMonth month,
                          InvoiceLifecycle lifecycle, InvoicePaymentStatus paymentStatus,
                          Boolean overdue, String q) {
        this(page, buildingId, roomId, month, lifecycle, paymentStatus, overdue, q, null);
    }
}
