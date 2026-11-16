package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.*;
import io.swagger.v3.oas.annotations.responses.*;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.CustomerRoutes;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.ApiResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.CustomerLookupDtos.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.ErrorResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.CustomerLookupQuery;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.CustomerLookupQuery.Mode;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.CustomerLookupService;
import java.util.UUID;
import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.CustomerLookupMessages.*;

@RestController
@RequestMapping(value = CustomerRoutes.BASE, produces = MediaType.APPLICATION_JSON_VALUE)
@RequiredArgsConstructor
@PreAuthorize("hasRole('HOST')")
@SecurityRequirement(name = "accessCookie")
@Tag(name = "Customer Lookup", description = "UC22 / FC-05-04–FC-05-06 / US-02. Tra cứu và lịch sử thuê thực tế trong phạm vi Host.")
@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Tiêu chí hoặc ID không hợp lệ", content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Phiên đăng nhập không hợp lệ", content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Chỉ Host được truy cập", content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Không tồn tại hoặc ngoài phạm vi Host", content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
public class CustomerLookupController {
    private final CustomerLookupService service;

    @GetMapping("/search")
    @Operation(summary = "Tra cứu Customer và danh sách đang thuê", description = "q: tên OR điện thoại OR giấy tờ; AND roomId/mode. Lọc trước phân trang theo Customer phân biệt. fullName ASC/id ASC. ALL xét phòng đã/đang thuê; CURRENT chỉ xét phòng đang thuê. Page vượt phạm vi được đưa về 0 và pageReset=true. Client giữ tiêu chí/mode khi đổi trang, gửi page=0 khi đổi/xóa tiêu chí. Dữ liệu lưu trú mơ hồ trả 500, không giả kết quả rỗng.")
    @ApiResponses({
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Kết quả phân trang, kể cả rỗng hoặc reset trang"),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = SEARCH_FAILURE + "; RENTAL_DATA_INCONSISTENT nếu không đủ căn cứ lưu trú thực tế", content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    public ApiResponse<LookupPage> search(
            @Parameter(schema = @Schema(minimum = "0", defaultValue = "0")) @RequestParam(defaultValue = "0") int page,
            @Parameter(schema = @Schema(minimum = "1", maximum = "100", defaultValue = "20")) @RequestParam(defaultValue = "20") int size,
            @Parameter(schema = @Schema(maxLength = 200)) @RequestParam(required = false) String q,
            @RequestParam(required = false) UUID roomId,
            @RequestParam(defaultValue = "ALL") Mode mode) {
        var result = service.search(new CustomerLookupQuery(page, size, q, roomId, mode));
        String emptyMessage = mode == Mode.CURRENT ? EMPTY_CURRENT : EMPTY;
        String message;
        if (result.pageReset()) {
            message = result.totalElements() == 0 ? PAGE_RESET + " " + emptyMessage : PAGE_RESET;
        } else {
            message = result.totalElements() == 0 ? emptyMessage : SEARCH_SUCCESS;
        }
        return new ApiResponse<>(200, message, result);
    }

    @GetMapping("/{customerId}/rental-history")
    @Operation(summary = "Xem lịch sử thuê của Customer", description = "Truy cập độc lập; không phân trang/cắt ngầm. fromDate DESC/id ASC. Một mục cho mỗi khoảng lưu trú, giữ phòng lịch sử và toDate=null nếu chưa kết thúc. Ngày kết thúc exclusive, theo Asia/Ho_Chi_Minh. Client lưu ngữ cảnh danh sách và gọi lại search khi quay về. Thiếu liên kết hoặc không đủ căn cứ thực tế trả 500.")
    @ApiResponses({
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Lịch sử thực tế; items rỗng nếu chưa có"),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = HISTORY_FAILURE + "; RENTAL_DATA_INCONSISTENT nếu dữ liệu mơ hồ", content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    public ApiResponse<RentalHistory> history(@PathVariable UUID customerId) {
        var result = service.history(customerId);
        return new ApiResponse<>(200, result.items().isEmpty() ? EMPTY_HISTORY : HISTORY_SUCCESS, result);
    }
}
