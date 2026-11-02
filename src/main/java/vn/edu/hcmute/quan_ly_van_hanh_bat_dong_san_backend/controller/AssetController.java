package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AssetRoutes;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.ErrorResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.AssetSearchQuery;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.AssetService;
import java.util.UUID;
import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AssetMessages.*;

@RestController
@RequestMapping(AssetRoutes.BASE)
@RequiredArgsConstructor
@PreAuthorize("hasRole('HOST')")
@SecurityRequirement(name = "accessCookie")
@Tag(name = "Asset Management", description = "UC17–UC18 / FC-03-14–FC-03-17. Thông tin, bố trí và hai loại lịch sử tài sản.")
public class AssetController {
    private final AssetService service;

    @GetMapping
    @Operation(summary = "Danh sách tài sản có phân trang và tìm kiếm",
            description = "Chỉ tài sản của Host hiện tại. Tìm chuỗi con trên tên hoặc ghi chú, không phân biệt hoa thường và giữ dấu tiếng Việt. "
                    + "%, _ và ! là ký tự literal. Sắp xếp createdAt DESC, id ASC. Trang vượt phạm vi trả 200 và content rỗng.")
    @ApiResponses(value = {
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = LIST_SUCCESS,
                    content = @Content(examples = @ExampleObject(value = """
                            {"status":200,"message":"Lấy danh sách tài sản thành công","data":{"content":[],"page":0,"size":20,"totalElements":0,"totalPages":0,"first":true,"last":true}}
                            """))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = LIST_FAILURE,
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    public ApiResponse<PageResponse<AssetResponse>> listAssets(
            @Parameter(description = "Trang bắt đầu từ 0", schema = @Schema(minimum = "0", defaultValue = "0"))
            @RequestParam(defaultValue = "0") int page,
            @Parameter(description = "Số bản ghi mỗi trang", schema = @Schema(minimum = "1", maximum = "100", defaultValue = "20"))
            @RequestParam(defaultValue = "20") int size,
            @Parameter(description = "Từ khóa trên tên hoặc ghi chú chung; trim, trắng nghĩa là không tìm", schema = @Schema(maxLength = 200))
            @RequestParam(required = false) String q) {
        return new ApiResponse<>(200, LIST_SUCCESS, service.listAssets(new AssetSearchQuery(page, size, q)));
    }

    @GetMapping("/{assetId}")
    @Operation(summary = "Chi tiết tài sản", description = "assetId là UUID của Asset. Không tồn tại hoặc thuộc Host khác cùng trả 404.")
    @ApiResponses(value = {
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = DETAIL_SUCCESS),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = NOT_FOUND,
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = DETAIL_FAILURE,
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    public ApiResponse<AssetResponse> getAsset(@PathVariable UUID assetId) {
        return new ApiResponse<>(200, DETAIL_SUCCESS, service.getAsset(assetId));
    }

    @PostMapping
    @Operation(summary = "Thêm tài sản", description = "Yêu cầu cookie xác thực, cookie CSRF và header X-CSRF-TOKEN. "
            + "Tạo tài sản GOOD cùng mốc lịch sử ban đầu trong một transaction. Không nhận Host, tình trạng hoặc vị trí từ client.")
    @ApiResponses(value = {
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "201", description = CREATE_SUCCESS + "; Location trỏ đến chi tiết tài sản"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = SAVE_FAILURE,
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    public ResponseEntity<ApiResponse<AssetResponse>> createAsset(@RequestBody CreateAssetRequest request) {
        var response = service.createAsset(request);
        var location = ServletUriComponentsBuilder.fromCurrentRequest().path("/{assetId}")
                .buildAndExpand(response.assetId()).toUri();
        return ResponseEntity.created(location).body(new ApiResponse<>(201, CREATE_SUCCESS, response));
    }

    @PutMapping("/{assetId}")
    @Operation(summary = "Cập nhật thông tin chung", description = "Yêu cầu CSRF. Gửi đầy đủ name và purchaseValue. "
            + "note thiếu/null/trắng nghĩa là xóa ghi chú chung. Giữ nguyên tình trạng và lịch sử; không tạo bản ghi kiểm tra.")
    @ApiResponses(value = {
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = UPDATE_SUCCESS),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = NOT_FOUND,
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = SAVE_FAILURE,
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    public ApiResponse<AssetResponse> updateAsset(@PathVariable UUID assetId, @RequestBody UpdateAssetRequest request) {
        return new ApiResponse<>(200, UPDATE_SUCCESS, service.updateAsset(assetId, request));
    }

    @PostMapping("/{assetId}/condition-records")
    @Operation(summary = "Ghi nhận tình trạng tài sản", description = "Yêu cầu CSRF. Mỗi lần ghi nhận tạo một bản ghi, kể cả cùng tình trạng. "
            + "Server xác định thời điểm và Account; ghi chú kiểm tra độc lập ghi chú chung. Bản ghi và tình trạng hiện tại commit cùng transaction.")
    @ApiResponses(value = {
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "201", description = CONDITION_SUCCESS),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = NOT_FOUND,
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = SAVE_FAILURE,
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    public ResponseEntity<ApiResponse<AssetConditionRecordResponse>> recordCondition(
            @PathVariable UUID assetId, @RequestBody RecordAssetConditionRequest request) {
        return ResponseEntity.status(201).body(new ApiResponse<>(201, CONDITION_SUCCESS,
                service.recordCondition(assetId, request)));
    }

    @PostMapping("/{assetId}/placements")
    @Operation(summary = "Gán tài sản vào phòng (UC18)", description = "Yêu cầu cookie xác thực và CSRF. "
            + "Chỉ gán tài sản chưa bố trí; server xác định thời điểm và snapshot tình trạng. "
            + "Không đổi tình trạng, không tạo bản ghi tình trạng; vị trí đã thay đổi trả 409, không tự chuyển phòng.")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "201", description = ASSIGN_SUCCESS),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Thiếu phòng đích hoặc UUID/JSON không hợp lệ", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = SESSION_INVALID, content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Không có quyền HOST hoặc CSRF không hợp lệ", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Không thể truy cập tài sản hoặc phòng đích", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409", description = "Đã bố trí, thời điểm không hợp lệ hoặc khoảng chồng lấn", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = ASSIGN_FAILURE, content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    public ResponseEntity<ApiResponse<AssetPlacementResponse>> assignAsset(
            @PathVariable UUID assetId, @RequestBody AssignAssetPlacementRequest request) {
        return ResponseEntity.status(201).body(new ApiResponse<>(201, ASSIGN_SUCCESS, service.assignAsset(assetId, request)));
    }

    @PostMapping("/{assetId}/transfers")
    @Operation(summary = "Chuyển tài sản sang phòng khác (UC18)", description = "Yêu cầu cookie và CSRF. "
            + "sourcePlacementId bắt buộc là nguồn Host đã xác nhận; nguồn cũ trả 409. "
            + "Khép nguồn và mở đích cùng thời điểm, theo [fromAt, toAt), trong một transaction; bảo toàn hai loại lịch sử.")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = TRANSFER_SUCCESS),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Thiếu phòng/nguồn hoặc UUID/JSON không hợp lệ", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = SESSION_INVALID, content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Không có quyền HOST hoặc CSRF không hợp lệ", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Không thể truy cập tài sản hoặc phòng đích", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409", description = "Nguồn thay đổi, trùng phòng hoặc thời điểm/khoảng bố trí không hợp lệ", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = TRANSFER_FAILURE, content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    public ApiResponse<AssetPlacementResponse> transferAsset(@PathVariable UUID assetId, @RequestBody TransferAssetRequest request) {
        return new ApiResponse<>(200, TRANSFER_SUCCESS, service.transferAsset(assetId, request));
    }

    @GetMapping("/{assetId}/history")
    @Operation(summary = "Xem lịch sử vị trí và tình trạng (UC18)", description = "Chỉ Host sở hữu tài sản. "
            + "Hai danh sách độc lập, chưa phân trang: locationHistory theo fromAt DESC/id ASC, conditionHistory theo recordedAt DESC/id ASC. "
            + "Loại chưa có dữ liệu trả []; phòng của bản ghi lấy từ placement đã liên kết, không suy ra từ phòng hiện tại. GET không sửa dữ liệu nghiệp vụ.")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = HISTORY_SUCCESS),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = INVALID_DATA, content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = SESSION_INVALID, content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = FORBIDDEN, content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = NOT_FOUND, content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = HISTORY_FAILURE, content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    public ApiResponse<AssetHistoryResponse> history(@PathVariable UUID assetId) {
        return new ApiResponse<>(200, HISTORY_SUCCESS, service.history(assetId));
    }
}
