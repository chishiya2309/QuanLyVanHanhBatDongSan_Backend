package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service;

import lombok.RequiredArgsConstructor;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.stereotype.Service;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.config.AuthProperties;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.AuthSession;
import java.time.*;
import java.util.List;

@Service
@RequiredArgsConstructor
public class JwtService {
    private final JwtEncoder encoder;
    private final AuthProperties properties;
    private final Clock clock;

    public Jwt issue(AuthSession session) {
        Instant now = clock.instant();
        Instant maximum = now.plus(Duration.ofMinutes(15));
        Instant expires = maximum.isBefore(session.getExpiresAt()) ? maximum : session.getExpiresAt();
        assert session.getAccount().getId() != null;
        var claims = JwtClaimsSet.builder().issuer(properties.issuer()).audience(List.of(properties.audience()))
                .subject(session.getAccount().getId().toString()).claim("sid", session.getId().toString())
                .claim("role", session.getAccount().getRole().name()).issuedAt(now).expiresAt(expires).build();
        return encoder.encode(JwtEncoderParameters.from(
                JwsHeader.with(SignatureAlgorithm.RS256).keyId("crm").build(), claims));
    }
}
