package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.DepositStatus;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.DepositContractRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.RoomTenancyRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.RoomOccupancyChecker;

import java.util.UUID;

@Component
@RequiredArgsConstructor
public class DefaultRoomOccupancyChecker implements RoomOccupancyChecker {

    private final DepositContractRepository depositContractRepository;
    private final RoomTenancyRepository roomTenancyRepository;

    @Override
    public boolean hasActiveContractOrReservation(UUID roomId) {
        return hasActiveTenancy(roomId) || hasActiveReservation(roomId);
    }

    @Override
    public boolean hasActiveTenancy(UUID roomId) {
        if (roomId == null) {
            return false;
        }
        return roomTenancyRepository.existsActiveTenancyByRoomId(roomId);
    }

    @Override
    public boolean hasActiveReservation(UUID roomId) {
        if (roomId == null) {
            return false;
        }
        return depositContractRepository.existsByRoom_IdAndStatus(roomId, DepositStatus.RESERVED);
    }
}
