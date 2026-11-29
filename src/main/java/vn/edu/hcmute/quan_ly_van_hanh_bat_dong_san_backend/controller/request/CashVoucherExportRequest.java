package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request;

import java.util.UUID;

public record CashVoucherExportRequest(
        UUID templateVersionId,
        String format
) {}
