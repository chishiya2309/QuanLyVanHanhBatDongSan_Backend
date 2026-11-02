package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.PropertyMessages;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.RoomFilterRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.ErrorResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.RoomQueryService;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
@PreAuthorize("hasRole('HOST')")
@Tag(name = "Room Tracking & Query", description = "APIs tra cứu, lọc và theo dõi phòng dành cho Host (UC15 - FC-03-10, FC-03-11, FC-03-13, FC-03-18)")
public class RoomQueryController {

    private final RoomQueryService roomQueryService;

    @GetMapping("/rooms/search")
    @Operation(summary = "Tra cứu và lọc phòng (FC-03-10, FC-03-11)", description = "Tìm kiếm và lọc phòng theo từ khóa, khu vực, tòa nhà, tầng và trạng thái động")
    @ApiResponses(value = {
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Tra cứu danh sách phòng thành công"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Điều kiện lọc hoặc trạng thái lọc không hợp lệ", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Phiên đăng nhập không hợp lệ hoặc đã hết hạn", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Bạn không có quyền thực hiện chức năng này", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = "Không thể tải danh sách phòng", content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    public ResponseEntity<ApiResponse<List<RoomSearchItemResponse>>> searchRooms(
            @ModelAttribute RoomFilterRequest filter) {
        List<RoomSearchItemResponse> rooms = roomQueryService.searchRooms(filter);
        String message = rooms.isEmpty() ? PropertyMessages.NO_MATCHING_ROOMS : PropertyMessages.ROOM_SEARCH_SUCCESS;
        return ResponseEntity.ok(new ApiResponse<>(HttpStatus.OK.value(), message, rooms));
    }

    @GetMapping("/buildings/{buildingId}/overview")
    @Operation(summary = "Tổng quan phòng theo tầng của tòa nhà (FC-03-18)", description = "Xem sơ đồ tổng quan toàn bộ các tầng và phòng trực thuộc tòa nhà kèm trạng thái động")
    @ApiResponses(value = {
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Tải tổng quan phòng theo tầng thành công"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Phiên đăng nhập không hợp lệ hoặc đã hết hạn", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Bạn không có quyền thực hiện chức năng này", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Tòa nhà không tồn tại hoặc không còn khả dụng", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = "Không thể tải tổng quan phòng theo tầng", content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    public ResponseEntity<ApiResponse<BuildingOverviewResponse>> getBuildingOverview(
            @PathVariable("buildingId") UUID buildingId) {
        BuildingOverviewResponse overview = roomQueryService.getBuildingOverview(buildingId);
        return ResponseEntity.ok(new ApiResponse<>(HttpStatus.OK.value(), PropertyMessages.BUILDING_OVERVIEW_SUCCESS, overview));
    }

    @GetMapping("/rooms/{roomId}/detail")
    @Operation(summary = "Xem chi tiết thông tin và trạng thái phòng (Luồng B)", description = "Lấy thông tin cấu hình giá/cọc mặc định, phân cấp và trạng thái động của phòng")
    @ApiResponses(value = {
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Tải thông tin chi tiết phòng thành công"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Phiên đăng nhập không hợp lệ hoặc đã hết hạn", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Bạn không có quyền thực hiện chức năng này", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Phòng không tồn tại hoặc không còn khả dụng", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = "Không thể tải thông tin chi tiết phòng", content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    public ResponseEntity<ApiResponse<RoomDetailOverviewResponse>> getRoomDetail(
            @PathVariable("roomId") UUID roomId) {
        RoomDetailOverviewResponse detail = roomQueryService.getRoomDetail(roomId);
        return ResponseEntity.ok(new ApiResponse<>(HttpStatus.OK.value(), PropertyMessages.ROOM_DETAIL_LOAD_SUCCESS, detail));
    }

    @GetMapping("/rooms/{roomId}/history")
    @Operation(summary = "Xem lịch sử phòng (FC-03-13)", description = "Truy xuất lịch sử lưu trú và lịch sử biến động trạng thái phòng")
    @ApiResponses(value = {
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Tải lịch sử phòng thành công"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Phiên đăng nhập không hợp lệ hoặc đã hết hạn", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Bạn không có quyền thực hiện chức năng này", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Phòng không tồn tại hoặc không còn khả dụng", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = "Không thể tải lịch sử phòng", content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    public ResponseEntity<ApiResponse<RoomHistoryResponse>> getRoomHistory(
            @PathVariable("roomId") UUID roomId) {
        RoomHistoryResponse history = roomQueryService.getRoomHistory(roomId);
        return ResponseEntity.ok(new ApiResponse<>(HttpStatus.OK.value(), PropertyMessages.ROOM_HISTORY_LOAD_SUCCESS, history));
    }
}

