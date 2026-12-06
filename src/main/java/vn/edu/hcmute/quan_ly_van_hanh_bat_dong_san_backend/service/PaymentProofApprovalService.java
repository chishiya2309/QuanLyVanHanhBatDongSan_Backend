package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.PaymentProofApprovalRequests.ApproveProofRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.PaymentProofApprovalRequests.BatchApproveProofRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.PaymentProofApprovalRequests.RejectProofRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.PaymentProofApprovalResponses.ApproveProofResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.PaymentProofApprovalResponses.BatchApproveProofResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.PaymentProofApprovalResponses.PendingProofItemResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.PaymentProofApprovalResponses.ProofComparisonCardResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.PaymentProofApprovalResponses.RejectProofResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.PaymentProof.MatchStatus;

import java.util.UUID;

public interface PaymentProofApprovalService {

    Page<PendingProofItemResponse> listPendingProofs(
            UUID buildingId,
            UUID roomId,
            MatchStatus matchStatus,
            Pageable pageable
    );

    ProofComparisonCardResponse getProofComparisonCard(UUID proofId);

    ApproveProofResponse approveProof(UUID proofId, ApproveProofRequest request);

    BatchApproveProofResponse batchApproveProofs(BatchApproveProofRequest request);

    RejectProofResponse rejectProof(UUID proofId, RejectProofRequest request);
}
