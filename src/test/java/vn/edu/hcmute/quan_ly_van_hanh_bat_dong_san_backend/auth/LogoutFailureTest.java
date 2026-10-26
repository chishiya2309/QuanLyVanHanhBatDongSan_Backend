package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.auth;

import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.dao.*;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.TransactionSystemException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.config.AuthProperties;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.AuthController;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.GlobalExceptionHandling;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.security.AuthCookies;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.*;

import java.time.Clock;
import java.util.Optional;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AuthMessages.LOGOUT_FAILURE;

@ExtendWith(OutputCaptureExtension.class)
class LogoutFailureTest {
    private static final String PRIVATE_DETAIL = "private-token-cookie-hash-and-password";

    @Test void successfulLogoutClearsSecurityContextAndSecureCookies() throws Exception {
        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated("user", null, List.of()));
        try {
            var result = api(mock(SessionService.class)).perform(post("/api/v1/auth/logout"))
                    .andExpect(status().isOk()).andReturn();
            assertNull(SecurityContextHolder.getContext().getAuthentication());
            for (var name : List.of("crm_access", "crm_refresh")) {
                String header = result.getResponse().getHeaders("Set-Cookie").stream()
                        .filter(h -> h.startsWith(name + "=")).findFirst().orElseThrow();
                assertTrue(header.contains("; Secure"));
                assertTrue(header.contains("; HttpOnly"));
                assertTrue(header.contains("Max-Age=0"));
                assertTrue(header.contains("SameSite=Lax"));
                assertFalse(header.contains("Domain="));
            }
        } finally { SecurityContextHolder.clearContext(); }
    }

    @ParameterizedTest(name = "storage failure {index}") @MethodSource("storageFailures")
    void storageAndCommitFailuresReturnUc03ErrorWithoutClearingCredentials(RuntimeException failure, CapturedOutput output) throws Exception {
        var service = mock(SessionService.class);
        doThrow(failure).when(service).logout(any(), any());
        var local = new MockHttpSession();
        var result = api(service).perform(post("/api/v1/auth/logout").session(local)
                        .cookie(new Cookie("crm_refresh", PRIVATE_DETAIL), new Cookie("crm_access", PRIVATE_DETAIL)))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.status").value(500))
                .andExpect(jsonPath("$.path").value("/api/v1/auth/logout"))
                .andExpect(jsonPath("$.error").value("Internal Server Error"))
                .andExpect(jsonPath("$.message").value(LOGOUT_FAILURE))
                .andExpect(jsonPath("$.timestamp").exists()).andExpect(jsonPath("$.fieldErrors").isEmpty())
                .andExpect(header().string("Cache-Control", "no-store")).andReturn();
        assertTrue(result.getResponse().getHeaders("Set-Cookie").isEmpty());
        assertFalse(local.isInvalid());
        assertFalse(result.getResponse().getContentAsString().contains(PRIVATE_DETAIL));
        assertFalse(output.getAll().contains(PRIVATE_DETAIL));
        assertTrue(output.getAll().contains("Logout failed: exceptionType="));
    }

    @Test void refreshLookupFailuresAreNotMistakenForAnAbsentSession() throws Exception {
        var sessions = mock(AuthSessionRepository.class);
        var history = mock(RefreshTokenHistoryRepository.class);
        var tokens = mock(RefreshTokens.class);
        when(tokens.isWellFormed(PRIVATE_DETAIL)).thenReturn(true);
        when(tokens.hash(PRIVATE_DETAIL)).thenReturn("hash");
        when(sessions.findIdByTokenHash("hash")).thenReturn(Optional.empty());
        when(history.findSessionIdByTokenHash("hash")).thenThrow(new DataAccessResourceFailureException(PRIVATE_DETAIL));
        var service = new SessionService(mock(AccountRepository.class), sessions, history, tokens, mock(JwtService.class), mock(JwtDecoder.class),
                mock(AuthorizationService.class), Clock.systemUTC());
        var result = api(service).perform(post("/api/v1/auth/logout").cookie(new Cookie("crm_refresh", PRIVATE_DETAIL)))
                .andExpect(status().isInternalServerError()).andExpect(jsonPath("$.message").value(LOGOUT_FAILURE)).andReturn();
        assertTrue(result.getResponse().getHeaders("Set-Cookie").isEmpty());
    }

    private static Stream<RuntimeException> storageFailures() {
        return Stream.of(new DataAccessResourceFailureException(PRIVATE_DETAIL), new QueryTimeoutException(PRIVATE_DETAIL),
                new DataIntegrityViolationException(PRIVATE_DETAIL), new TransactionSystemException(PRIVATE_DETAIL),
                new IllegalArgumentException(PRIVATE_DETAIL));
    }

    private MockMvc api(SessionService sessions) {
        var properties = new AuthProperties("crm", "web", "", "", "https://app.example.test",
                "https://app.example.test/auth/callback", true, false);
        var cookies = new AuthCookies(properties, Clock.systemUTC(), new CookieCsrfTokenRepository());
        var controller = new AuthController(mock(HostRegistrationService.class), mock(AuthenticationService.class),
                sessions, cookies, properties);
        return MockMvcBuilders.standaloneSetup(controller).setControllerAdvice(new GlobalExceptionHandling()).build();
    }
}
