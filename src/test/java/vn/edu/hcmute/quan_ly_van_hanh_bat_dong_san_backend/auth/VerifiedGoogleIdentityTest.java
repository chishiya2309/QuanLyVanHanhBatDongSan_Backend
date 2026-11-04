package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.auth;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.VerifiedGoogleIdentity;
import static org.junit.jupiter.api.Assertions.*;
class VerifiedGoogleIdentityTest {
    @Test void normalizesOnlyEmailAndKeepsTheSubjectStable() {
        var identity = new VerifiedGoogleIdentity("SubjectCASE", " A.b+rent@GMAIL.COM ", true, null, " Nguyễn An ");
        assertEquals("a.b+rent@gmail.com", identity.email());
        assertEquals("SubjectCASE", identity.subject()); assertEquals("Nguyễn An", identity.suggestedName());
        assertTrue(identity.authoritativeEmail());
        assertFalse(identity.toString().contains(identity.email()));
    }
    @ParameterizedTest @NullAndEmptySource @ValueSource(strings = {"gmail.com.evil.example", "outlook.com", "example.com"})
    void thirdPartyEmailRequiresAGoogleWorkspaceClaim(String domain) {
        String email = domain == null ? null : "user@" + domain;
        assertFalse(new VerifiedGoogleIdentity("sub", email, true, null, null).authoritativeEmail());
    }
    @Test void workspaceRequiresBothVerifiedEmailAndValidHostedDomain() {
        assertTrue(new VerifiedGoogleIdentity("sub", "user@example.com", true, "example.com", null).authoritativeEmail());
        assertFalse(new VerifiedGoogleIdentity("sub", "user@example.com", false, "example.com", null).authoritativeEmail());
        assertFalse(new VerifiedGoogleIdentity("sub", "user@example.com", true, "https://example.com", null).authoritativeEmail());
        assertFalse(new VerifiedGoogleIdentity("sub", "user@gmail.com", false, null, null).authoritativeEmail());
    }
}
