package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller;

import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.PaymentProofApprovalRequests.ApproveProofRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.PaymentProofApprovalRequests.BatchApproveProofRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.PaymentProofApprovalRequests.RejectProofRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.ApiResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.PaymentProofApprovalResponses.ApproveProofResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.PaymentProofApprovalResponses.BatchApproveProofResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.PaymentProofApprovalResponses.PendingProofItemResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.PaymentProofApprovalResponses.PendingProofPageResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.PaymentProofApprovalResponses.ProofComparisonCardResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.PaymentProofApprovalResponses.RejectProofResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.PaymentProof.MatchStatus;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.PaymentProofApprovalService;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/host/payment-proofs")
@PreAuthorize("hasRole('HOST')")
@RequiredArgsConstructor
public class HostPaymentProofController {

    private final PaymentProofApprovalService approvalService;

    @GetMapping("/pending")
    @Operation(summary = "Danh sách biên lai chuyển khoản chờ Host duyệt (UC46)")
    public ResponseEntity<ApiResponse<PendingProofPageResponse>> listPending(
            @RequestParam(required = false) UUID buildingId,
            @RequestParam(required = false) UUID roomId,
            @RequestParam(required = false) MatchStatus matchStatus,
            @PageableDefault(size = 20) Pageable pageable
    ) {
        Page<PendingProofItemResponse> page = approvalService.listPendingProofs(buildingId, roomId, matchStatus, pageable);
        PendingProofPageResponse body = new PendingProofPageResponse(
                page.getContent(),
                page.getNumber(),
                page.getSize(),
                page.getTotalElements(),
                page.getTotalPages()
        );
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(new ApiResponse<>(200, "Thành công", body));
    }

    @GetMapping("/{proofId}")
    @Operation(summary = "Xem thẻ đối chiếu chi tiết biên lai chuyển khoản (UC46)")
    public ResponseEntity<ApiResponse<ProofComparisonCardResponse>> getComparisonCard(
            @PathVariable UUID proofId
    ) {
        ProofComparisonCardResponse card = approvalService.getProofComparisonCard(proofId);
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(new ApiResponse<>(200, "Thành công", card));
    }

    @PostMapping("/{proofId}/approve")
    @Operation(summary = "Duyệt biên lai chuyển khoản 1 chạm và gạch nợ hóa đơn (UC46)")
    public ResponseEntity<ApiResponse<ApproveProofResponse>> approve(
            @PathVariable UUID proofId,
            @Valid @RequestBody(required = false) ApproveProofRequest request
    ) {
        ApproveProofResponse result = approvalService.approveProof(proofId, request);
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(new ApiResponse<>(200, result.message(), result));
    }

    @PostMapping("/batch-approve")
    @Operation(summary = "Duyệt nhanh hàng loạt nhiều biên lai khớp 100% (UC46 - 2a)")
    public ResponseEntity<ApiResponse<BatchApproveProofResponse>> batchApprove(
            @Valid @RequestBody BatchApproveProofRequest request
    ) {
        BatchApproveProofResponse result = approvalService.batchApproveProofs(request);
        String msg = "Đã duyệt thành công " + result.succeededCount() + "/" + result.totalRequested() + " biên lai.";
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(new ApiResponse<>(200, msg, result));
    }

    @PostMapping("/{proofId}/reject")
    @Operation(summary = "Từ chối biên lai chuyển khoản kèm lý do (UC46 - 3c)")
    public ResponseEntity<ApiResponse<RejectProofResponse>> reject(
            @PathVariable UUID proofId,
            @Valid @RequestBody RejectProofRequest request
    ) {
        RejectProofResponse result = approvalService.rejectProof(proofId, request);
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(new ApiResponse<>(200, result.message(), result));
    }
}
