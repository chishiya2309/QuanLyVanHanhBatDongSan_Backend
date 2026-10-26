package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.HtmlUtils;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.config.AuthProperties;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.config.PasswordResetProperties;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.PasswordResetEmailService;
import java.util.List;
import java.util.Map;

@Service
public class BrevoPasswordResetEmailServiceImpl implements PasswordResetEmailService {
    private final RestClient client;
    private final PasswordResetProperties.Brevo settings;
    private final String frontendUrl;

    public BrevoPasswordResetEmailServiceImpl(@Qualifier("brevoPasswordResetClient") RestClient client,
                                             PasswordResetProperties properties, AuthProperties auth) {
        this.client = client;
        settings = properties.brevo();
        frontendUrl = properties.frontendUri(auth).toASCIIString();
    }

    @Override public void send(String recipient, String token) {
        if (settings.apiKey() == null || settings.apiKey().isBlank()
                || settings.senderEmail() == null || settings.senderEmail().isBlank())
            throw new IllegalStateException("Brevo credentials and sender must be configured");
        String link = HtmlUtils.htmlEscape(frontendUrl + "#token=" + token);
        var body = new EmailPayload(Map.of("email", settings.senderEmail(), "name", settings.senderName()),
                List.of(Map.of("email", recipient)), "Khôi phục mật khẩu",
                "<p>Bạn đã yêu cầu khôi phục mật khẩu.</p><p><a href=\"" + link
                        + "\">Đặt lại mật khẩu</a></p><p>Liên kết có hiệu lực 30 phút và chỉ sử dụng một lần. "
                        + "Nếu bạn không gửi yêu cầu này, hãy bỏ qua email.</p>");
        var response = client.post().uri("/v3/smtp/email").header("api-key", settings.apiKey())
                .contentType(MediaType.APPLICATION_JSON).accept(MediaType.APPLICATION_JSON)
                .body(body).retrieve().toBodilessEntity();
        if (response.getStatusCode().value() != 201) throw new IllegalStateException("Unexpected Brevo response status");
    }

    private record EmailPayload(Map<String, String> sender, List<Map<String, String>> to,
                                String subject, String htmlContent) {
        @Override public String toString() { return "EmailPayload[redacted]"; }
    }
}
