package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.PropertyMessages;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.CreateRoomRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.UpdateRoomRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.ApiResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.RoomDetailResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.RoomResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.ErrorResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.RoomService;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/buildings/{buildingId}/rooms")
@RequiredArgsConstructor
@PreAuthorize("hasRole('HOST')")
@Tag(name = "Room Management (Building Hierarchy)", description = "APIs khai báo và quản lý phòng theo tòa nhà dành cho Host (UC13, UC14)")
public class BuildingRoomController {

        private final RoomService roomService;

        @GetMapping
        @Operation(summary = "Lấy danh sách phòng của tòa nhà", description = "Lấy toàn bộ danh sách phòng thuộc tòa nhà thông qua các tầng, sắp xếp theo tầng và mã phòng (UC13 - Luồng D)")
        @ApiResponses(value = {
                        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Lấy danh sách phòng thành công"),
                        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Phiên đăng nhập không hợp lệ hoặc đã hết hạn", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
                        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Bạn không có quyền thực hiện chức năng này", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
                        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Tòa nhà không tồn tại hoặc không còn khả dụng", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
                        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = "Không thể tải danh sách phòng", content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
        })
        public ResponseEntity<ApiResponse<List<RoomResponse>>> getRoomsByBuilding(
                        @PathVariable("buildingId") UUID buildingId) {
                List<RoomResponse> rooms = roomService.getRoomsByBuilding(buildingId);
                return ResponseEntity
                                .ok(new ApiResponse<>(HttpStatus.OK.value(), "Lấy danh sách phòng thành công", rooms));
        }

        @PostMapping
        @Operation(summary = "Khai báo phòng mới (FC-03-08)", description = "Kiểm tra giới hạn gói (UC86), xác minh tầng/tòa nhà, chống race condition và lưu phòng với trạng thái VACANT (UC13 - Luồng chính)")
        @ApiResponses(value = {
                        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "201", description = "Thêm phòng thành công"),
                        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Dữ liệu không hợp lệ (bỏ trống trường bắt buộc hoặc giá trị âm)", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
                        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Phiên đăng nhập không hợp lệ hoặc đã hết hạn", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
                        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Bạn không có quyền thực hiện chức năng này", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
                        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Tòa nhà hoặc tầng được chọn không hợp lệ", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
                        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409", description = "Mã phòng đã tồn tại trong tầng hoặc vượt giới hạn gói", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
                        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = "Thêm phòng không thành công. Vui lòng thử lại sau", content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
        })
        public ResponseEntity<ApiResponse<RoomResponse>> createRoom(
                        @PathVariable("buildingId") UUID buildingId,
                        @Valid @RequestBody CreateRoomRequest request) {
                RoomResponse room = roomService.createRoom(buildingId, request);
                return ResponseEntity.status(HttpStatus.CREATED)
                                .body(new ApiResponse<>(HttpStatus.CREATED.value(),
                                                PropertyMessages.ROOM_CREATE_SUCCESS, room));
        }

        @GetMapping("/{roomId}")
        @Operation(summary = "Lấy chi tiết phòng và cờ chỉnh sửa (UC14 - Luồng A)", description = "Lấy toàn bộ thông tin chi tiết phòng, thông tin tầng/tòa nhà, trạng thái phòng tính toán động và cờ quyền chỉnh sửa canEditBasicInfo")
        @ApiResponses(value = {
                        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Lấy chi tiết phòng thành công"),
                        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Quan hệ phòng - tầng - tòa nhà không hợp lệ", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
                        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Phiên đăng nhập không hợp lệ hoặc đã hết hạn", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
                        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Bạn không có quyền thực hiện chức năng này", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
                        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Tòa nhà hoặc phòng không tồn tại hoặc không còn khả dụng", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
                        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = "Lỗi hệ thống khi lấy chi tiết phòng", content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
        })
        public ResponseEntity<ApiResponse<RoomDetailResponse>> getRoomDetail(
                        @PathVariable("buildingId") UUID buildingId,
                        @PathVariable("roomId") UUID roomId) {
                RoomDetailResponse detail = roomService.getRoomDetail(buildingId, roomId);
                return ResponseEntity
                                .ok(new ApiResponse<>(HttpStatus.OK.value(), "Lấy chi tiết phòng thành công", detail));
        }

        @PutMapping("/{roomId}")
        @Operation(summary = "Cập nhật phòng (FC-03-09 - UC14 - Luồng B)", description = "Cập nhật thông tin phòng, kiểm tra ràng buộc hợp đồng và tính duy nhất của mã phòng")
        @ApiResponses(value = {
                        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Cập nhật phòng thành công"),
                        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Dữ liệu không hợp lệ, chứa trường cấm thay đổi hoặc sai quan hệ phòng - tòa nhà", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
                        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Phiên đăng nhập không hợp lệ hoặc đã hết hạn", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
                        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Bạn không có quyền thực hiện chức năng này", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
                        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Tòa nhà hoặc phòng không tồn tại hoặc không còn khả dụng", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
                        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409", description = "Mã phòng trùng lặp hoặc phòng có hợp đồng nhưng cố sửa thông tin cơ bản", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
                        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = "Cập nhật phòng không thành công. Vui lòng thử lại sau", content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
        })
        public ResponseEntity<ApiResponse<RoomResponse>> updateRoom(
                        @PathVariable("buildingId") UUID buildingId,
                        @PathVariable("roomId") UUID roomId,
                        @Valid @RequestBody UpdateRoomRequest request) {
                RoomResponse room = roomService.updateRoom(buildingId, roomId, request);
                return ResponseEntity.ok(
                                new ApiResponse<>(HttpStatus.OK.value(), PropertyMessages.ROOM_UPDATE_SUCCESS, room));
        }
}
