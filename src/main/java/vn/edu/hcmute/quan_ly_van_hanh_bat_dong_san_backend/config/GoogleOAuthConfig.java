package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.config;

import jakarta.servlet.http.*;
import org.jspecify.annotations.NonNull;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.*;
import org.springframework.security.config.oauth2.client.CommonOAuth2Provider;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.client.*;
import org.springframework.security.oauth2.client.registration.*;
import org.springframework.security.oauth2.client.web.OAuth2AuthorizedClientRepository;

@Configuration
@ConditionalOnProperty(prefix = "app.auth", name = "google-enabled", havingValue = "true")
public class GoogleOAuthConfig {
    @Bean
    public ClientRegistrationRepository clientRegistrationRepository(@Value("${GOOGLE_CLIENT_ID}") String clientId,
            @Value("${GOOGLE_CLIENT_SECRET}") String secret, @Value("${AUTH_GOOGLE_REDIRECT_URI}") String redirect) {
        if (clientId.isBlank() || secret.isBlank()) throw new IllegalArgumentException("Google credentials are required");
        var registration = CommonOAuth2Provider.GOOGLE.getBuilder("google").clientId(clientId).clientSecret(secret)
                .scope("openid", "email", "profile").redirectUri(redirect).build();
        return new InMemoryClientRegistrationRepository(registration);
    }

    @Bean public OAuth2AuthorizedClientRepository transientAuthorizedClients() {
        return new OAuth2AuthorizedClientRepository() {
            @Override public <T extends OAuth2AuthorizedClient> T loadAuthorizedClient(@NonNull String id, @NonNull Authentication principal,
                                                                                       @NonNull HttpServletRequest request) { return null; }
            @Override public void saveAuthorizedClient(@NonNull OAuth2AuthorizedClient client, @NonNull Authentication principal,
                                                       @NonNull HttpServletRequest request, @NonNull HttpServletResponse response) {}
            @Override public void removeAuthorizedClient(@NonNull String id, @NonNull Authentication principal,
                                                         @NonNull HttpServletRequest request, @NonNull HttpServletResponse response) {}
        };
    }
}
