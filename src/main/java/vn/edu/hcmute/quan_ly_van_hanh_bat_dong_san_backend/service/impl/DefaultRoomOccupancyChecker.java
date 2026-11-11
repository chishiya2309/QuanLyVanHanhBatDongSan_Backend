package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.DepositStatus;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.DepositContractRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.RoomOccupancyChecker;

import java.util.UUID;

@Component
@RequiredArgsConstructor
public class DefaultRoomOccupancyChecker implements RoomOccupancyChecker {

    private final DepositContractRepository depositContractRepository;

    @Override
    public boolean hasActiveContractOrReservation(UUID roomId) {
        return hasActiveTenancy(roomId) || hasActiveReservation(roomId);
    }

    @Override
    public boolean hasActiveTenancy(UUID roomId) {
        // Mặc định trả về false khi module hợp đồng thuê (UC27/UC28) chưa phát sinh bảng room_tenancies trong DB
        return false;
    }

    @Override
    public boolean hasActiveReservation(UUID roomId) {
        if (roomId == null) {
            return false;
        }
        return depositContractRepository.existsByRoom_IdAndStatus(roomId, DepositStatus.RESERVED);
    }
}
