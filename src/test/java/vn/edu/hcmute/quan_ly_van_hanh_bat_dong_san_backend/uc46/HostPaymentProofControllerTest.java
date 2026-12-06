package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.uc46;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.web.PageableHandlerMethodArgumentResolver;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.InvoicePaymentStatus;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.HostPaymentProofController;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.PaymentProofApprovalResponses.ApproveProofResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.FundingFailure;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.PaymentProofApprovalExceptionHandling;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.PaymentProofApprovalService;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class HostPaymentProofControllerTest {

    @Mock
    private PaymentProofApprovalService approvalService;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(new HostPaymentProofController(approvalService))
                .setControllerAdvice(new PaymentProofApprovalExceptionHandling())
                .setCustomArgumentResolvers(new PageableHandlerMethodArgumentResolver())
                .build();
    }

    @Test
    void listPendingReturnsOkEnvelope() throws Exception {
        when(approvalService.listPendingProofs(any(), any(), any(), any()))
                .thenReturn(new PageImpl<>(List.of()));

        mockMvc.perform(get("/api/v1/host/payment-proofs/pending"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value(200))
                .andExpect(jsonPath("$.data.content").isArray());
    }

    @Test
    void oneTapApproveWithEmptyBodySucceeds() throws Exception {
        UUID proofId = UUID.randomUUID();
        UUID invoiceId = UUID.randomUUID();
        UUID paymentId = UUID.randomUUID();
        when(approvalService.approveProof(eq(proofId), any())).thenReturn(new ApproveProofResponse(
                proofId,
                invoiceId,
                "INV-202612-001",
                "P101",
                paymentId,
                UUID.randomUUID(),
                UUID.randomUUID(),
                3_500_000L,
                3_500_000L,
                0L,
                InvoicePaymentStatus.PAID,
                0L,
                null,
                null,
                Instant.parse("2026-12-04T10:00:00Z"),
                "Đã gạch nợ hóa đơn Phòng P101 thành công"
        ));

        mockMvc.perform(post("/api/v1/host/payment-proofs/{proofId}/approve", proofId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Đã gạch nợ hóa đơn Phòng P101 thành công"))
                .andExpect(jsonPath("$.data.invoicePaymentStatus").value("PAID"));
    }

    @Test
    void batchApproveRejectsEmptyProofIdsWith400() throws Exception {
        mockMvc.perform(post("/api/v1/host/payment-proofs/batch-approve")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"proofIds\":[]}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void rejectRequiresNonBlankReason() throws Exception {
        mockMvc.perform(post("/api/v1/host/payment-proofs/{proofId}/reject", UUID.randomUUID())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"   \"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void alreadyProcessedConflictReturns409WithCodeAndMessage() throws Exception {
        UUID proofId = UUID.randomUUID();
        when(approvalService.approveProof(eq(proofId), any()))
                .thenThrow(FundingFailure.conflict("PROOF_ALREADY_PROCESSED", "Biên lai này đã được xử lý trước đó"));

        mockMvc.perform(post("/api/v1/host/payment-proofs/{proofId}/approve", proofId))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("PROOF_ALREADY_PROCESSED"))
                .andExpect(jsonPath("$.message").value("Biên lai này đã được xử lý trước đó"));
    }

    @Test
    void unexpectedSystemError8aReturnsFriendly500Message() throws Exception {
        UUID proofId = UUID.randomUUID();
        when(approvalService.approveProof(eq(proofId), any()))
                .thenThrow(new IllegalStateException("Simulated database crash"));

        mockMvc.perform(post("/api/v1/host/payment-proofs/{proofId}/approve", proofId))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.code").value("SYSTEM_ERROR"))
                .andExpect(jsonPath("$.message").value("Không thể xử lý lúc này do lỗi hệ thống. Vui lòng thử lại sau"));
    }
}
