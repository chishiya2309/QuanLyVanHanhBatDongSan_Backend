package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.InvoiceDispatchResponses.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.InvoiceDispatchException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.InvoiceDispatchService;

import java.lang.reflect.Method;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class InvoiceNotificationControllerTest {

    @Mock
    private InvoiceDispatchService dispatchService;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        var controller = new InvoiceNotificationController(dispatchService);
        mockMvc = MockMvcBuilders.standaloneSetup(controller)
            .setControllerAdvice(new InvoiceNotificationController.ExceptionMapping())
            .build();
    }

    @Test
    void allEndpointsShouldRequireHostRole() {
        for (Method method : InvoiceNotificationController.class.getDeclaredMethods()) {
            if (method.getName().startsWith("get") || method.getName().startsWith("send") || method.getName().startsWith("preview")) {
                PreAuthorize preAuthorize = method.getAnnotation(PreAuthorize.class);
                assertThat(preAuthorize).isNotNull();
                assertThat(preAuthorize.value()).isEqualTo("hasRole('HOST')");
            }
        }
    }

    @Test
    void getSendPreview_shouldReturn200WithPayload() throws Exception {
        UUID invoiceId = UUID.randomUUID();
        var preview = new SendInvoicePreviewResponse(
            invoiceId, "INV-001", "P101", "Building A", UUID.randomUUID(),
            "Nguyen Van A", "0901234567", "khach@example.com",
            LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30), LocalDate.of(2026, 12, 15),
            3_000_000L, 0L, 3_000_000L, List.of(),
            new ChannelOptions(
                new ChannelOption(true, true, "Nguyen Van A", null),
                new ChannelOption(true, true, "khach@example.com", null)
            ),
            "Thông báo hóa đơn INV-001", 500, false, null, false, 0L, null
        );
        when(dispatchService.getSendPreview(invoiceId)).thenReturn(preview);

        mockMvc.perform(get("/api/v1/invoices/host/{invoiceId}/send-preview", invoiceId))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value(200))
            .andExpect(jsonPath("$.data.invoiceNumber").value("INV-001"))
            .andExpect(jsonPath("$.data.channels.inApp.available").value(true));
    }

    @Test
    void sendInvoice_shouldReturn202Accepted() throws Exception {
        UUID invoiceId = UUID.randomUUID();
        UUID dispatchId = UUID.randomUUID();
        when(dispatchService.sendInvoice(eq(invoiceId), any())).thenReturn(
            new SendInvoiceDispatchResponse(
                dispatchId, invoiceId, List.of("IN_APP", "EMAIL"), "PENDING", false,
                Instant.parse("2026-12-06T04:00:00Z"),
                "Yêu cầu gửi hóa đơn đã được tiếp nhận và đang chuyển phát."
            )
        );

        mockMvc.perform(post("/api/v1/invoices/host/{invoiceId}/send", invoiceId)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"channels\":[\"IN_APP\",\"EMAIL\"],\"customMessage\":\"Nhờ thanh toán\"}"))
            .andExpect(status().isAccepted())
            .andExpect(jsonPath("$.status").value(202))
            .andExpect(jsonPath("$.data.dispatchId").value(dispatchId.toString()));
    }

    @Test
    void sendInvoice_whenEmptyChannelsOrTooLongMessage_shouldReturn400ValidationError() throws Exception {
        UUID invoiceId = UUID.randomUUID();
        mockMvc.perform(post("/api/v1/invoices/host/{invoiceId}/send", invoiceId)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"channels\":[]}"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.data.code").value("VALIDATION_ERROR"));

        String longMsg = "a".repeat(501);
        mockMvc.perform(post("/api/v1/invoices/host/{invoiceId}/send", invoiceId)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"channels\":[\"IN_APP\"],\"customMessage\":\"" + longMsg + "\"}"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.data.code").value("VALIDATION_ERROR"));
    }

    @Test
    void sendInvoice_whenRateLimited_shouldReturn429() throws Exception {
        UUID invoiceId = UUID.randomUUID();
        when(dispatchService.sendInvoice(eq(invoiceId), any()))
            .thenThrow(InvoiceDispatchException.rateLimited());

        mockMvc.perform(post("/api/v1/invoices/host/{invoiceId}/send", invoiceId)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"channels\":[\"IN_APP\"]}"))
            .andExpect(status().isTooManyRequests())
            .andExpect(jsonPath("$.data.code").value("INVOICE_SEND_RATE_LIMITED"));
    }

    @Test
    void sendInvoice_whenForbidden_shouldReturn403() throws Exception {
        UUID invoiceId = UUID.randomUUID();
        when(dispatchService.sendInvoice(eq(invoiceId), any()))
            .thenThrow(InvoiceDispatchException.forbidden());

        mockMvc.perform(post("/api/v1/invoices/host/{invoiceId}/send", invoiceId)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"channels\":[\"IN_APP\"]}"))
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.data.code").value("FORBIDDEN"));
    }

    @Test
    void legacySendNotificationEndpoint_shouldRemainBackwardCompatible() throws Exception {
        UUID invoiceId = UUID.randomUUID();
        UUID dispatchId = UUID.randomUUID();
        when(dispatchService.sendInvoiceDefaultChannels(invoiceId)).thenReturn(
            new SendInvoiceDispatchResponse(
                dispatchId, invoiceId, List.of("IN_APP"), "PENDING", false,
                Instant.parse("2026-12-06T04:00:00Z"),
                "Yêu cầu gửi hóa đơn đã được tiếp nhận và đang chuyển phát."
            )
        );

        mockMvc.perform(post("/api/v1/invoices/{invoiceId}/send-notification", invoiceId))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.outboxId").value(dispatchId.toString()))
            .andExpect(jsonPath("$.data.status").value("PENDING"));
    }

    @Test
    void getDispatchHistory_shouldReturn200List() throws Exception {
        UUID invoiceId = UUID.randomUUID();
        UUID dispatchId = UUID.randomUUID();
        when(dispatchService.getDispatchHistory(invoiceId)).thenReturn(List.of(
            new InvoiceDispatchHistoryItemResponse(
                dispatchId, Instant.parse("2026-12-06T04:00:00Z"), UUID.randomUUID(), "Chủ trọ A",
                List.of("IN_APP", "EMAIL"), "Nhắc thanh toán", false, "SUCCEEDED",
                Map.of("IN_APP", "SUCCEEDED", "EMAIL", "SUCCEEDED"), 1, null,
                Instant.parse("2026-12-06T04:00:01Z")
            )
        ));

        mockMvc.perform(get("/api/v1/invoices/host/{invoiceId}/dispatch-history", invoiceId))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data[0].dispatchId").value(dispatchId.toString()))
            .andExpect(jsonPath("$.data[0].status").value("SUCCEEDED"));
    }
}
