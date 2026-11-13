package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.RentalContractMessages;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.ConvertDepositToRentalRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.CreateRentalContractRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.RentalContractFilterRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.UpdateActiveRentalContractRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.ApiResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.AvailableCustomerForDepositResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.AvailableRoomForDepositResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.RentalContractResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.ErrorResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.RentalStatus;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.RentalContractService;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/rental-contracts")
@RequiredArgsConstructor
@PreAuthorize("hasRole('HOST')")
@Tag(name = "Rental Contracts", description = "Quản lý hợp đồng thuê (UC26, UC27, UC28)")
public class RentalContractController {

        private final RentalContractService rentalContractService;

        @PostMapping
        @Operation(summary = "Lập hợp đồng thuê trực tiếp (UC27 - Luồng chính)", description = "Lập hợp đồng thuê với phòng VACANT, kích hoạt UC16 chuyển phòng sang OCCUPIED")
        @ApiResponses(value = {
                        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "201", description = "Tạo hợp đồng thuê thành công"),
                        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Dữ liệu đầu vào không hợp lệ", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
                        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Phiên đăng nhập không hợp lệ hoặc đã hết hạn", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
                        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Bạn không có quyền thực hiện chức năng này", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
                        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Khách thuê hoặc phòng không tồn tại", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
                        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409", description = "Phòng đã có người thuê hoặc giữ chỗ", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
                        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = "Lỗi hệ thống khi đồng bộ trạng thái phòng", content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
        })
        public ResponseEntity<ApiResponse<RentalContractResponse>> createRentalContract(
                        @Valid @RequestBody CreateRentalContractRequest request) {
                RentalContractResponse response = rentalContractService.createRentalContract(request);
                return ResponseEntity.status(HttpStatus.CREATED)
                                .body(new ApiResponse<>(HttpStatus.CREATED.value(),
                                                RentalContractMessages.CREATE_SUCCESS, response));
        }

        @PutMapping("/{id}")
        @Operation(summary = "Cập nhật thông tin hợp đồng thuê đang hiệu lực (UC27 - Luồng thay thế 2)", description = "Chỉnh sửa tiền cọc, chu kỳ thanh toán, ngày chốt hóa đơn của hợp đồng ACTIVE")
        @ApiResponses(value = {
                        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Cập nhật thông tin hợp đồng thuê thành công"),
                        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Dữ liệu đầu vào không hợp lệ", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
                        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Phiên đăng nhập không hợp lệ hoặc đã hết hạn", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
                        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Bạn không có quyền thực hiện chức năng này", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
                        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Hợp đồng thuê không tồn tại", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
                        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409", description = "Hợp đồng đã thanh lý hoặc không ở trạng thái ACTIVE", content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
        })
        public ResponseEntity<ApiResponse<RentalContractResponse>> updateActiveRentalContract(
                        @PathVariable("id") UUID id,
                        @Valid @RequestBody UpdateActiveRentalContractRequest request) {
                RentalContractResponse response = rentalContractService.updateActiveRentalContract(id, request);
                return ResponseEntity.ok(new ApiResponse<>(HttpStatus.OK.value(),
                                RentalContractMessages.UPDATE_ACTIVE_SUCCESS, response));
        }

        @PutMapping("/{id}/draft")
        @Operation(summary = "Cập nhật hợp đồng thuê ở trạng thái Nháp (UC27 - Luồng thay thế 1)")
        @ApiResponses(value = {
                        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Cập nhật hợp đồng thuê nháp thành công"),
                        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Dữ liệu đầu vào không hợp lệ", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
                        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Hợp đồng thuê không tồn tại", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
                        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409", description = "Hợp đồng không ở trạng thái DRAFT", content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
        })
        public ResponseEntity<ApiResponse<RentalContractResponse>> updateDraftRentalContract(
                        @PathVariable("id") UUID id,
                        @Valid @RequestBody CreateRentalContractRequest request) {
                RentalContractResponse response = rentalContractService.updateDraftRentalContract(id, request);
                return ResponseEntity.ok(new ApiResponse<>(HttpStatus.OK.value(),
                                RentalContractMessages.UPDATE_DRAFT_SUCCESS, response));
        }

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
                                .body(new ApiResponse<>(HttpStatus.CREATED.value(),
                                                RentalContractMessages.CONVERT_SUCCESS, response));
        }

        @GetMapping("/{id}")
        @Operation(summary = "Xem chi tiết hợp đồng thuê", description = "Lấy thông tin chi tiết của hợp đồng thuê cùng thông tin phòng hiện tại và danh sách các lượt ở")
        @ApiResponses(value = {
                        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Tải thông tin hợp đồng thuê thành công"),
                        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Phiên đăng nhập không hợp lệ hoặc đã hết hạn", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
                        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Bạn không có quyền thực hiện chức năng này", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
                        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Hợp đồng thuê không tồn tại hoặc không thuộc quyền quản lý", content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
        })
        public ResponseEntity<ApiResponse<RentalContractResponse>> getRentalContractDetail(
                        @PathVariable("id") UUID id) {
                RentalContractResponse response = rentalContractService.getRentalContractDetail(id);
                return ResponseEntity.ok(new ApiResponse<>(HttpStatus.OK.value(),
                                "Tải thông tin hợp đồng thuê thành công", response));
        }

        @GetMapping
        @Operation(summary = "Danh sách và tra cứu hợp đồng thuê (UC28)", description = "Tìm kiếm và phân trang danh sách hợp đồng thuê")
        public ResponseEntity<ApiResponse<Page<RentalContractResponse>>> searchRentalContracts(
                        @RequestParam(value = "keyword", required = false) String keyword,
                        @RequestParam(value = "status", required = false) RentalStatus status,
                        @RequestParam(value = "areaId", required = false) UUID areaId,
                        @RequestParam(value = "buildingId", required = false) UUID buildingId,
                        @RequestParam(value = "roomId", required = false) UUID roomId,
                        @RequestParam(value = "page", defaultValue = "0") int page,
                        @RequestParam(value = "size", defaultValue = "20") int size) {
                RentalContractFilterRequest filter = new RentalContractFilterRequest();
                filter.setKeyword(keyword);
                filter.setStatus(status);
                filter.setAreaId(areaId);
                filter.setBuildingId(buildingId);
                filter.setRoomId(roomId);
                filter.setPage(page);
                filter.setSize(size);

                Pageable pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"));
                Page<RentalContractResponse> result = rentalContractService.searchRentalContracts(filter, pageable);
                return ResponseEntity.ok(new ApiResponse<>(HttpStatus.OK.value(),
                                RentalContractMessages.GET_LIST_SUCCESS, result));
        }

        @GetMapping("/available-rooms")
        @Operation(summary = "Lấy danh sách phòng khả dụng để lập hợp đồng thuê", description = "Trả về các phòng đang trống (VACANT) thuộc quyền quản lý của Host")
        public ResponseEntity<ApiResponse<List<AvailableRoomForDepositResponse>>> getAvailableRooms() {
                List<AvailableRoomForDepositResponse> rooms = rentalContractService.getAvailableRooms();
                return ResponseEntity.ok(new ApiResponse<>(HttpStatus.OK.value(),
                                RentalContractMessages.GET_AVAILABLE_ROOMS_SUCCESS, rooms));
        }

        @GetMapping("/available-customers")
        @Operation(summary = "Lấy danh sách khách thuê của Host", description = "Trả về danh sách các khách thuê đại diện sẵn sàng để lập hợp đồng thuê")
        public ResponseEntity<ApiResponse<List<AvailableCustomerForDepositResponse>>> getAvailableCustomers() {
                List<AvailableCustomerForDepositResponse> customers = rentalContractService.getAvailableCustomers();
                return ResponseEntity.ok(new ApiResponse<>(HttpStatus.OK.value(),
                                RentalContractMessages.GET_AVAILABLE_CUSTOMERS_SUCCESS, customers));
        }
}
