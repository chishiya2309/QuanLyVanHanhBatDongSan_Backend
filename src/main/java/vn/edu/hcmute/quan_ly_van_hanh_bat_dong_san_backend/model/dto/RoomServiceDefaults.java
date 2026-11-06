package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto;

import java.time.Instant;
import java.util.*;

/** Internal preparation token valid only in the transaction retaining Host/catalog locks. Never HTTP input. */
public record RoomServiceDefaults(UUID hostId, UUID buildingId, Instant at, List<UUID> serviceIds) {
    public RoomServiceDefaults { serviceIds = List.copyOf(serviceIds); }
}
