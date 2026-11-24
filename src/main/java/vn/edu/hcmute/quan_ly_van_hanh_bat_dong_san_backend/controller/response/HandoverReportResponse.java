package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.HandoverReport;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.HandoverType;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Schema(description = "Thông tin chi tiết biên bản bàn giao (UC32)")
public class HandoverReportResponse {

    @Schema(description = "ID biên bản bàn giao")
    private UUID id;

    @Schema(description = "ID hợp đồng thuê")
    private UUID contractId;

    @Schema(description = "Mã số hợp đồng thuê")
    private String contractNumber;

    @Schema(description = "ID lượt ở")
    private UUID tenancyId;

    @Schema(description = "ID phòng thuê")
    private UUID roomId;

    @Schema(description = "Mã phòng thuê")
    private String roomCode;

    @Schema(description = "Tên phòng thuê")
    private String roomName;

    @Schema(description = "Loại biên bản (MOVE_IN / MOVE_OUT)")
    private HandoverType type;

    @Schema(description = "Trạng thái đã khóa chính thức hay chưa (true: đã khóa, false: nháp)")
    private boolean confirmed;

    @Schema(description = "Thời điểm bàn giao")
    private Instant occurredAt;

    @Schema(description = "Hiện trạng chung của phòng")
    private String roomCondition;

    @Schema(description = "Thời điểm tạo / ghi nhận biên bản")
    private Instant recordedAt;

    @Schema(description = "Tên người tạo biên bản")
    private String createdByName;

    @Schema(description = "Danh sách hiện trạng tài sản bàn giao")
    @Builder.Default
    private List<HandoverAssetItemResponse> assetItems = new ArrayList<>();

    @Schema(description = "Danh sách snapshot chỉ số công tơ dịch vụ")
    @Builder.Default
    private List<HandoverMeterItemResponse> meterItems = new ArrayList<>();

    @Schema(description = "Tóm tắt danh sách tài sản suy giảm phẩm cấp / hư hỏng để phục vụ khấu trừ đền bù (UC31)")
    private String damagedAssetsSummary;

    @Schema(description = "Chi tiết tiêu thụ công tơ dịch vụ đo đếm giữa nhận và trả phòng")
    @Builder.Default
    private List<MeterConsumptionResponse> meterConsumptions = new ArrayList<>();

    public static HandoverReportResponse fromEntity(HandoverReport report) {
        if (report == null) return null;
        var tenancy = report.getRoomTenancy();
        var contract = tenancy != null ? tenancy.getRentalContract() : null;
        var room = tenancy != null ? tenancy.getRoom() : null;

        List<HandoverAssetItemResponse> assetList = new ArrayList<>();
        if (report.getAssetConditions() != null) {
            for (var ac : report.getAssetConditions()) {
                assetList.add(HandoverAssetItemResponse.builder()
                        .id(ac.getId())
                        .assetId(ac.getAsset() != null ? ac.getAsset().getId() : null)
                        .assetName(ac.getAsset() != null ? ac.getAsset().getName() : null)
                        .condition(ac.getCondition())
                        .note(ac.getNote())
                        .build());
            }
        }

        List<HandoverMeterItemResponse> meterList = new ArrayList<>();
        if (report.getMeterSnapshots() != null) {
            for (var ms : report.getMeterSnapshots()) {
                var s = ms.getService();
                meterList.add(HandoverMeterItemResponse.builder()
                        .id(ms.getId())
                        .serviceId(s != null ? s.getId() : null)
                        .serviceName(s != null ? s.getName() : null)
                        .unit(s != null ? s.getUnit() : null)
                        .systemCode(s != null ? s.getSystemCode() : null)
                        .indexValue(ms.getIndexValue())
                        .recordedAt(ms.getRecordedAt())
                        .build());
            }
        }

        String createdByName = null;
        if (report.getCreatedBy() != null) {
            if (report.getCreatedBy().getHostProfile() != null) {
                createdByName = report.getCreatedBy().getHostProfile().getBusinessName();
            } else if (report.getCreatedBy().getCustomerProfile() != null) {
                createdByName = report.getCreatedBy().getCustomerProfile().getFullName();
            } else {
                createdByName = report.getCreatedBy().getLoginName();
            }
        }

        return HandoverReportResponse.builder()
                .id(report.getId())
                .contractId(contract != null ? contract.getId() : null)
                .contractNumber(contract != null ? contract.getContractNumber() : null)
                .tenancyId(tenancy != null ? tenancy.getId() : null)
                .roomId(room != null ? room.getId() : null)
                .roomCode(room != null ? room.getCode() : null)
                .roomName(room != null ? room.getName() : null)
                .type(report.getType())
                .confirmed(report.isConfirmed())
                .occurredAt(report.getOccurredAt())
                .roomCondition(report.getRoomCondition())
                .recordedAt(report.getRecordedAt())
                .createdByName(createdByName)
                .assetItems(assetList)
                .meterItems(meterList)
                .build();
    }
}
