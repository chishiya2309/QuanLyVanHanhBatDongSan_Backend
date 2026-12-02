package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller;

import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.ApiResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.PublicPaymentLinkService;

import java.math.BigDecimal;

@RestController
@RequestMapping("/api/v1/public/pay")
@RequiredArgsConstructor
public class PublicPaymentController {

    private final PublicPaymentLinkService publicPaymentLinkService;

    @GetMapping("/{token}")
    public ResponseEntity<?> viewInvoice(@PathVariable String token) {
        return ok(publicPaymentLinkService.getPaymentView(token));
    }

    @GetMapping("/{token}/vietqr")
    public ResponseEntity<?> dynamicQr(
            @PathVariable String token,
            @RequestParam(required = false) BigDecimal amount
    ) {
        return ok(publicPaymentLinkService.generateDynamicQr(token, amount));
    }

    @PostMapping(value = "/{token}/proofs", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<?> submitProof(
            @PathVariable String token,
            @RequestPart("file") MultipartFile file,
            @RequestParam(required = false) BigDecimal amount,
            @RequestParam(defaultValue = "false") boolean confirmMismatch,
            @RequestParam(defaultValue = "false") boolean replacePending,
            HttpServletRequest request
    ) {
        String clientIp = extractClientIp(request);
        return ok(publicPaymentLinkService.submitProof(
                token, clientIp, file, amount, confirmMismatch, replacePending
        ));
    }

    @ExceptionHandler(ResponseStatusException.class)
    ResponseEntity<?> handleFailure(ResponseStatusException error) {
        return ResponseEntity.status(error.getStatusCode())
                .cacheControl(CacheControl.noStore())
                .body(new ApiResponse<>(error.getStatusCode().value(), error.getReason(), null));
    }

    private static ResponseEntity<?> ok(Object data) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(new ApiResponse<>(200, "Thành công", data));
    }

    private static String extractClientIp(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }
}
