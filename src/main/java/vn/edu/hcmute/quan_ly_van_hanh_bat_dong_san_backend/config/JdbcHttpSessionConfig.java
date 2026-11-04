package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.config;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.*;
import org.springframework.session.jdbc.config.annotation.web.http.EnableJdbcHttpSession;
import org.springframework.session.web.http.DefaultCookieSerializer;

@Configuration(proxyBeanMethods = false)
@EnableJdbcHttpSession(maxInactiveIntervalInSeconds = 300)
@ConditionalOnProperty(name = "app.auth.jdbc-session-enabled", havingValue = "true", matchIfMissing = true)
public class JdbcHttpSessionConfig {
    @Bean public DefaultCookieSerializer cookieSerializer(AuthProperties properties) {
        var cookie = new DefaultCookieSerializer();
        cookie.setCookieName("JSESSIONID");
        cookie.setCookiePath("/");
        cookie.setUseHttpOnlyCookie(true);
        cookie.setUseSecureCookie(properties.secureCookies());
        cookie.setSameSite("Lax");
        return cookie;
    }
}
