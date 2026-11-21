package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model;

import lombok.Getter;

@Getter
public enum TemplateType {
    DEPOSIT_CONTRACT("Hợp đồng đặt cọc"),
    RENTAL_CONTRACT("Hợp đồng thuê"),
    HANDOVER("Biên bản bàn giao"),
    INVOICE("Hóa đơn thanh toán"),
    RECEIPT("Phiếu thu"),
    DISBURSEMENT("Phiếu chi");

    private final String displayName;

    TemplateType(String displayName) {
        this.displayName = displayName;
    }
}

