package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl;

import java.net.URI;
import java.util.Map;

/** Transactional email tokens are resolved inline for clients without CSS custom properties. */
public final class PasswordResetEmailRenderer {
    private static final Map<String, String> TOKENS = Map.of(
            "paper", "#f7f5f3", "surface", "#fffdfb", "ink", "#302a27", "muted", "#6b625d",
            "accent", "#a12f14", "rule", "#e4ddd7", "wash", "#f1ece7",
            "font", "Arial, Helvetica, sans-serif");

    public record Content(String subject, String htmlContent, String textContent) {
        @Override public String toString() { return "PasswordResetEmailContent[redacted]"; }
    }

    public Content render(String resetLink) {
        URI uri;
        try { uri = URI.create(resetLink); }
        catch (RuntimeException failure) { throw new IllegalArgumentException("Invalid reset email link"); }
        if (uri.getHost() == null || uri.getUserInfo() != null || uri.getFragment() == null
                || !("https".equals(uri.getScheme()) || ("http".equals(uri.getScheme())
                && ("localhost".equals(uri.getHost()) || "127.0.0.1".equals(uri.getHost())))))
            throw new IllegalArgumentException("Invalid reset email link");
        String safeLink = escape(resetLink);
        String html = """
                <!doctype html>
                <html lang="vi"><head><meta charset="UTF-8"><meta name="viewport" content="width=device-width, initial-scale=1">
                <meta name="color-scheme" content="light"><title>Đặt lại mật khẩu RentOps</title>
                <style>html,body{margin:0;padding:0}table{border-collapse:collapse}a:focus-visible{outline:2px solid {{accent}};outline-offset:3px}
                @media only screen and (max-width:620px){.email-outer{padding:16px 12px!important}.email-body{padding:28px 24px!important}.email-title{font-size:26px!important}}
                </style></head>
                <body style="margin:0;padding:0;width:100%;background-color:{{paper}};color:{{ink}};font-family:{{font}};-webkit-text-size-adjust:100%;">
                <div aria-hidden="true" style="display:none;font-size:1px;line-height:1px;max-height:0;max-width:0;opacity:0;overflow:hidden;mso-hide:all;">Liên kết đặt lại mật khẩu có hiệu lực 30 phút và chỉ sử dụng một lần.</div>
                <table role="presentation" width="100%" cellpadding="0" cellspacing="0" bgcolor="{{paper}}" style="width:100%;background-color:{{paper}};"><tr><td align="center" class="email-outer" style="padding:40px 16px;">
                <!--[if mso]><table role="presentation" width="600" cellpadding="0" cellspacing="0"><tr><td><![endif]-->
                <table role="presentation" width="100%" cellpadding="0" cellspacing="0" bgcolor="{{surface}}" style="width:100%;max-width:600px;background-color:{{surface}};border:1px solid {{rule}};border-radius:12px;">
                <tr><td class="email-body" style="padding:36px 40px 28px;border-bottom:1px solid {{rule}};">
                <p style="margin:0;color:{{ink}};font-family:{{font}};font-size:24px;line-height:32px;font-weight:bold;">RentOps<span style="color:{{accent}};">.</span></p>
                <p style="margin:6px 0 0;color:{{muted}};font-family:{{font}};font-size:14px;line-height:22px;">Quản lý vận hành bất động sản</p>
                </td></tr>
                <tr><td class="email-body" style="padding:36px 40px;">
                <h1 class="email-title" style="margin:0 0 20px;color:{{ink}};font-family:{{font}};font-size:30px;line-height:1.25;font-weight:bold;text-wrap:balance;">Đặt lại mật khẩu của&nbsp;bạn</h1>
                <p style="margin:0 0 28px;color:{{ink}};font-family:{{font}};font-size:16px;line-height:26px;">Chúng tôi nhận được yêu cầu đặt lại mật khẩu cho tài khoản RentOps của bạn. Nhấn nút bên dưới để tiếp tục.</p>
                <table role="presentation" cellpadding="0" cellspacing="0" style="margin:0 0 24px;"><tr><td align="center" bgcolor="{{accent}}" style="background-color:{{accent}};border-radius:8px;mso-padding-alt:14px 24px;">
                <a href="{{link}}" style="display:inline-block;padding:14px 24px;border:1px solid {{accent}};border-radius:8px;background-color:{{accent}};color:{{surface}};font-family:{{font}};font-size:16px;line-height:24px;font-weight:bold;text-align:center;text-decoration:none;mso-padding-alt:0;">Đặt lại mật khẩu</a>
                </td></tr></table>
                <p style="margin:0 0 24px;color:{{muted}};font-family:{{font}};font-size:16px;line-height:26px;">Liên kết có hiệu lực <strong style="color:{{ink}};">30 phút</strong> kể từ khi yêu cầu được tạo và chỉ sử dụng một lần.</p>
                <table role="presentation" width="100%" cellpadding="0" cellspacing="0" bgcolor="{{wash}}" style="width:100%;background-color:{{wash}};"><tr><td style="padding:20px;">
                <p style="margin:0;color:{{ink}};font-family:{{font}};font-size:16px;line-height:26px;">Nếu bạn không gửi yêu cầu này, bạn có thể bỏ qua email. Mật khẩu của bạn sẽ không thay đổi khi chưa hoàn tất việc đặt lại.</p>
                </td></tr></table>
                <p style="margin:28px 0 8px;color:{{muted}};font-family:{{font}};font-size:16px;line-height:26px;">Nếu nút không hoạt động, hãy sao chép và mở liên kết sau trong trình duyệt:</p>
                <p style="margin:0;font-family:{{font}};font-size:14px;line-height:24px;word-break:break-all;overflow-wrap:anywhere;">
                <a href="{{link}}" style="color:{{accent}};text-decoration:underline;word-break:break-all;overflow-wrap:anywhere;">{{link}}</a></p>
                </td></tr>
                <tr><td class="email-body" style="padding:24px 40px;border-top:1px solid {{rule}};">
                <p style="margin:0;color:{{muted}};font-family:{{font}};font-size:14px;line-height:24px;">Email này được gửi theo yêu cầu khôi phục mật khẩu tài khoản RentOps.</p>
                </td></tr></table>
                <!--[if mso]></td></tr></table><![endif]-->
                </td></tr></table></body></html>
                """;
        for (var entry : TOKENS.entrySet()) html = html.replace("{{" + entry.getKey() + "}}", entry.getValue());
        html = html.replace("{{link}}", safeLink);
        String text = """
                RentOps
                Quản lý vận hành bất động sản

                Đặt lại mật khẩu của bạn

                Chúng tôi nhận được yêu cầu đặt lại mật khẩu cho tài khoản RentOps của bạn. Nhấn nút bên dưới để tiếp tục.

                Đặt lại mật khẩu:
                %s

                Liên kết có hiệu lực 30 phút kể từ khi yêu cầu được tạo và chỉ sử dụng một lần.

                Nếu bạn không gửi yêu cầu này, bạn có thể bỏ qua email. Mật khẩu của bạn sẽ không thay đổi khi chưa hoàn tất việc đặt lại.

                Nếu nút không hoạt động, hãy sao chép và mở liên kết ở trên trong trình duyệt.

                Email này được gửi theo yêu cầu khôi phục mật khẩu tài khoản RentOps.
                """.formatted(resetLink);
        return new Content("Đặt lại mật khẩu RentOps", html, text);
    }

    private static String escape(String value) {
        return value.replace("&", "&amp;").replace("\"", "&quot;").replace("'", "&#39;")
                .replace("<", "&lt;").replace(">", "&gt;");
    }
}
