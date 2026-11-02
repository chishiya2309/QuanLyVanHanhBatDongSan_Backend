package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service;

import java.util.UUID;

public interface RoomOccupancyChecker {

    boolean hasActiveContractOrReservation(UUID roomId);

    boolean hasActiveTenancy(UUID roomId);

    boolean hasActiveReservation(UUID roomId);
}

