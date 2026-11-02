package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl;

import org.springframework.stereotype.Component;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.RoomOccupancyChecker;

import java.util.UUID;

@Component
public class DefaultRoomOccupancyChecker implements RoomOccupancyChecker {

    @Override
    public boolean hasActiveContractOrReservation(UUID roomId) {
        return hasActiveTenancy(roomId) || hasActiveReservation(roomId);
    }

    @Override
    public boolean hasActiveTenancy(UUID roomId) {
        // Mặc định trả về false khi các module hợp đồng (UC2x/UC3x) chưa phát sinh bảng room_tenancies trong DB
        return false;
    }

    @Override
    public boolean hasActiveReservation(UUID roomId) {
        // Mặc định trả về false khi các module đặt cọc (UC2x/UC3x) chưa phát sinh bảng deposit_contracts trong DB
        return false;
    }
}

