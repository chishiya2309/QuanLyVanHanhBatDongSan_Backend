package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.TerminationRecord;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.SettlementFinanceSyncService;

import java.math.BigDecimal;

@Component
@Slf4j
public class DefaultSettlementFinanceSyncService implements SettlementFinanceSyncService {

    @Override
    public void syncSettlementFinance(TerminationRecord record) {
        if (record == null) {
            return;
        }
        BigDecimal refundDue = record.getRefundDue();
        String contractNumber = record.getRentalContract() != null ? record.getRentalContract().getContractNumber() : "N/A";

        if (refundDue != null && refundDue.compareTo(BigDecimal.ZERO) > 0) {
            // Chi hoàn cọc cho khách thuê
            log.info("[FC-09-21] Ghi nhận bút toán CHI hoàn cọc: contractNumber={}, refundDue={}, excludeFromProfit=true",
                    contractNumber, refundDue);
        } else if (refundDue != null && refundDue.compareTo(BigDecimal.ZERO) < 0) {
            // Thu bù công nợ / bồi thường hư hại từ khách thuê
            BigDecimal amountToCollect = refundDue.abs();
            log.info("[FC-09-21] Ghi nhận bút toán THU bù công nợ/bồi thường: contractNumber={}, amountToCollect={}, excludeFromProfit=true",
                    contractNumber, amountToCollect);
        } else {
            log.info("[FC-09-21] Quyết toán thanh lý cân bằng (refundDue=0): contractNumber={}", contractNumber);
        }
    }
}
