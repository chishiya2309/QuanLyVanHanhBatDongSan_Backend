package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.*;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Schema(description = "Lịch sử lưu trú và lịch sử biến động trạng thái phòng")
public class RoomHistoryResponse {

    @Schema(description = "ID phòng")
    private UUID roomId;

    @Schema(description = "Mã phòng")
    private String roomCode;

    @Schema(description = "Lịch sử lưu trú / thuê phòng")
    @Builder.Default
    private List<TenancyHistoryItemResponse> tenancyHistory = new ArrayList<>();

    @Schema(description = "Lịch sử biến động trạng thái phòng")
    @Builder.Default
    private List<RoomStateHistoryItemResponse> stateHistory = new ArrayList<>();
}

