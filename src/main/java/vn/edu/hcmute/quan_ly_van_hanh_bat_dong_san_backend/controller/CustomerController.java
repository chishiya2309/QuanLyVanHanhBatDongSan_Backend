package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.*;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.CustomerRoutes;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.ErrorResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.CustomerSearchQuery;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.CustomerService;
import java.util.UUID;
import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.CustomerMessages.*;

@RestController
@RequestMapping(value = CustomerRoutes.BASE, produces = MediaType.APPLICATION_JSON_VALUE)
@RequiredArgsConstructor
@PreAuthorize("hasRole('HOST')")
@SecurityRequirement(name = "accessCookie")
@Tag(name = "Customer Management", description = "UC21 / FC-05-01–FC-05-03 / US-02. Hồ sơ và phương tiện trong phạm vi Host; Account không bắt buộc.")
@ApiResponses({
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = INVALID_DATA, content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = SESSION_INVALID, content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Chỉ HOST; thao tác ghi yêu cầu crm_csrf và X-CSRF-TOKEN", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Customer hoặc phương tiện không thể truy cập trong phạm vi Host", content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
})
public class CustomerController {
    private final CustomerService service;

    @GetMapping
    @Operation(summary = "Danh sách Customer có phân trang và tìm kiếm", description = "Tìm chuỗi con trên fullName/phone/identityNo, không phân biệt hoa thường, giữ dấu. %, _ và ! là literal. fullName ASC/id ASC. Trang vượt phạm vi trả 200 và content rỗng.")
    @ApiResponses({
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = LIST_SUCCESS),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = LIST_FAILURE, content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    public ApiResponse<PageResponse<CustomerResponse>> list(
            @Parameter(schema = @Schema(minimum = "0", defaultValue = "0")) @RequestParam(defaultValue = "0") int page,
            @Parameter(schema = @Schema(minimum = "1", maximum = "100", defaultValue = "20")) @RequestParam(defaultValue = "20") int size,
            @Parameter(schema = @Schema(maxLength = 200)) @RequestParam(required = false) String q) {
        return new ApiResponse<>(200, LIST_SUCCESS, service.list(new CustomerSearchQuery(page, size, q)));
    }
    @GetMapping("/{customerId}")
    @Operation(summary = "Chi tiết Customer", description = "Không tồn tại và thuộc Host khác cùng trả 404. Không ghi dữ liệu.")
    @ApiResponses({
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = DETAIL_SUCCESS),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = DETAIL_FAILURE, content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    public ApiResponse<CustomerResponse> get(@PathVariable UUID customerId) {
        return new ApiResponse<>(200, DETAIL_SUCCESS, service.get(customerId));
    }
    @PostMapping
    @SecurityRequirement(name = "csrfHeader")
    @Operation(summary = "Thêm Customer", description = "Chỉ fullName bắt buộc; giấy tờ nếu có phải đủ loại và số. Không tạo Account, phòng, hợp đồng hoặc phương tiện.")
    @ApiResponses({
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "201", description = CREATE_SUCCESS + "; Location trỏ đến chi tiết"),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409", description = IDENTITY_DUPLICATE, content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = CREATE_FAILURE, content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    public ResponseEntity<ApiResponse<CustomerResponse>> create(@RequestBody CreateCustomerRequest request) {
        var result = service.create(request);
        var location = ServletUriComponentsBuilder.fromCurrentRequest().path("/{id}").buildAndExpand(result.id()).toUri();
        return ResponseEntity.created(location).body(new ApiResponse<>(201, CREATE_SUCCESS, result));
    }
    @PutMapping("/{customerId}")
    @SecurityRequirement(name = "csrfHeader")
    @Operation(summary = "Thay thế thông tin Customer", description = "fullName/version bắt buộc. Trường tùy chọn thiếu/null/trắng nghĩa là xóa. Không đổi liên kết Account hoặc xe. Version cũ trả 409; không tự retry.")
    @ApiResponses({
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = UPDATE_SUCCESS),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409", description = "Giấy tờ trùng hoặc version hồ sơ cũ", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = UPDATE_FAILURE, content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    public ApiResponse<CustomerResponse> update(@PathVariable UUID customerId, @RequestBody UpdateCustomerRequest request) {
        return new ApiResponse<>(200, UPDATE_SUCCESS, service.update(customerId, request));
    }
    @GetMapping("/{customerId}/vehicles")
    @Operation(summary = "Danh sách phương tiện", description = "Không phân trang, type ASC/plateNumber ASC/id ASC. Chưa có xe trả vehicles rỗng cùng customerVersion, khác với lỗi tải dữ liệu.")
    @ApiResponses({
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = VEHICLES_SUCCESS),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = VEHICLES_FAILURE, content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    public ApiResponse<CustomerVehiclesResponse> listVehicles(@PathVariable UUID customerId) {
        return new ApiResponse<>(200, VEHICLES_SUCCESS, service.listVehicles(customerId));
    }
    @GetMapping("/{customerId}/vehicles/{vehicleId}")
    @Operation(summary = "Chi tiết phương tiện", description = "ID không tồn tại, sai Customer hoặc ngoài Host có cùng phản hồi 404. Trả version xe và customerVersion hiện tại.")
    @ApiResponses({
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = VEHICLE_SUCCESS),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = VEHICLE_FAILURE, content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    public ApiResponse<VehicleResponse> getVehicle(@PathVariable UUID customerId, @PathVariable UUID vehicleId) {
        return new ApiResponse<>(200, VEHICLE_SUCCESS, service.getVehicle(customerId, vehicleId));
    }
    @PostMapping("/{customerId}/vehicles")
    @SecurityRequirement(name = "csrfHeader")
    @Operation(summary = "Thêm phương tiện", description = "type/plateNumber/customerVersion bắt buộc, kể cả BICYCLE. Không nhận ID trong body, không tạo biển số thay thế. Không tăng version hồ sơ.")
    @ApiResponses({
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "201", description = VEHICLE_CREATE_SUCCESS + "; Location trỏ đến chi tiết"),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409", description = STALE, content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = VEHICLE_CREATE_FAILURE, content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    public ResponseEntity<ApiResponse<VehicleResponse>> createVehicle(@PathVariable UUID customerId, @RequestBody CreateCustomerVehicleRequest request) {
        var result = service.createVehicle(customerId, request);
        var location = ServletUriComponentsBuilder.fromCurrentRequest().path("/{id}").buildAndExpand(result.id()).toUri();
        return ResponseEntity.created(location).body(new ApiResponse<>(201, VEHICLE_CREATE_SUCCESS, result));
    }
    @PutMapping("/{customerId}/vehicles/{vehicleId}")
    @SecurityRequirement(name = "csrfHeader")
    @Operation(summary = "Thay thế thông tin phương tiện", description = "type/plateNumber/version/customerVersion bắt buộc. Note thiếu/null/trắng nghĩa là xóa. Không upsert, đổi chủ hoặc tăng version xe khác. Hồ sơ cũ được kiểm tra trước version xe.")
    @ApiResponses({
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = VEHICLE_UPDATE_SUCCESS),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409", description = "Version hồ sơ hoặc phương tiện cũ", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = VEHICLE_UPDATE_FAILURE, content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    public ApiResponse<VehicleResponse> updateVehicle(@PathVariable UUID customerId, @PathVariable UUID vehicleId, @RequestBody UpdateCustomerVehicleRequest request) {
        return new ApiResponse<>(200, VEHICLE_UPDATE_SUCCESS, service.updateVehicle(customerId, vehicleId, request));
    }
}
