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
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.UpdateRoomRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.ApiResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.RoomDetailResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.RoomResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.ErrorResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.RoomService;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/rooms")
@RequiredArgsConstructor
@PreAuthorize("hasRole('HOST')")
@Tag(name = "Room Management (Direct)", description = "APIs quản lý phòng trực tiếp theo ID dành cho Host (UC14)")
public class RoomController {

    private final RoomService roomService;

    @GetMapping("/{roomId}")
    @Operation(summary = "Lấy chi tiết phòng trực tiếp (UC14 - Luồng A)", description = "Lấy toàn bộ thông tin chi tiết phòng, thông tin tầng/tòa nhà và cờ quyền chỉnh sửa canEditBasicInfo theo roomId")
    @ApiResponses(value = {
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Lấy chi tiết phòng thành công"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Phiên đăng nhập không hợp lệ hoặc đã hết hạn", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Bạn không có quyền thực hiện chức năng này", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Phòng không tồn tại hoặc không còn khả dụng", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = "Lỗi hệ thống khi lấy chi tiết phòng", content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    public ResponseEntity<ApiResponse<RoomDetailResponse>> getRoomDetail(
            @PathVariable("roomId") UUID roomId) {
        RoomDetailResponse detail = roomService.getRoomDetail(roomId);
        return ResponseEntity.ok(new ApiResponse<>(HttpStatus.OK.value(), "Lấy chi tiết phòng thành công", detail));
    }

    @PutMapping("/{roomId}")
    @Operation(summary = "Cập nhật phòng trực tiếp (FC-03-09 - UC14 - Luồng B)", description = "Cập nhật thông tin phòng trực tiếp theo roomId, kiểm tra ràng buộc hợp đồng và tính duy nhất của mã phòng")
    @ApiResponses(value = {
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Cập nhật phòng thành công"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Dữ liệu không hợp lệ hoặc chứa trường cấm thay đổi", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Phiên đăng nhập không hợp lệ hoặc đã hết hạn", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Bạn không có quyền thực hiện chức năng này", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Phòng không tồn tại hoặc không còn khả dụng", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409", description = "Mã phòng trùng lặp hoặc phòng có hợp đồng nhưng cố sửa thông tin cơ bản", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = "Cập nhật phòng không thành công. Vui lòng thử lại sau", content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    public ResponseEntity<ApiResponse<RoomResponse>> updateRoom(
            @PathVariable("roomId") UUID roomId,
            @Valid @RequestBody UpdateRoomRequest request) {
        RoomResponse room = roomService.updateRoom(roomId, request);
        return ResponseEntity.ok(new ApiResponse<>(HttpStatus.OK.value(), PropertyMessages.ROOM_UPDATE_SUCCESS, room));
    }
}

