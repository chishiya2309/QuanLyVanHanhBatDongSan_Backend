package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.notification;

import com.fasterxml.jackson.annotation.JsonInclude;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.config.PasswordResetProperties;

import java.util.List;
import java.util.Map;

@Service
public class BrevoInvoiceDispatchEmailSender {
    private static final String QR_ATTACHMENT_NAME = "vietqr-thanh-toan.png";

    private final RestClient client;
    private final PasswordResetProperties.Brevo settings;

    public BrevoInvoiceDispatchEmailSender(@Qualifier("brevoPasswordResetClient") RestClient client,
                                           PasswordResetProperties properties) {
        this.client = client;
        this.settings = properties.brevo();
    }

    public void send(String recipientEmail,
                     String subject,
                     String htmlContent,
                     String textContent,
                     String qrPngBase64) {
        if (recipientEmail == null || recipientEmail.isBlank()) {
            throw new IllegalArgumentException("Recipient email must not be blank");
        }
        if (settings == null || settings.apiKey() == null || settings.apiKey().isBlank()
                || settings.senderEmail() == null || settings.senderEmail().isBlank()) {
            throw new IllegalStateException("Brevo credentials and sender must be configured");
        }

        List<BrevoAttachment> attachments = (qrPngBase64 != null && !qrPngBase64.isBlank())
            ? List.of(new BrevoAttachment(QR_ATTACHMENT_NAME, qrPngBase64))
            : null;

        var body = new BrevoEmailPayload(
            Map.of("email", settings.senderEmail(), "name", settings.senderName()),
            List.of(Map.of("email", recipientEmail.trim())),
            subject,
            htmlContent,
            textContent,
            attachments
        );

        var response = client.post()
            .uri("/v3/smtp/email")
            .header("api-key", settings.apiKey())
            .contentType(MediaType.APPLICATION_JSON)
            .accept(MediaType.APPLICATION_JSON)
            .body(body)
            .retrieve()
            .toBodilessEntity();

        if (response.getStatusCode().value() != 201) {
            throw new IllegalStateException("Unexpected Brevo response status: " + response.getStatusCode().value());
        }
    }

    private record BrevoAttachment(String name, String content) {
        @Override
        public String toString() {
            return "BrevoAttachment[name=" + name + "]";
        }
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    private record BrevoEmailPayload(
        Map<String, String> sender,
        List<Map<String, String>> to,
        String subject,
        String htmlContent,
        String textContent,
        List<BrevoAttachment> attachment
    ) {
        @Override
        public String toString() {
            return "BrevoEmailPayload[redacted]";
        }
    }
}
