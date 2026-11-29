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
        if (!emailVerified || !isBasicEmail(email)) return false;
        return email.substring(email.lastIndexOf('@') + 1).equals("gmail.com")
                || isValidHostedDomain(hostedDomain);
    }

    private static boolean isBasicEmail(String value) {
        if (value == null || value.length() > 254) return false;
        for (int i = 0; i < value.length(); i++) {
            if (Character.isWhitespace(value.charAt(i))) return false;
        }
        int at = value.indexOf('@');
        if (at <= 0 || value.indexOf('@', at + 1) >= 0) return false;
        int dot = value.indexOf('.', at + 2);
        return dot > at + 1 && dot < value.length() - 1;
    }

    private static boolean isValidHostedDomain(String domain) {
        if (domain == null || domain.isEmpty() || domain.length() > 253) return false;
        String[] labels = domain.split("\\.", -1);
        if (labels.length < 2) return false;
        for (String label : labels) {
            if (label.isEmpty()
                    || !isAsciiAlnum(label.charAt(0))
                    || !isAsciiAlnum(label.charAt(label.length() - 1))) {
                return false;
            }
            for (int i = 1; i < label.length() - 1; i++) {
                char c = label.charAt(i);
                if (!isAsciiAlnum(c) && c != '-') return false;
            }
        }
        return true;
    }

    private static boolean isAsciiAlnum(char c) {
        return (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9');
    }

    @Override public String toString() { return "VerifiedGoogleIdentity[redacted]"; }
}
