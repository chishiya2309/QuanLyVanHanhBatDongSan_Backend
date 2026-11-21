package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller;

import io.swagger.v3.oas.annotations.*;
import io.swagger.v3.oas.annotations.media.*;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;
import tools.jackson.databind.JsonNode;
import java.util.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.ApiResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.ErrorResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.FundingDtos;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.FundingFailure;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.FundingRequests;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.FundingService;

@RestController @RequiredArgsConstructor @PreAuthorize("hasRole('HOST')")
@SecurityRequirement(name="accessCookie")
@Tag(name="Funding Sources",description="UC40. Quản lý nguồn tiền theo Host, bảo toàn lịch sử tài chính.")
@ApiResponses({
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode="400",description="Dữ liệu không hợp lệ hoặc trường bị cấm",content=@Content(schema=@Schema(implementation=ErrorResponse.class))),
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode="401",description="Phiên không hợp lệ"),
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode="403",description="Chỉ HOST; yêu cầu ghi cần cookie CSRF và X-CSRF-TOKEN"),
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode="404",description="Không tìm thấy nguồn trong phạm vi Host"),
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode="409",description="Trùng dữ liệu, ngân hàng đã khóa, version hoặc xác nhận cũ"),
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode="500",description="Lỗi lưu trữ; rollback toàn bộ")})
public class FundingController {
    public static final String BASE="/api/v1/funding-sources";
    private final FundingService service;
    @GetMapping(BASE) @Operation(summary="Xem danh sách nguồn tiền",description="Cả đang bật và đã tắt; lọc type/active; name ASC, id ASC. Không phân trang.")
    public ApiResponse<List<FundingDtos.Source>> list(@RequestParam(required=false) String type,@RequestParam(required=false) String active) {
        Boolean enabled=null;
        if(active!=null) {
            if(!Set.of("true","false").contains(active)) throw FundingFailure.invalid("active","active phải là true hoặc false");
            enabled=Boolean.valueOf(active);
        }
        return ok("Lấy danh sách nguồn tiền thành công",service.list(type==null?null:FundingRequests.type(type),enabled));
    }

    @GetMapping("/api/v1/banks") @Operation(summary="Danh mục ngân hàng được hỗ trợ",description="Danh mục nội bộ; không xác minh tài khoản hay gọi VietQR lúc xử lý yêu cầu.")
    public ApiResponse<List<FundingDtos.Bank>> banks() {return ok("Lấy danh mục ngân hàng thành công",service.banks());}

    @GetMapping(BASE+"/{sourceId}") @Operation(summary="Xem chi tiết nguồn tiền")
    public ApiResponse<FundingDtos.Source> get(@PathVariable UUID sourceId) {return ok("Lấy thông tin nguồn tiền thành công",service.get(sourceId));}

    @PostMapping(BASE) @SecurityRequirement(name="csrfHeader")
    @Operation(summary="Tạo nguồn tiền CASH hoặc BANK",description="name: 1–100 ký tự; BANK bắt buộc bankDetails, accountNumber: 6–25 chữ số. active=true, chủ sở hữu lấy từ phiên.")
    @io.swagger.v3.oas.annotations.parameters.RequestBody(required=true,content=@Content(schema=@Schema(implementation=FundingRequests.Create.class),examples={
        @ExampleObject(name="CASH",value="{\"name\":\"Quỹ tiền mặt\",\"type\":\"CASH\"}"),
        @ExampleObject(name="BANK",value="{\"name\":\"VCB nhận tiền phòng\",\"type\":\"BANK\",\"bankDetails\":{\"bankCode\":\"VCB\",\"accountNumber\":\"001234567890\",\"accountHolder\":\"Nguyễn Văn An\"}}")}))
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode="201",description="Đã tạo; Location trỏ đến nguồn tiền")
    public ResponseEntity<ApiResponse<FundingDtos.Source>> create(@RequestBody JsonNode body) {
        var result=service.create(FundingRequests.create(body));
        return ResponseEntity.created(ServletUriComponentsBuilder.fromCurrentRequest().path("/{id}").buildAndExpand(result.id()).toUri())
                .body(new ApiResponse<>(201,"Tạo nguồn tiền thành công",result));
    }

    @PatchMapping(BASE+"/{sourceId}") @SecurityRequirement(name="csrfHeader")
    @Operation(summary="Cập nhật thông tin nguồn tiền",description="Chỉ gửi trường muốn sửa và version. Khi hasTransactions=true chỉ gửi name. Không nhận type/hostId/active.")
    @io.swagger.v3.oas.annotations.parameters.RequestBody(required=true,content=@Content(schema=@Schema(implementation=FundingRequests.Patch.class),examples=@ExampleObject(value="{\"name\":\"Quỹ thu ngân\",\"version\":0}")))
    public ApiResponse<FundingDtos.Source> update(@PathVariable UUID sourceId,@RequestBody JsonNode body) {
        return ok("Cập nhật nguồn tiền thành công",service.update(sourceId,FundingRequests.update(body)));
    }

    @GetMapping(BASE+"/{sourceId}/deactivation-impact") @Operation(summary="Kiểm tra ảnh hưởng trước khi tắt",description="GET chỉ đọc; trả phòng liên quan và confirmationToken. Thay đổi policy làm token cũ mất hiệu lực.")
    public ApiResponse<FundingDtos.Impact> impact(@PathVariable UUID sourceId) {return ok("Kiểm tra ảnh hưởng thành công",service.impact(sourceId));}

    @PatchMapping(BASE+"/{sourceId}/status") @SecurityRequirement(name="csrfHeader")
    @Operation(summary="Bật/tắt nguồn tiền sau xác nhận",description="confirmed=true, version bắt buộc; tắt cần confirmationToken. Đã đúng trạng thái và version hợp lệ: thành công, không ghi lại.")
    @io.swagger.v3.oas.annotations.parameters.RequestBody(required=true,content=@Content(schema=@Schema(implementation=FundingRequests.ChangeStatus.class),examples=@ExampleObject(value="{\"active\":true,\"confirmed\":true,\"version\":1}")))
    public ApiResponse<FundingDtos.Source> status(@PathVariable UUID sourceId,@RequestBody JsonNode body) {
        var result=service.changeStatus(sourceId,FundingRequests.status(body));
        return ok(result.active()?"Kích hoạt nguồn tiền thành công":"Ngừng hoạt động nguồn tiền thành công",result);
    }

    private static <T> ApiResponse<T> ok(String message,T data) {return new ApiResponse<>(200,message,data);}
}
