package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response;

import java.util.List;
import java.util.UUID;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.FundingType;

public final class FundingDtos {
    public record Bank(String bankCode, String name) {}
    public record Details(String bankCode, String accountNumber, String accountHolder) {}
    public record Source(UUID id, String name, FundingType type, Details bankDetails, boolean active,
                         boolean hasTransactions, long version, boolean canEditBankDetails) {}
    public record AffectedRoom(UUID roomId, String roomCode, String roomName, String buildingName, String defaultRole) {}
    public record Impact(UUID sourceId, boolean active, long version, List<AffectedRoom> affectedRooms,
                         int totalRooms, String warning, String confirmationToken) {}
    private FundingDtos() {}
}
