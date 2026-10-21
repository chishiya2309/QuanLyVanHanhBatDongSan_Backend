package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.config;

import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.*;
import org.springframework.core.env.Environment;
import org.springframework.core.io.ResourceLoader;
import org.springframework.security.converter.RsaKeyConverters;
import org.springframework.security.oauth2.core.*;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import java.security.interfaces.*;
import java.time.*;
import java.util.Arrays;
import java.net.URI;

@Configuration
@org.springframework.scheduling.annotation.EnableScheduling
@EnableConfigurationProperties(AuthProperties.class)
public class JwtConfig {
    @Bean public Clock authClock() { return Clock.systemUTC(); }

    @Bean
    public RSAKey signingKey(AuthProperties properties, ResourceLoader resources, Environment environment) throws Exception {
        var profiles = Arrays.asList(environment.getActiveProfiles());
        String frontendHost = URI.create(properties.frontendOrigin()).getHost();
        boolean local = "localhost".equals(frontendHost) || "127.0.0.1".equals(frontendHost);
        if (!properties.secureCookies() && (profiles.contains("prod")
                || !(profiles.contains("isolated-test") || profiles.contains("dev") && local)))
            throw new IllegalStateException("Secure cookies may only be disabled for local development or tests");
        try (var privateInput = resources.getResource(properties.privateKeyLocation()).getInputStream();
             var publicInput = resources.getResource(properties.publicKeyLocation()).getInputStream()) {
            RSAPrivateKey privateKey = RsaKeyConverters.pkcs8().convert(privateInput);
            RSAPublicKey publicKey = RsaKeyConverters.x509().convert(publicInput);
            if (privateKey == null || publicKey == null || publicKey.getModulus().bitLength() < 2048
                    || !privateKey.getModulus().equals(publicKey.getModulus()))
                throw new IllegalArgumentException("A matching RSA key pair of at least 2048 bits is required");
            return new RSAKey.Builder(publicKey).privateKey(privateKey).keyID("crm").build();
        }
    }

    @Bean public JwtEncoder jwtEncoder(RSAKey key) {
        return new NimbusJwtEncoder(new ImmutableJWKSet<>(new JWKSet(key)));
    }

    @Bean public JwtDecoder jwtDecoder(RSAKey key, AuthProperties properties, Clock clock) throws Exception {
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withPublicKey(key.toRSAPublicKey())
                .signatureAlgorithm(SignatureAlgorithm.RS256).build();
        JwtTimestampValidator timestamp = new JwtTimestampValidator(Duration.ZERO);
        timestamp.setClock(clock);
        OAuth2TokenValidator<Jwt> claims = jwt -> jwt.getExpiresAt() != null && jwt.getIssuedAt() != null
                && clock.instant().isBefore(jwt.getExpiresAt()) && !jwt.getIssuedAt().isAfter(clock.instant())
                && jwt.getAudience() != null && jwt.getAudience().contains(properties.audience())
                ? OAuth2TokenValidatorResult.success()
                : OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token"));
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(timestamp,
                new JwtIssuerValidator(properties.issuer()), claims));
        return decoder;
    }
}
