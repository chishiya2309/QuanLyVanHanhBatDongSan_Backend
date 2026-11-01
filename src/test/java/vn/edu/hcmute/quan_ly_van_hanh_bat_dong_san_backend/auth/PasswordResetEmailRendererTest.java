package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.auth;

import org.junit.jupiter.api.Test;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl.PasswordResetEmailRenderer;
import java.nio.file.Files;
import java.nio.file.Path;
import static org.junit.jupiter.api.Assertions.*;

class PasswordResetEmailRendererTest {
    private final PasswordResetEmailRenderer renderer = new PasswordResetEmailRenderer();

    @Test void rendersConsistentAccessibleHtmlAndPlainTextWithoutExternalAssets() {
        String link = "https://app.example.test/reset-password#token=example-token";
        var content = renderer.render(link);
        assertEquals("Đặt lại mật khẩu RentOps", content.subject());
        for (String phrase : new String[]{"RentOps", "Đặt lại mật khẩu", "30 phút", "chỉ sử dụng một lần", "Nếu bạn không gửi yêu cầu này"}) {
            assertTrue(content.htmlContent().contains(phrase));
            assertTrue(content.textContent().contains(phrase));
        }
        assertTrue(content.htmlContent().contains("lang=\"vi\""));
        assertTrue(content.htmlContent().contains("role=\"presentation\""));
        assertTrue(content.htmlContent().contains("max-width:600px"));
        assertTrue(content.htmlContent().contains("<!--[if mso]>"));
        assertTrue(content.htmlContent().contains("href=\"" + link + "\""));
        for (String unsupported : new String[]{"{{", "var(--", "oklch(", "<script", "<img", "@import", "fonts.googleapis"}) assertFalse(content.htmlContent().contains(unsupported));
        assertFalse(content.toString().contains("example-token"));
    }

    @Test void escapesHtmlButKeepsPlainTextUrlAndDoesNotEchoMalformedSecrets() {
        String link = "https://app.example.test/reset-password#token=a&value='b'";
        var content = renderer.render(link);
        assertTrue(content.htmlContent().contains("token=a&amp;value=&#39;b&#39;"));
        assertTrue(content.textContent().contains(link));
        for (String invalid : new String[]{"javascript:alert(1)", "https://user:secret@app.example.test/reset#token=x", "https://app.example.test/reset#token=<secret>"}) {
            var failure = assertThrows(IllegalArgumentException.class, () -> renderer.render(invalid));
            assertFalse(failure.getMessage().contains(invalid));
        }
    }

    @Test void exportsPreviewFromTheProductionRendererWithASyntheticLongToken() throws Exception {
        var content = renderer.render("https://app.example.test/reset-password#token=preview-only-" + "a".repeat(96));
        Path output = Path.of("target", "password-reset-email-preview");
        Files.createDirectories(output);
        Files.writeString(output.resolve("password-reset.html"), content.htmlContent());
        Files.writeString(output.resolve("password-reset.txt"), content.textContent());
        assertTrue(content.htmlContent().contains("word-break:break-all"));
    }
}
