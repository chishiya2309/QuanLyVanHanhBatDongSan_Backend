package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service;

import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.CashLedgerRequests.*;
import java.util.UUID;

public interface CashLedgerService {
    UUID receiveDeposit(String key, UUID depositId, Payment request);
    UUID receiveRentalDeposit(String key, UUID rentalContractId, Payment request);
    UUID refundDeposit(String key, UUID settlementId, Payment request);
    UUID refundCancelledDeposit(String key, UUID depositId, Payment request);
    UUID manual(String key, Manual request);
    UUID transfer(String key, Transfer request);
    UUID correct(String key, UUID entryId, Correction request);
}

