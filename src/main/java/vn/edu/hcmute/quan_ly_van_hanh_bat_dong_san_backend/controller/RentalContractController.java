package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.RentalContractMessages;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.ConvertDepositToRentalRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.CreateHandoverReportRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.CreateRentalContractRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.ExtendRentalContractRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.RentalContractFilterRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.TerminateRentalContractRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.TransferRoomRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.UpdateActiveRentalContractRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.AmendmentResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.ApiResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.AvailableCustomerForDepositResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.AvailableRoomForDepositResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.ExpiringRentalContractResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.HandoverReportResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.HandoverTemplateResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.RentalContractResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.TerminationRecordResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.ErrorResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.HandoverType;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.HandoverService;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.RentalContractService;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/rental-contracts")
@RequiredArgsConstructor
@Tag(name = "Rental Contracts", description = "Quản lý hợp đồng thuê (UC26, UC27, UC28)")
public class RentalContractController {

        private final RentalContractService rentalContractService;
        private final HandoverService handoverService;

        @PostMapping
        @PreAuthorize("hasRole('HOST')")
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
        @PreAuthorize("hasRole('HOST')")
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
        @PreAuthorize("hasRole('HOST')")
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
        @PreAuthorize("hasRole('HOST')")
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
        @PreAuthorize("hasAnyRole('HOST', 'CUSTOMER')")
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
                                RentalContractMessages.GET_DETAIL_SUCCESS, response));
        }

        @GetMapping
        @PreAuthorize("hasRole('HOST')")
        @Operation(summary = "Danh sách và tra cứu hợp đồng thuê (UC28)", description = "Tìm kiếm và phân trang danh sách hợp đồng thuê")
        public ResponseEntity<ApiResponse<Page<RentalContractResponse>>> searchRentalContracts(
                        @ModelAttribute RentalContractFilterRequest filter,
                        @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
                Page<RentalContractResponse> result = rentalContractService.searchRentalContracts(filter, pageable);
                return ResponseEntity.ok(new ApiResponse<>(HttpStatus.OK.value(),
                                RentalContractMessages.GET_LIST_SUCCESS, result));
        }

        @GetMapping("/expiring")
        @PreAuthorize("hasRole('HOST')")
        @Operation(summary = "Theo dõi hợp đồng thuê sắp hết hạn (UC28)", description = "Lấy danh sách các hợp đồng ACTIVE sắp hết hạn trong vòng n ngày (mặc định 30)")
        public ResponseEntity<ApiResponse<Page<ExpiringRentalContractResponse>>> getExpiringRentalContracts(
                        @RequestParam(value = "days", defaultValue = "30") int days,
                        @PageableDefault(size = 20) Pageable pageable) {
                Page<ExpiringRentalContractResponse> response = rentalContractService.getExpiringRentalContracts(days, pageable);
                return ResponseEntity.ok(new ApiResponse<>(HttpStatus.OK.value(),
                                RentalContractMessages.GET_EXPIRING_SUCCESS, response));
        }

        @GetMapping("/expiring-count")
        @PreAuthorize("hasRole('HOST')")
        @Operation(summary = "Đếm số lượng hợp đồng sắp hết hạn (UC28)")
        public ResponseEntity<ApiResponse<Long>> countExpiringRentalContracts(
                        @RequestParam(value = "days", defaultValue = "30") int days) {
                long count = rentalContractService.countExpiringRentalContracts(days);
                return ResponseEntity.ok(new ApiResponse<>(HttpStatus.OK.value(),
                                "Đếm số lượng hợp đồng sắp hết hạn thành công", count));
        }

        @GetMapping("/my-contracts")
        @PreAuthorize("hasRole('CUSTOMER')")
        @Operation(summary = "Customer xem hợp đồng thuê của chính mình (UC28)", description = "Lấy danh sách các hợp đồng thuê mà khách hàng đăng nhập đứng tên đại diện")
        public ResponseEntity<ApiResponse<Page<RentalContractResponse>>> getMyRentalContracts(
                        @PageableDefault(size = 10, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
                Page<RentalContractResponse> response = rentalContractService.getMyRentalContracts(pageable);
                return ResponseEntity.ok(new ApiResponse<>(HttpStatus.OK.value(),
                                RentalContractMessages.GET_LIST_SUCCESS, response));
        }

        @GetMapping("/available-rooms")
        @PreAuthorize("hasRole('HOST')")
        @Operation(summary = "Lấy danh sách phòng khả dụng để lập hợp đồng thuê", description = "Trả về các phòng đang trống (VACANT) thuộc quyền quản lý của Host")
        public ResponseEntity<ApiResponse<List<AvailableRoomForDepositResponse>>> getAvailableRooms() {
                List<AvailableRoomForDepositResponse> rooms = rentalContractService.getAvailableRooms();
                return ResponseEntity.ok(new ApiResponse<>(HttpStatus.OK.value(),
                                RentalContractMessages.GET_AVAILABLE_ROOMS_SUCCESS, rooms));
        }

        @GetMapping("/available-customers")
        @PreAuthorize("hasRole('HOST')")
        @Operation(summary = "Lấy danh sách khách thuê của Host", description = "Trả về danh sách các khách thuê đại diện sẵn sàng để lập hợp đồng thuê")
        public ResponseEntity<ApiResponse<List<AvailableCustomerForDepositResponse>>> getAvailableCustomers() {
                List<AvailableCustomerForDepositResponse> customers = rentalContractService.getAvailableCustomers();
                return ResponseEntity.ok(new ApiResponse<>(HttpStatus.OK.value(),
                                RentalContractMessages.GET_AVAILABLE_CUSTOMERS_SUCCESS, customers));
        }

        @PostMapping("/{id}/extend")
        @PreAuthorize("hasRole('HOST')")
        @Operation(summary = "Gia hạn hợp đồng thuê (UC29)", description = "Kéo dài ngày kết thúc hợp đồng thuê, tạo phụ lục Amendment và kiểm tra xung đột phòng")
        public ResponseEntity<ApiResponse<RentalContractResponse>> extendRentalContract(
                        @PathVariable("id") UUID id,
                        @Valid @RequestBody ExtendRentalContractRequest request) {
                RentalContractResponse response = rentalContractService.extendRentalContract(id, request);
                return ResponseEntity.ok(new ApiResponse<>(HttpStatus.OK.value(),
                                RentalContractMessages.EXTEND_SUCCESS, response));
        }

        @GetMapping("/{id}/amendments")
        @PreAuthorize("hasRole('HOST')")
        @Operation(summary = "Xem danh sách phụ lục gia hạn của hợp đồng thuê (UC29)")
        public ResponseEntity<ApiResponse<List<AmendmentResponse>>> getContractAmendments(
                        @PathVariable("id") UUID id) {
                List<AmendmentResponse> response = rentalContractService.getContractAmendments(id);
                return ResponseEntity.ok(new ApiResponse<>(HttpStatus.OK.value(),
                                RentalContractMessages.GET_AMENDMENTS_SUCCESS, response));
        }

        @GetMapping("/{id}/transfer-available-rooms")
        @PreAuthorize("hasRole('HOST')")
        @Operation(summary = "Lấy danh sách phòng khả dụng để chuyển phòng (UC30)", description = "Trả về các phòng đang trống (VACANT) thuộc quyền quản lý của Host, loại trừ phòng hiện tại đang ở")
        public ResponseEntity<ApiResponse<List<AvailableRoomForDepositResponse>>> getAvailableRoomsForTransfer(
                        @PathVariable("id") UUID id) {
                List<AvailableRoomForDepositResponse> response = rentalContractService.getAvailableRoomsForTransfer(id);
                return ResponseEntity.ok(new ApiResponse<>(HttpStatus.OK.value(),
                                RentalContractMessages.TRANSFER_AVAILABLE_ROOMS_SUCCESS, response));
        }

        @PostMapping("/{id}/transfer-room")
        @PreAuthorize("hasRole('HOST')")
        @Operation(summary = "Chuyển phòng thuê (UC30)", description = "Chuyển khách thuê sang phòng mới, chốt lượt ở cũ, tạo lượt ở mới và đồng bộ trạng thái 2 phòng")
        public ResponseEntity<ApiResponse<RentalContractResponse>> transferRoom(
                        @PathVariable("id") UUID id,
                        @Valid @RequestBody TransferRoomRequest request) {
                RentalContractResponse response = rentalContractService.transferRoom(id, request);
                return ResponseEntity.ok(new ApiResponse<>(HttpStatus.OK.value(),
                                RentalContractMessages.TRANSFER_ROOM_SUCCESS, response));
        }

        @PostMapping("/{id}/terminate")
        @PreAuthorize("hasRole('HOST')")
        @Operation(summary = "Thanh lý hợp đồng thuê (UC31)", description = "Thanh lý hợp đồng thuê, quyết toán tiền cọc/công nợ/khấu trừ và giải phóng phòng")
        public ResponseEntity<ApiResponse<TerminationRecordResponse>> terminateRentalContract(
                        @PathVariable("id") UUID id,
                        @Valid @RequestBody TerminateRentalContractRequest request) {
                TerminationRecordResponse response = rentalContractService.terminateRentalContract(id, request);
                return ResponseEntity.ok(new ApiResponse<>(HttpStatus.OK.value(),
                                RentalContractMessages.TERMINATE_SUCCESS, response));
        }

        @GetMapping("/{id}/termination-record")
        @PreAuthorize("hasAnyRole('HOST', 'CUSTOMER')")
        @Operation(summary = "Xem biên bản thanh lý hợp đồng thuê (UC31)", description = "Lấy thông tin biên bản thanh lý và quyết toán tài chính của hợp đồng đã thanh lý")
        public ResponseEntity<ApiResponse<TerminationRecordResponse>> getTerminationRecord(
                        @PathVariable("id") UUID id) {
                TerminationRecordResponse response = rentalContractService.getTerminationRecord(id);
                return ResponseEntity.ok(new ApiResponse<>(HttpStatus.OK.value(),
                                RentalContractMessages.GET_TERMINATION_RECORD_SUCCESS, response));
        }

        // --- UC32: Bàn giao nhận phòng (Move-in Handover) ---

        @GetMapping("/{id}/handover-template")
        @PreAuthorize("hasRole('HOST')")
        @Operation(summary = "Lấy dữ liệu mẫu biên bản bàn giao nhận phòng (UC32)", description = "Trả về thông tin phòng, danh sách tài sản phòng, dịch vụ đo đếm và biên bản nháp nếu có")
        public ResponseEntity<ApiResponse<HandoverTemplateResponse>> getHandoverTemplate(
                        @PathVariable("id") UUID id,
                        @RequestParam(value = "type", defaultValue = "MOVE_IN") HandoverType type) {
                HandoverTemplateResponse response = handoverService.getHandoverTemplate(id, type);
                return ResponseEntity.ok(new ApiResponse<>(HttpStatus.OK.value(),
                                RentalContractMessages.GET_HANDOVER_TEMPLATE_SUCCESS, response));
        }

        @PostMapping("/{id}/handover")
        @PreAuthorize("hasRole('HOST')")
        @Operation(summary = "Tạo / Xác nhận biên bản bàn giao nhận phòng (UC32)", description = "Lưu nháp hoặc xác nhận bàn giao nhận phòng, chụp snapshot tài sản và chỉ số công tơ")
        public ResponseEntity<ApiResponse<HandoverReportResponse>> createHandoverReport(
                        @PathVariable("id") UUID id,
                        @Valid @RequestBody CreateHandoverReportRequest request) {
                HandoverReportResponse response = handoverService.createHandoverReport(id, request);
                return ResponseEntity.status(HttpStatus.CREATED).body(new ApiResponse<>(HttpStatus.CREATED.value(),
                                RentalContractMessages.CREATE_HANDOVER_SUCCESS, response));
        }

        @PutMapping("/{id}/handover/{reportId}")
        @PreAuthorize("hasRole('HOST')")
        @Operation(summary = "Cập nhật biên bản bàn giao nháp (UC32)", description = "Chỉnh sửa biên bản bàn giao nháp (chưa xác nhận)")
        public ResponseEntity<ApiResponse<HandoverReportResponse>> updateDraftHandoverReport(
                        @PathVariable("id") UUID id,
                        @PathVariable("reportId") UUID reportId,
                        @Valid @RequestBody CreateHandoverReportRequest request) {
                HandoverReportResponse response = handoverService.updateDraftHandoverReport(id, reportId, request);
                return ResponseEntity.ok(new ApiResponse<>(HttpStatus.OK.value(),
                                RentalContractMessages.UPDATE_HANDOVER_SUCCESS, response));
        }

        @PostMapping("/{id}/handover/{reportId}/confirm")
        @PreAuthorize("hasRole('HOST')")
        @Operation(summary = "Xác nhận khóa chính thức biên bản bàn giao (UC32)", description = "Khóa biên bản bàn giao vĩnh viễn và đồng bộ chỉ số điện nước sang lượt ở")
        public ResponseEntity<ApiResponse<HandoverReportResponse>> confirmHandoverReport(
                        @PathVariable("id") UUID id,
                        @PathVariable("reportId") UUID reportId) {
                HandoverReportResponse response = handoverService.confirmHandoverReport(id, reportId);
                return ResponseEntity.ok(new ApiResponse<>(HttpStatus.OK.value(),
                                RentalContractMessages.CONFIRM_HANDOVER_SUCCESS, response));
        }

        @GetMapping("/{id}/handovers")
        @PreAuthorize("hasAnyRole('HOST', 'CUSTOMER')")
        @Operation(summary = "Xem danh sách các biên bản bàn giao của hợp đồng (UC32)")
        public ResponseEntity<ApiResponse<List<HandoverReportResponse>>> getHandoverReports(
                        @PathVariable("id") UUID id) {
                List<HandoverReportResponse> response = handoverService.getHandoverReports(id);
                return ResponseEntity.ok(new ApiResponse<>(HttpStatus.OK.value(),
                                RentalContractMessages.GET_HANDOVERS_SUCCESS, response));
        }

        @GetMapping("/{id}/handovers/{reportId}")
        @PreAuthorize("hasAnyRole('HOST', 'CUSTOMER')")
        @Operation(summary = "Xem chi tiết biên bản bàn giao (UC32)")
        public ResponseEntity<ApiResponse<HandoverReportResponse>> getHandoverReportDetail(
                        @PathVariable("id") UUID id,
                        @PathVariable("reportId") UUID reportId) {
                HandoverReportResponse response = handoverService.getHandoverReportDetail(id, reportId);
                return ResponseEntity.ok(new ApiResponse<>(HttpStatus.OK.value(),
                                RentalContractMessages.GET_HANDOVER_DETAIL_SUCCESS, response));
        }
}
