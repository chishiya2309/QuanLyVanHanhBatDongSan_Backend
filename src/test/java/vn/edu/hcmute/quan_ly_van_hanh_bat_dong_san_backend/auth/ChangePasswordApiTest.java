package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.auth;

import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import tools.jackson.databind.ObjectMapper;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AccountRole;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.ChangePasswordMessages;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.Account;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.Host;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.BrandInfo;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.AccountRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.HostRepository;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.ChangePasswordMessages.*;

@SpringBootTest(properties = "uc02.api-tests=true")
@AutoConfigureMockMvc
@Import(AuthTestConfiguration.class)
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class ChangePasswordApiTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired AccountRepository accounts;
    @Autowired HostRepository hosts;
    @Autowired JdbcTemplate jdbc;
    @Autowired PasswordEncoder encoder;
    @Autowired MutableClock clock;

    private String passwordHash;
    private final String oldPassword = "oldPassword123";

    @BeforeAll
    void hashPassword() {
        passwordHash = encoder.encode(oldPassword);
    }

    @BeforeEach
    void reset() {
        clock.reset();
        for (String table : List.of("password_reset_tokens", "admin_profiles", "refresh_token_history", "auth_sessions",
                "external_identities", "pending_external_logins", "vehicles", "customers", "service_price_revisions", "room_service_configs", "building_service_configs", "catalog_services", "hosts", "accounts")) {
            jdbc.update("delete from " + table);
        }
    }

    @ParameterizedTest
    @EnumSource(AccountRole.class)
    void changePasswordSuccessfulForEveryRole(AccountRole role) throws Exception {
        fixture(role, "user");
        MvcResult loginResult = login("user", oldPassword).andExpect(status().isOk()).andReturn();
        Cookie accessCookie = cookie(loginResult, "crm_access");

        String newPassword = "newSecurePassword123";
        MvcResult changeResult = changePassword(accessCookie, oldPassword, newPassword, newPassword)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value(200))
                .andExpect(jsonPath("$.message").value(SUCCESS))
                .andReturn();

        assertDeletedCookie(changeResult, "crm_access", "/api");
        assertDeletedCookie(changeResult, "crm_refresh", "/api/v1/auth");

        int activeSessionCount = jdbc.queryForObject(
                "select count(*) from auth_sessions where revoked_at is null", Integer.class);
        assertEquals(0, activeSessionCount);

        login("user", oldPassword).andExpect(status().isUnauthorized());
        login("user", newPassword).andExpect(status().isOk());
    }

    @Test
    void multiSessionRevocationUponChangePassword() throws Exception {
        fixture(AccountRole.ADMIN, "adminuser");

        MvcResult session1Result = login("adminuser", oldPassword).andExpect(status().isOk()).andReturn();
        Cookie session1Access = cookie(session1Result, "crm_access");

        MvcResult session2Result = login("adminuser", oldPassword).andExpect(status().isOk()).andReturn();
        Cookie session2Access = cookie(session2Result, "crm_access");
        Cookie session2Refresh = cookie(session2Result, "crm_refresh");

        int initialActive = jdbc.queryForObject(
                "select count(*) from auth_sessions where revoked_at is null", Integer.class);
        assertEquals(2, initialActive);

        String newPassword = "brandNewPassword456";
        changePassword(session1Access, oldPassword, newPassword, newPassword)
                .andExpect(status().isOk());

        int remainingActive = jdbc.queryForObject(
                "select count(*) from auth_sessions where revoked_at is null", Integer.class);
        assertEquals(0, remainingActive);

        mvc.perform(CsrfTestClient.protect(mvc, post("/api/v1/auth/refresh")).cookie(session2Refresh))
                .andExpect(status().isUnauthorized());

        mvc.perform(get("/api/v1/auth/me").cookie(session2Access))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void wrongCurrentPasswordReturnsBadRequest() throws Exception {
        fixture(AccountRole.ADMIN, "adminuser");
        MvcResult loginResult = login("adminuser", oldPassword).andExpect(status().isOk()).andReturn();
        Cookie accessCookie = cookie(loginResult, "crm_access");

        changePassword(accessCookie, "incorrectPassword", "newPassword123", "newPassword123")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").value(CURRENT_PASSWORD_INCORRECT))
                .andExpect(jsonPath("$.fieldErrors.currentPassword").value(CURRENT_PASSWORD_INCORRECT));

        int activeSessions = jdbc.queryForObject(
                "select count(*) from auth_sessions where revoked_at is null", Integer.class);
        assertEquals(1, activeSessions);

        login("adminuser", oldPassword).andExpect(status().isOk());
    }

    @Test
    void newPasswordShorterThan8CharsReturnsBadRequest() throws Exception {
        fixture(AccountRole.ADMIN, "adminuser");
        MvcResult loginResult = login("adminuser", oldPassword).andExpect(status().isOk()).andReturn();
        Cookie accessCookie = cookie(loginResult, "crm_access");

        changePassword(accessCookie, oldPassword, "1234567", "1234567")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").value(NEW_PASSWORD_MIN_LENGTH))
                .andExpect(jsonPath("$.fieldErrors.newPassword").value(NEW_PASSWORD_MIN_LENGTH));
    }

    @Test
    void newPasswordLongerThan72BytesUtf8ReturnsBadRequest() throws Exception {
        fixture(AccountRole.ADMIN, "adminuser");
        MvcResult loginResult = login("adminuser", oldPassword).andExpect(status().isOk()).andReturn();
        Cookie accessCookie = cookie(loginResult, "crm_access");

        String longPassword73 = "a".repeat(73);
        assertEquals(73, longPassword73.getBytes(StandardCharsets.UTF_8).length);

        changePassword(accessCookie, oldPassword, longPassword73, longPassword73)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").value(NEW_PASSWORD_MAX_BYTES))
                .andExpect(jsonPath("$.fieldErrors.newPassword").value(NEW_PASSWORD_MAX_BYTES));

        String vietnameseLongPassword = "MậtKhẩuBảoMậtCựcKỳDàiVàPhứcTạpChoHệThống1234567890!@#$%^&*()_+MậtKhẩuBảoMật";
        assertTrue(vietnameseLongPassword.getBytes(StandardCharsets.UTF_8).length > 72);

        changePassword(accessCookie, oldPassword, vietnameseLongPassword, vietnameseLongPassword)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").value(NEW_PASSWORD_MAX_BYTES))
                .andExpect(jsonPath("$.fieldErrors.newPassword").value(NEW_PASSWORD_MAX_BYTES));
    }

    @Test
    void confirmPasswordMismatchReturnsBadRequest() throws Exception {
        fixture(AccountRole.ADMIN, "adminuser");
        MvcResult loginResult = login("adminuser", oldPassword).andExpect(status().isOk()).andReturn();
        Cookie accessCookie = cookie(loginResult, "crm_access");

        changePassword(accessCookie, oldPassword, "newSecretPassword1", "newSecretPassword2")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").value(CONFIRM_PASSWORD_MISMATCH))
                .andExpect(jsonPath("$.fieldErrors.confirmPassword").value(CONFIRM_PASSWORD_MISMATCH));
    }

    @Test
    void missingRequiredFieldsReturnsSpecificErrorMessages() throws Exception {
        fixture(AccountRole.ADMIN, "adminuser");
        MvcResult loginResult = login("adminuser", oldPassword).andExpect(status().isOk()).andReturn();
        Cookie accessCookie = cookie(loginResult, "crm_access");

        changePassword(accessCookie, "", "newPassword123", "newPassword123")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.currentPassword").value(CURRENT_PASSWORD_REQUIRED));

        changePassword(accessCookie, oldPassword, "", "newPassword123")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.newPassword").value(NEW_PASSWORD_REQUIRED));

        changePassword(accessCookie, oldPassword, "newPassword123", "")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.confirmPassword").value(CONFIRM_PASSWORD_REQUIRED));

        changePassword(accessCookie, "", "", "")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.currentPassword").value(CURRENT_PASSWORD_REQUIRED))
                .andExpect(jsonPath("$.fieldErrors.newPassword").value(NEW_PASSWORD_REQUIRED))
                .andExpect(jsonPath("$.fieldErrors.confirmPassword").value(CONFIRM_PASSWORD_REQUIRED));
    }

    @Test
    void unauthenticatedReturnsUnauthorizedWithUc05Message() throws Exception {
        mvc.perform(CsrfTestClient.protect(mvc, post("/api/v1/auth/change-password"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "currentPassword", oldPassword,
                                "newPassword", "newPassword123",
                                "confirmPassword", "newPassword123"))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value(SESSION_INVALID));
    }

    @Test
    void lockedAccountReturnsForbiddenWithUc05Message() throws Exception {
        Account account = fixture(AccountRole.ADMIN, "adminuser");
        MvcResult loginResult = login("adminuser", oldPassword).andExpect(status().isOk()).andReturn();
        Cookie accessCookie = cookie(loginResult, "crm_access");

        jdbc.update("update accounts set status='LOCKED' where id=?", account.getId());

        changePassword(accessCookie, oldPassword, "newPassword123", "newPassword123")
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value(ACCOUNT_NOT_ALLOWED));
    }

    @Test
    void missingCsrfReturnsForbidden() throws Exception {
        fixture(AccountRole.ADMIN, "adminuser");
        MvcResult loginResult = login("adminuser", oldPassword).andExpect(status().isOk()).andReturn();
        Cookie accessCookie = cookie(loginResult, "crm_access");

        mvc.perform(post("/api/v1/auth/change-password")
                        .cookie(accessCookie)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "currentPassword", oldPassword,
                                "newPassword", "newPassword123",
                                "confirmPassword", "newPassword123"))))
                .andExpect(status().isForbidden());
    }

    @Test
    void swaggerDocsIncludeChangePasswordEndpoint() throws Exception {
        mvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paths['/api/v1/auth/change-password'].post").exists())
                .andExpect(jsonPath("$.paths['/api/v1/auth/change-password'].post.responses['200']").exists())
                .andExpect(jsonPath("$.paths['/api/v1/auth/change-password'].post.responses['400']").exists())
                .andExpect(jsonPath("$.paths['/api/v1/auth/change-password'].post.responses['401']").exists())
                .andExpect(jsonPath("$.paths['/api/v1/auth/change-password'].post.responses['403']").exists())
                .andExpect(jsonPath("$.paths['/api/v1/auth/change-password'].post.responses['500']").exists());
    }

    private ResultActions changePassword(Cookie accessCookie, String current, String newPass, String confirm) throws Exception {
        Map<String, String> payload = Map.of(
                "currentPassword", current,
                "newPassword", newPass,
                "confirmPassword", confirm
        );
        var request = CsrfTestClient.protect(mvc, post("/api/v1/auth/change-password"))
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(payload));
        if (accessCookie != null) {
            request.cookie(accessCookie);
        }
        return mvc.perform(request);
    }

    private ResultActions login(String name, String password) throws Exception {
        return mvc.perform(CsrfTestClient.protect(mvc, post("/api/v1/auth/login"))
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("loginName", name, "password", password))));
    }

    private Account fixture(AccountRole role, String name) {
        Account account = accounts.saveAndFlush(new Account(name, passwordHash, role));
        if (role == AccountRole.HOST) {
            hosts.saveAndFlush(new Host(account,
                    new BrandInfo(name, null, "+849" + Math.abs(name.hashCode()), name.toLowerCase() + "@example.com", null)));
        }
        if (role == AccountRole.CUSTOMER) {
            Account owner = accounts.saveAndFlush(new Account("owner" + name, passwordHash, AccountRole.HOST));
            Host host = hosts.saveAndFlush(new Host(owner,
                    new BrandInfo("Owner" + name, null, "+84901234567", "owner" + name + "@example.com", null)));
            UUID id = UUID.randomUUID();
            jdbc.update("insert into customers(id, full_name, host_id, account_id) values(?,?,?,?)",
                    id, "Customer", host.getId(), account.getId());
        }
        return account;
    }

    private static Cookie cookie(MvcResult result, String name) {
        return result.getResponse().getHeaders("Set-Cookie").stream()
                .filter(h -> h.startsWith(name + "="))
                .map(h -> new Cookie(name, h.substring(name.length() + 1, h.indexOf(';'))))
                .findFirst()
                .orElseThrow();
    }

    private void assertDeletedCookie(MvcResult result, String name, String path) {
        var headers = result.getResponse().getHeaders("Set-Cookie").stream()
                .filter(h -> h.startsWith(name + "="))
                .toList();
        assertEquals(1, headers.size());
        String header = headers.getFirst();
        assertTrue(header.contains("Path=" + path + ";"));
        assertTrue(header.contains("Max-Age=0"));
        assertTrue(header.contains("HttpOnly"));
    }
}
