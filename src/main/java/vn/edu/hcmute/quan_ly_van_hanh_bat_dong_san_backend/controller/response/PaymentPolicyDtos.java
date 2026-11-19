package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.util.List;
import java.util.UUID;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.FundingType;

public final class PaymentPolicyDtos {
    public record Source(UUID id, String name, FundingType type, boolean active, FundingDtos.Details bankDetails) {}
    public record Policy(boolean allowCash, boolean allowTransfer, Source cashDefault, Source bankDefault) {}
    @JsonInclude(JsonInclude.Include.ALWAYS)
    public record RoomPolicy(UUID roomId, String roomCode, String roomName, UUID buildingId, String buildingName,
                             boolean configured, Policy policy, Long version) {}
    public record AppliedRoom(UUID roomId, String roomCode, String roomName) {}
    public record Application(int count, List<AppliedRoom> rooms) {
        public Application { rooms = List.copyOf(rooms); }
    }
    private PaymentPolicyDtos() {}
}
