package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response;

import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.*;
import io.swagger.v3.oas.annotations.media.Schema;

public record RoomServiceConfigurationResponse(UUID roomId, String roomCode, String roomName,
        UUID buildingId, String buildingName, List<Item> services) {
    public enum PriceSource { ROOM, BUILDING, CATALOG }
    @Schema(name = "RoomServiceConfigurationItem")
    public record Item(UUID serviceId, UUID configurationId, String name, String unit, ChargeMethod method,
            RoomServiceSource serviceSource, boolean enabled, BigDecimal unitPrice, PriceSource priceSource,
            BigDecimal roomPrice, BigDecimal buildingPrice, BigDecimal catalogPrice, BigDecimal inheritedPrice,
            Instant appliedAt, Instant effectiveFrom, String version) {}
    @Schema(name = "AvailableRoomServicesResponse")
    public record Available(UUID roomId, List<Candidate> services) {}
    @Schema(name = "AvailableRoomServiceItem")
    public record Candidate(UUID serviceId, String name, String unit, ChargeMethod method,
            BigDecimal unitPrice, PriceSource priceSource, String version) {}
}
