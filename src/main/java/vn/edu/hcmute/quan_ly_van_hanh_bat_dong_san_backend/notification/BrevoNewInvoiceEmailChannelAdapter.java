package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.notification;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.config.AuthProperties;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.config.PasswordResetProperties;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.InvoiceNotificationTrigger;

import java.util.List;
import java.util.Map;

@Service
public class BrevoNewInvoiceEmailChannelAdapter implements InvoiceNotificationTrigger.ChannelAdapter {
    private final RestClient client;
    private final PasswordResetProperties.Brevo settings;
    private final String frontendOrigin;

    public BrevoNewInvoiceEmailChannelAdapter(@Qualifier("brevoPasswordResetClient") RestClient client,
                                              PasswordResetProperties properties,
                                              AuthProperties authProperties) {
        this.client = client;
        this.settings = properties.brevo();
        this.frontendOrigin = authProperties.frontendOrigin();
    }

    @Override
    public InvoiceNotificationTrigger.Channel channel() {
        return InvoiceNotificationTrigger.Channel.EMAIL;
    }

    @Override
    public void send(InvoiceNotificationTrigger.DeliveryPayload payload) {
        if (payload.customerEmail() == null || payload.customerEmail().isBlank()) {
            return;
        }
        if (settings.apiKey() == null || settings.apiKey().isBlank()
                || settings.senderEmail() == null || settings.senderEmail().isBlank()) {
            throw new IllegalStateException("Brevo credentials and sender must be configured");
        }
        var content = NewInvoiceContentFormatter.format(payload, frontendOrigin);
        var body = new EmailPayload(
            Map.of("email", settings.senderEmail(), "name", settings.senderName()),
            List.of(Map.of("email", payload.customerEmail())),
            content.title(),
            content.htmlBody(),
            content.plainBody()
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

    private record EmailPayload(Map<String, String> sender, List<Map<String, String>> to,
                                String subject, String htmlContent, String textContent) {
        @Override
        public String toString() {
            return "EmailPayload[redacted]";
        }
    }
}
