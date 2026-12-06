package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

import java.util.List;
import java.util.UUID;

public final class InvoiceDispatchRequests {
    private InvoiceDispatchRequests() {}

    public record SendInvoiceRequest(
        @NotEmpty(message = "Vui lòng chọn ít nhất một kênh gửi thông báo.")
        List<String> channels,
        @Size(max = 500, message = "Lời nhắn gửi kèm tối đa 500 ký tự.")
        String customMessage,
        Boolean confirmPaidResend
    ) {}

    public record BatchSendPreviewRequest(
        @NotEmpty(message = "Danh sách hóa đơn không được để trống.")
        @Size(max = 100, message = "Chỉ được gửi hàng loạt tối đa 100 hóa đơn mỗi lần.")
        List<UUID> invoiceIds
    ) {}

    public record BatchSendInvoiceRequest(
        @NotEmpty(message = "Danh sách hóa đơn không được để trống.")
        @Size(max = 100, message = "Chỉ được gửi hàng loạt tối đa 100 hóa đơn mỗi lần.")
        List<UUID> invoiceIds,
        @Size(max = 500, message = "Lời nhắn gửi kèm tối đa 500 ký tự.")
        String customMessage,
        Boolean includePaidInvoices
    ) {}
}
