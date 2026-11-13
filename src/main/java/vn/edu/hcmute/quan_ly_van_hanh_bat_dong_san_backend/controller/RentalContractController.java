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
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.RentalContractMessages;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.ConvertDepositToRentalRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.ApiResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.RentalContractResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.ErrorResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.RentalContractService;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/rental-contracts")
@RequiredArgsConstructor
@PreAuthorize("hasRole('HOST')")
@Tag(name = "Rental Contracts", description = "UC26: Chuyển đặt cọc thành hợp đồng thuê & Quản lý hợp đồng thuê")
public class RentalContractController {

    private final RentalContractService rentalContractService;

    @PostMapping("/convert-from-deposit/{depositId}")
    @Operation(summary = "Chuyển đặt cọc thành hợp đồng thuê (UC26 - Luồng chính)", description = "Chuyển đổi hợp đồng đặt cọc ở trạng thái RESERVED sang hợp đồng thuê ACTIVE, tạo RoomTenancy và đồng bộ phòng sang OCCUPIED (UC16)")
    @ApiResponses(value = {
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "201", description = "Chuyển hợp đồng đặt cọc thành hợp đồng thuê thành công"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Dữ liệu đầu vào không hợp lệ", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Phiên đăng nhập không hợp lệ hoặc đã hết hạn", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Bạn không có quyền thực hiện chức năng này", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Hợp đồng đặt cọc không tồn tại hoặc không thuộc quyền quản lý", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409", description = "Hợp đồng cọc đã chuyển đổi, đã hủy hoặc không ở trạng thái RESERVED", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = "Có lỗi xảy ra trong quá trình đồng bộ trạng thái phòng", content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    public ResponseEntity<ApiResponse<RentalContractResponse>> convertFromDeposit(
            @PathVariable("depositId") UUID depositId,
            @Valid @RequestBody ConvertDepositToRentalRequest request) {
        RentalContractResponse response = rentalContractService.convertFromDeposit(depositId, request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(new ApiResponse<>(HttpStatus.CREATED.value(), RentalContractMessages.CONVERT_SUCCESS, response));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Xem chi tiết hợp đồng thuê (UC26 - Luồng bổ trợ)", description = "Lấy thông tin chi tiết của hợp đồng thuê cùng thông tin hợp đồng cọc nguồn và danh sách các lượt ở")
    @ApiResponses(value = {
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Tải thông tin hợp đồng thuê thành công"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Phiên đăng nhập không hợp lệ hoặc đã hết hạn", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Bạn không có quyền thực hiện chức năng này", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Hợp đồng thuê không tồn tại hoặc không thuộc quyền quản lý", content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    public ResponseEntity<ApiResponse<RentalContractResponse>> getRentalContractDetail(
            @PathVariable("id") UUID id) {
        RentalContractResponse response = rentalContractService.getRentalContractDetail(id);
        return ResponseEntity.ok(new ApiResponse<>(HttpStatus.OK.value(), "Tải thông tin hợp đồng thuê thành công", response));
    }
}

