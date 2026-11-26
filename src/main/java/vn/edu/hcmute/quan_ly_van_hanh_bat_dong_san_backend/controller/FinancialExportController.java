package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller;

import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.FinancialExportRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.ApiResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.SessionIdentity;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.FinancialExportService;
import io.swagger.v3.oas.annotations.Operation;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.ObjectMapper;

@RestController
@RequestMapping("/api/v1/reports/finance/export")
@PreAuthorize("hasRole('HOST')")
@RequiredArgsConstructor
public class FinancialExportController {
    private final FinancialExportService service;
    private final ObjectMapper json;

    @PostMapping(value = "/preview", consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Xem trước phạm vi xuất báo cáo tài chính (UC76)")
    public ResponseEntity<ApiResponse<FinancialExportService.Preview>> preview(
            @AuthenticationPrincipal SessionIdentity identity, @RequestBody FinancialExportRequest request) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(
                new ApiResponse<>(200, "Vui lòng xác nhận phạm vi xuất báo cáo.", service.preview(identity, request)));
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Tải báo cáo tài chính đã xác nhận (UC76)",
            description = "Phản hồi multipart/mixed gồm JSON snapshot và tệp file từ cùng ảnh chụp dữ liệu.")
    public ResponseEntity<MultiValueMap<String, HttpEntity<byte[]>>> export(
            @AuthenticationPrincipal SessionIdentity identity, @RequestBody FinancialExportRequest.Confirmed request) {
        var result = service.export(identity, request);
        var parts = new LinkedMultiValueMap<String, HttpEntity<byte[]>>();
        var snapshotHeaders = new HttpHeaders();
        snapshotHeaders.setContentType(MediaType.APPLICATION_JSON);
        snapshotHeaders.setContentDisposition(ContentDisposition.inline().name("snapshot").build());
        parts.add("snapshot", new HttpEntity<>(json.writeValueAsBytes(result.snapshot()), snapshotHeaders));
        var fileHeaders = new HttpHeaders();
        fileHeaders.setContentType(MediaType.parseMediaType(result.file().format().mediaType));
        fileHeaders.setContentDisposition(ContentDisposition.attachment().name("file")
                .filename(result.file().filename()).build());
        parts.add("file", new HttpEntity<>(result.file().bytes(), fileHeaders));
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).contentType(MediaType.MULTIPART_MIXED).body(parts);
    }
}
