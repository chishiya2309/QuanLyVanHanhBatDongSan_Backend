package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service;

import java.time.Instant;
import java.util.UUID;

public interface InvoiceCashLedger {
    UUID record(UUID paymentId, Scope scope, String note, Instant recordedAt);

    record Scope(UUID areaId, UUID buildingId, UUID roomId) {}
}
