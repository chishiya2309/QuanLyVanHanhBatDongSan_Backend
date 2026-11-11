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
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.DepositContractMessages;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.CancelDepositContractRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.CreateDepositContractRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.DepositContractFilterRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.QuickCreateCustomerRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.UpdateDepositContractRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.ApiResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.AvailableCustomerForDepositResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.AvailableRoomForDepositResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.DepositContractResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.ErrorResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.DepositStatus;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.DepositContractService;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/deposit-contracts")
@RequiredArgsConstructor
@PreAuthorize("hasRole('HOST')")
@Tag(name = "Deposit Contracts", description = "UC24: Lập và cập nhật hợp đồng đặt cọc")
public class DepositContractController {

    private final DepositContractService depositContractService;

    @PostMapping
    @Operation(summary = "Tạo mới hợp đồng đặt cọc (UC24 - Luồng chính)", description = "Lập hợp đồng đặt cọc, chụp partySnapshot và kích hoạt UC16 chuyển phòng sang RESERVED")
    @ApiResponses(value = {
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "201", description = "Tạo hợp đồng đặt cọc thành công"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Dữ liệu đầu vào không hợp lệ", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Phiên đăng nhập không hợp lệ hoặc đã hết hạn", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Bạn không có quyền thực hiện chức năng này", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Không tìm thấy khách thuê hoặc phòng", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409", description = "Phòng không còn trống để đặt cọc", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = "Lỗi hệ thống khi tạo hợp đồng hoặc đồng bộ trạng thái phòng", content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    public ResponseEntity<ApiResponse<DepositContractResponse>> createDepositContract(
            @Valid @RequestBody CreateDepositContractRequest request) {
        DepositContractResponse response = depositContractService.createDepositContract(request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(new ApiResponse<>(HttpStatus.CREATED.value(), DepositContractMessages.CREATE_SUCCESS, response));
    }

    @PutMapping("/{id}")
    @Operation(summary = "Cập nhật hợp đồng đặt cọc (UC24 - Luồng thay thế 1 & 2)", description = "Cập nhật thông tin hợp đồng đặt cọc (không đổi phòng hoặc có đổi phòng kèm kích hoạt UC16 đồng bộ trạng thái)")
    @ApiResponses(value = {
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Cập nhật hợp đồng đặt cọc thành công"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Dữ liệu đầu vào không hợp lệ", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Phiên đăng nhập không hợp lệ hoặc đã hết hạn", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Bạn không có quyền thực hiện chức năng này", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Hợp đồng đặt cọc không tồn tại hoặc không thuộc quyền quản lý", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409", description = "Hợp đồng không thể chỉnh sửa hoặc phòng mới không còn trống", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = "Lỗi hệ thống khi cập nhật hợp đồng", content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    public ResponseEntity<ApiResponse<DepositContractResponse>> updateDepositContract(
            @PathVariable("id") UUID id,
            @Valid @RequestBody UpdateDepositContractRequest request) {
        DepositContractResponse response = depositContractService.updateDepositContract(id, request);
        return ResponseEntity.ok(new ApiResponse<>(HttpStatus.OK.value(), DepositContractMessages.UPDATE_SUCCESS, response));
    }

    @PostMapping("/{id}/cancel")
    @Operation(summary = "Hủy hợp đồng đặt cọc (UC25)", description = "Hủy hợp đồng đặt cọc, ghi nhận lý do và kích hoạt UC16 giải phóng phòng về trạng thái VACANT (nếu đang RESERVED)")
    @ApiResponses(value = {
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Hủy hợp đồng đặt cọc thành công"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Lý do hủy đặt cọc không hợp lệ", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Phiên đăng nhập không hợp lệ hoặc đã hết hạn", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Bạn không có quyền thực hiện chức năng này", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Hợp đồng đặt cọc không tồn tại hoặc không thuộc quyền quản lý", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409", description = "Hợp đồng đã chuyển thành hợp đồng thuê hoặc đã bị hủy trước đó", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = "Lỗi hệ thống khi đồng bộ trạng thái phòng", content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    public ResponseEntity<ApiResponse<DepositContractResponse>> cancelDepositContract(
            @PathVariable("id") UUID id,
            @Valid @RequestBody CancelDepositContractRequest request) {
        DepositContractResponse response = depositContractService.cancelDepositContract(id, request);
        String successMsg = response.getStatus() == DepositStatus.CANCELLED && response.getRoomId() != null
                ? DepositContractMessages.CANCEL_SUCCESS
                : DepositContractMessages.CANCEL_DRAFT_SUCCESS;
        return ResponseEntity.ok(new ApiResponse<>(HttpStatus.OK.value(), successMsg, response));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Xem chi tiết hợp đồng đặt cọc", description = "Lấy thông tin chi tiết đầy đủ của một hợp đồng đặt cọc theo ID")
    @ApiResponses(value = {
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Tải thông tin hợp đồng đặt cọc thành công"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Phiên đăng nhập không hợp lệ hoặc đã hết hạn", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Bạn không có quyền thực hiện chức năng này", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Hợp đồng đặt cọc không tồn tại hoặc không thuộc quyền quản lý", content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    public ResponseEntity<ApiResponse<DepositContractResponse>> getDepositContractDetail(
            @PathVariable("id") UUID id) {
        DepositContractResponse response = depositContractService.getDepositContractDetail(id);
        return ResponseEntity.ok(new ApiResponse<>(HttpStatus.OK.value(), DepositContractMessages.GET_DETAIL_SUCCESS, response));
    }

    @GetMapping
    @Operation(summary = "Danh sách và tra cứu hợp đồng đặt cọc", description = "Tìm kiếm và phân trang danh sách hợp đồng đặt cọc theo keyword, status, roomId")
    @ApiResponses(value = {
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Tải danh sách hợp đồng đặt cọc thành công")
    })
    public ResponseEntity<ApiResponse<Page<DepositContractResponse>>> searchDepositContracts(
            @RequestParam(value = "keyword", required = false) String keyword,
            @RequestParam(value = "status", required = false) DepositStatus status,
            @RequestParam(value = "roomId", required = false) UUID roomId,
            @RequestParam(value = "page", defaultValue = "0") int page,
            @RequestParam(value = "size", defaultValue = "20") int size) {
        DepositContractFilterRequest filter = new DepositContractFilterRequest();
        filter.setKeyword(keyword);
        filter.setStatus(status);
        filter.setRoomId(roomId);
        filter.setPage(page);
        filter.setSize(size);

        Pageable pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"));
        Page<DepositContractResponse> result = depositContractService.searchDepositContracts(filter, pageable);
        return ResponseEntity.ok(new ApiResponse<>(HttpStatus.OK.value(), DepositContractMessages.GET_LIST_SUCCESS, result));
    }

    @GetMapping("/available-rooms")
    @Operation(summary = "Lấy danh sách phòng khả dụng để đặt cọc", description = "Trả về các phòng đang trống (VACANT) thuộc quyền quản lý của Host")
    @ApiResponses(value = {
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Tải danh sách phòng khả dụng thành công")
    })
    public ResponseEntity<ApiResponse<List<AvailableRoomForDepositResponse>>> getAvailableRoomsForDeposit() {
        List<AvailableRoomForDepositResponse> rooms = depositContractService.getAvailableRoomsForDeposit();
        return ResponseEntity.ok(new ApiResponse<>(HttpStatus.OK.value(), DepositContractMessages.GET_AVAILABLE_ROOMS_SUCCESS, rooms));
    }

    @GetMapping("/available-customers")
    @Operation(summary = "Lấy danh sách khách thuê của Host", description = "Trả về danh sách các khách thuê đại diện sẵn sàng để lập hợp đồng")
    @ApiResponses(value = {
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Tải danh sách khách thuê thành công")
    })
    public ResponseEntity<ApiResponse<List<AvailableCustomerForDepositResponse>>> getAvailableCustomersForDeposit() {
        List<AvailableCustomerForDepositResponse> customers = depositContractService.getAvailableCustomersForDeposit();
        return ResponseEntity.ok(new ApiResponse<>(HttpStatus.OK.value(), DepositContractMessages.GET_AVAILABLE_CUSTOMERS_SUCCESS, customers));
    }

    @PostMapping("/quick-customer")
    @Operation(summary = "Tạo nhanh khách thuê mới", description = "Tạo nhanh thông tin khách thuê đại diện để chọn vào hợp đồng đặt cọc")
    @ApiResponses(value = {
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "201", description = "Tạo khách thuê thành công"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Dữ liệu đầu vào không hợp lệ", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409", description = "Số CCCD/CMND đã tồn tại", content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    public ResponseEntity<ApiResponse<AvailableCustomerForDepositResponse>> quickCreateCustomer(
            @Valid @RequestBody QuickCreateCustomerRequest request) {
        AvailableCustomerForDepositResponse response = depositContractService.quickCreateCustomer(request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(new ApiResponse<>(HttpStatus.CREATED.value(), "Tạo khách thuê mới thành công", response));
    }
}

