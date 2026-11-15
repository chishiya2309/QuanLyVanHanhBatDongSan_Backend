package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service;

import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.TerminationRecord;

/**
 * Phân hệ Thu chi / Tiền mặt (FC-09-21 - CashEntry)
 * Khi thanh lý hợp đồng thuê:
 * - Nếu refundDue > 0: tạo phiếu Chi hoàn cọc
 * - Nếu refundDue < 0: tạo phiếu Thu bù công nợ/bồi thường
 * Đánh dấu excludeFromProfit = true (không tính vào doanh thu/lợi nhuận kinh doanh).
 */
public interface SettlementFinanceSyncService {

    void syncSettlementFinance(TerminationRecord record);
}
