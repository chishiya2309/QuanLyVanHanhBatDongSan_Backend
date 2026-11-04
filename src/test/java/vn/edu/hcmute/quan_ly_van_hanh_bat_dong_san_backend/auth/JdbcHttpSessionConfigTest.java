package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.auth;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.embedded.*;
import org.springframework.mock.web.*;
import org.springframework.security.oauth2.core.endpoint.OAuth2AuthorizationRequest;
import org.springframework.session.jdbc.JdbcIndexedSessionRepository;
import org.springframework.session.Session;
import org.springframework.session.SessionRepository;
import org.springframework.session.web.http.*;
import org.springframework.test.context.junit.jupiter.web.SpringJUnitWebConfig;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.config.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.security.GoogleLoginHandlers;
import javax.sql.DataSource;
import java.time.Duration;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

@SpringJUnitWebConfig(JdbcHttpSessionConfigTest.Config.class)
class JdbcHttpSessionConfigTest {
    @Autowired JdbcIndexedSessionRepository repository;
    @Autowired DataSource dataSource;
    @Autowired PlatformTransactionManager transactionManager;
    @Autowired DefaultCookieSerializer cookies;

    @Test void independentRepositoriesShareSerializedOauthStateAndOnboardingAcrossNodes() {
        var authorization = OAuth2AuthorizationRequest.authorizationCode()
                .authorizationUri("https://accounts.google.com/o/oauth2/v2/auth").clientId("fixture-client")
                .redirectUri("https://rentops.example/api/v1/auth/google/callback").state("fixture-state")
                .scopes(java.util.Set.of("openid", "email", "profile"))
                .attributes(a -> { a.put("nonce", "fixture-nonce"); a.put("code_verifier", "fixture-pkce"); }).build();
        var firstNode = asSessionRepository(repository);
        var first = firstNode.createSession();
        first.setAttribute("oauth", authorization);
        first.setMaxInactiveInterval(Duration.ofMinutes(5));
        firstNode.save(first);
        var anotherNode = asSessionRepository(new JdbcIndexedSessionRepository(new JdbcTemplate(dataSource), new TransactionTemplate(transactionManager)));
        var resumed = anotherNode.findById(first.getId());
        assertNotNull(resumed);
        OAuth2AuthorizationRequest restored = resumed.getAttribute("oauth");
        assertEquals(authorization.getState(), restored.getState());
        assertEquals("fixture-pkce", restored.getAttribute("code_verifier"));
        UUID pendingId = UUID.randomUUID();
        resumed.removeAttribute("oauth");
        resumed.setAttribute(GoogleLoginHandlers.PENDING_ID, pendingId);
        resumed.setMaxInactiveInterval(Duration.ofMinutes(15));
        anotherNode.save(resumed);
        var onboarding = firstNode.findById(first.getId());
        assertNotNull(onboarding);
        assertEquals(pendingId, onboarding.getAttribute(GoogleLoginHandlers.PENDING_ID));
        assertEquals(Duration.ofMinutes(15), onboarding.getMaxInactiveInterval());
        assertNull(onboarding.getAttribute("oauth"));
        anotherNode.deleteById(first.getId());
        assertNull(repository.findById(first.getId()));
    }

    @Test void temporarySessionCookieIsSecureHttpOnlyAndSameSiteLax() {
        var response = new MockHttpServletResponse();
        cookies.writeCookieValue(new CookieSerializer.CookieValue(new MockHttpServletRequest(), response, "fixture-session"));
        String header = response.getHeader("Set-Cookie");
        assertNotNull(header);
        assertTrue(header.startsWith("JSESSIONID="));
        assertTrue(header.contains("Secure")); assertTrue(header.contains("HttpOnly"));
        assertTrue(header.contains("SameSite=Lax")); assertTrue(header.contains("Path=/"));
    }

    @SuppressWarnings("unchecked")
    private SessionRepository<Session> asSessionRepository(JdbcIndexedSessionRepository node) {
        return (SessionRepository<Session>) (SessionRepository<?>) node;
    }

    @Configuration(proxyBeanMethods = false) @Import(JdbcHttpSessionConfig.class)
    static class Config {
        @Bean DataSource dataSource() {
            return new EmbeddedDatabaseBuilder().generateUniqueName(true).setType(EmbeddedDatabaseType.H2)
                    .addScript("classpath:org/springframework/session/jdbc/schema-h2.sql").build();
        }
        @Bean PlatformTransactionManager transactionManager(DataSource source) { return new DataSourceTransactionManager(source); }
        @Bean AuthProperties properties() { return new AuthProperties("issuer", "audience", "private", "public",
                "https://rentops.example", "https://rentops.example/auth/callback", true, true); }
    }
}
