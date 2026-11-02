package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.RoomStateRecord;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.RoomStatus;

import java.time.Instant;
import java.util.UUID;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Schema(description = "Mục lịch sử biến động trạng thái phòng")
public class RoomStateHistoryItemResponse {

    @Schema(description = "ID bản ghi lịch sử")
    private UUID id;

    @Schema(description = "Trạng thái trước khi đổi")
    private RoomStatus fromStatus;

    @Schema(description = "Trạng thái sau khi đổi")
    private RoomStatus toStatus;

    @Schema(description = "Thời điểm thay đổi")
    private Instant changedAt;

    @Schema(description = "Lý do thay đổi")
    private String reason;

    @Schema(description = "Tên tài khoản người thực hiện thay đổi")
    private String actorName;

    public static RoomStateHistoryItemResponse from(RoomStateRecord record) {
        if (record == null) return null;
        var actor = record.getActorAccount();
        String actorName = actor != null ? actor.getLoginName() : null;

        return RoomStateHistoryItemResponse.builder()
                .id(record.getId())
                .fromStatus(record.getFromStatus())
                .toStatus(record.getToStatus())
                .changedAt(record.getChangedAt())
                .reason(record.getReason())
                .actorName(actorName)
                .build();
    }
}
