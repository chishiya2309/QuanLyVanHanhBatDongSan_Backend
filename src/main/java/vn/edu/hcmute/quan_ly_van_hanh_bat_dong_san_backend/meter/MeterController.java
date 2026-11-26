package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.meter;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.ApiResponse;
import java.time.LocalDate;
import java.util.*;
import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.meter.MeterDtos.*;

@RestController @RequestMapping("/api/v1") @RequiredArgsConstructor
@PreAuthorize("hasRole('HOST')") @SecurityRequirement(name="accessCookie")
@Tag(name="Meter Readings",description="UC37. Chỉ số theo kỳ; không tạo kỳ hoặc hóa đơn.")
public class MeterController {
    private final MeterQueries queries;
    private final MeterService service;
    @GetMapping("/billing-periods") @Operation(summary="Tra cứu kỳ đã có",description="Khoảng [fromDate,toDate), lấy các kỳ giao khoảng, không tạo kỳ.")
    public ApiResponse<Page<Period>> periods(@RequestParam LocalDate fromDate,@RequestParam LocalDate toDate,
            @RequestParam(required=false) UUID buildingId,@RequestParam(required=false) List<UUID> roomIds,
            @RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int size) {
        return ok(queries.periods(fromDate,toDate,buildingId,roomIds,page,size));
    }
    @GetMapping("/meter-readings/items") @Operation(summary="Xem mục cần ghi",description="Bao gồm mục chưa ghi; version và nguồn chỉ số đầu phải được kiểm tra lại khi lưu.")
    public ApiResponse<Page<Item>> items(@RequestParam List<UUID> periodIds,@RequestParam(required=false) UUID buildingId,
            @RequestParam(required=false) List<UUID> roomIds,@RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int size) {
        var data=queries.items(new Scope(periodIds,buildingId,roomIds),page,size);
        return new ApiResponse<>(200,data.total()==0?"Không có dữ liệu cần ghi chỉ số trong phạm vi đã chọn":"Lấy dữ liệu chỉ số thành công",data);
    }
    @GetMapping("/meter-readings/progress") @Operation(summary="Xem tiến độ toàn phạm vi",description="Đếm phòng phân biệt, hoàn tất khi mọi mục trong phạm vi có chỉ số hợp lệ đã lưu.")
    public ApiResponse<Progress> progress(@RequestParam List<UUID> periodIds,@RequestParam(required=false) UUID buildingId,@RequestParam(required=false) List<UUID> roomIds) {
        var data=queries.progress(new Scope(periodIds,buildingId,roomIds));
        return new ApiResponse<>(200,data.required()==0?"Không có dữ liệu cần ghi chỉ số trong phạm vi đã chọn":
                data.pending()==0?"Tất cả phòng đã ghi đủ chỉ số":"Lấy tiến độ ghi chỉ số thành công",data);
    }
    @GetMapping("/meter-readings/{id}") @Operation(summary="Xem chỉ số đã ghi")
    public ApiResponse<Item> get(@PathVariable UUID id) { return ok(queries.get(id)); }
    @PostMapping("/meter-readings") @ResponseStatus(HttpStatus.CREATED) @SecurityRequirement(name="csrfHeader")
    @Operation(summary="Ghi mới chỉ số",description="startIndex chỉ gửi khi initialStartAllowed=true. Không upsert. Thành công sau commit; tải lại tiến độ bằng GET riêng.")
    public ApiResponse<Item> create(@RequestBody MeterRequests.Create body) { return new ApiResponse<>(201,"Đã lưu chỉ số",service.create(body)); }
    @PatchMapping("/meter-readings/{id}") @SecurityRequirement(name="csrfHeader") @Operation(summary="Sửa chỉ số cuối",description="Điều chỉnh nguồn kế thừa của kỳ OPEN phụ thuộc nguyên tử; không sửa chỉ số cuối kỳ sau.")
    public ApiResponse<Item> correct(@PathVariable UUID id,@RequestBody MeterRequests.Correct body) { return new ApiResponse<>(200,"Đã cập nhật chỉ số",service.correct(id,body)); }
    @PostMapping("/meter-readings/batch") @SecurityRequirement(name="csrfHeader") @Operation(summary="Ghi hàng loạt",description="Mỗi mục transaction riêng. Xem outcome và results; HTTP 200 không đồng nghĩa mọi mục đã lưu. UNKNOWN phải đối chiếu bằng GET.")
    public ApiResponse<BatchResult> batch(@RequestBody MeterRequests.Batch body) {
        var result=service.batch(body);
        String message=switch(result.outcome()) {
            case "ALL_SAVED" -> "Đã lưu tất cả mục";
            case "PARTIALLY_SAVED" -> "Đã lưu một phần; xem lỗi từng mục";
            case "NONE_SAVED" -> "Không có mục nào được lưu";
            default -> "Quá trình bị gián đoạn; tải lại để đối chiếu";
        };
        return new ApiResponse<>(200,message,result);
    }
    @GetMapping("/billing-periods/{periodId}/meter-readings/{roomServiceId}/segments")
    public ApiResponse<List<MeterRepository.ConfirmedSegment>> segments(@PathVariable UUID periodId,
                                                                       @PathVariable UUID roomServiceId) {
        return ok(queries.segments(periodId, roomServiceId));
    }

    @PutMapping("/billing-periods/{periodId}/meter-readings/{roomServiceId}/segments")
    @SecurityRequirement(name="csrfHeader")
    public ApiResponse<Item> confirmSegments(@PathVariable UUID periodId, @PathVariable UUID roomServiceId,
                                            @jakarta.validation.Valid @RequestBody MeterRequests.ConfirmSegments body) {
        return new ApiResponse<>(200, "Đã xác nhận các đoạn đo", service.confirmSegments(periodId, roomServiceId, body));
    }

    private static <T> ApiResponse<T> ok(T data) { return new ApiResponse<>(200,"Lấy dữ liệu chỉ số thành công",data); }
}
