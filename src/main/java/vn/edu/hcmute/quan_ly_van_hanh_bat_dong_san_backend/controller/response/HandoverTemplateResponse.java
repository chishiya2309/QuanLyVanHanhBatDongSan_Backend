package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.*;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Schema(description = "Dữ liệu khởi tạo mẫu cho biên bản bàn giao (UC32)")
public class HandoverTemplateResponse {

    @Schema(description = "ID hợp đồng thuê")
    private UUID contractId;

    @Schema(description = "Mã số hợp đồng thuê")
    private String contractNumber;

    @Schema(description = "ID phòng thuê")
    private UUID roomId;

    @Schema(description = "Mã phòng thuê")
    private String roomCode;

    @Schema(description = "Tên phòng thuê")
    private String roomName;

    @Schema(description = "Tên khách thuê đại diện")
    private String customerName;

    @Schema(description = "Số điện thoại khách thuê")
    private String customerPhone;

    @Schema(description = "Ngày bắt đầu thuê")
    private LocalDate startDate;

    @Schema(description = "Ngày kết thúc hợp đồng")
    private LocalDate endDate;

    @Schema(description = "Lượt ở hiện tại đã có biên bản bàn giao nhận phòng đã khóa hay chưa")
    private boolean hasConfirmedMoveIn;

    @Schema(description = "Lượt ở hiện tại đã có biên bản bàn giao trả phòng đã khóa hay chưa")
    private boolean hasConfirmedMoveOut;

    @Schema(description = "Biên bản nhận phòng đã chốt dùng làm đường chuẩn đối soát")
    private HandoverReportResponse confirmedMoveInReport;

    @Schema(description = "Biên bản nháp hiện tại nếu có")
    private HandoverReportResponse draftReport;

    @Schema(description = "Biên bản đã xác nhận nếu có")
    private HandoverReportResponse confirmedReport;

    @Schema(description = "Danh sách tài sản hiện đang có trong phòng")
    @Builder.Default
    private List<AvailableAssetItemResponse> availableAssets = new ArrayList<>();

    @Schema(description = "Danh sách dịch vụ đo đếm có thể chụp snapshot chỉ số ban đầu")
    @Builder.Default
    private List<AvailableServiceItemResponse> availableServices = new ArrayList<>();
}
