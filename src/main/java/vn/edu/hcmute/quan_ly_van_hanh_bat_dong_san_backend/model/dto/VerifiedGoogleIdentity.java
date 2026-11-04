package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto;

import java.util.Locale;
import java.util.Objects;

/** Construct only from a backend-verified OIDC principal, never from request JSON. */
public record VerifiedGoogleIdentity(String subject, String email, boolean emailVerified,
                                     String hostedDomain, String suggestedName) {
    public VerifiedGoogleIdentity {
        Objects.requireNonNull(subject, "subject");
        if (subject.isBlank() || subject.length() > 255) throw new IllegalArgumentException("Invalid subject");
        email = email == null ? null : email.trim().toLowerCase(Locale.ROOT);
        suggestedName = suggestedName == null ? null : suggestedName.trim();
        if (suggestedName != null && suggestedName.length() > 255) suggestedName = suggestedName.substring(0, 255);
    }

    public boolean authoritativeEmail() {
        if (!emailVerified || email == null || email.length() > 254
                || !email.matches("[^\\s@]+@[^\\s@]+\\.[^\\s@]+")) return false;
        return email.substring(email.lastIndexOf('@') + 1).equals("gmail.com")
                || hostedDomain != null && hostedDomain.length() <= 253
                && hostedDomain.matches("(?i)[a-z0-9](?:[a-z0-9-]*[a-z0-9])?(?:\\.[a-z0-9](?:[a-z0-9-]*[a-z0-9])?)+");
    }

    @Override public String toString() { return "VerifiedGoogleIdentity[redacted]"; }
}
