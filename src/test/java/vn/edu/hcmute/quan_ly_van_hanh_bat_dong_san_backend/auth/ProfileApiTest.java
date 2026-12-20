package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.auth;

import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.*;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.*;
import tools.jackson.databind.ObjectMapper;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.ProfileFailure;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.BrandInfo;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.ProfileImageStorageService;
import java.awt.image.BufferedImage;
import javax.imageio.ImageIO;
import java.io.*;
import java.time.Duration;
import java.util.*;
import java.util.stream.Stream;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.ProfileMessages.*;

@SpringBootTest(properties = "uc04.api-tests=true")
@AutoConfigureMockMvc
@Import(AuthTestConfiguration.class)
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class ProfileApiTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate jdbc;
    @Autowired AccountRepository accounts;
    @Autowired HostRepository hosts;
    @Autowired AdminProfileRepository admins;
    @Autowired PasswordEncoder encoder;
    @Autowired MutableClock clock;
    @MockitoBean ProfileImageStorageService images;
    String hash;
    final String password = "profile-password";

    @BeforeAll void prepareHash() { hash = encoder.encode(password); }
    @BeforeEach void reset() {
        clock.reset(); org.mockito.Mockito.reset(images);
        for (String table : List.of("password_reset_tokens", "admin_profiles", "refresh_token_history", "auth_sessions", "external_identities", "pending_external_logins", "vehicles", "customers", "service_price_revisions", "room_service_configs", "building_service_configs", "catalog_services", "hosts", "accounts"))
            jdbc.update("delete from " + table);
        when(images.upload(any(), any())).thenAnswer(call -> "profiles/hosts/" + call.getArgument(0) + "/" + UUID.randomUUID() + ".png");
        when(images.presign(anyString())).thenReturn("https://private.example.test/logo?signature=fixture");
    }

    @ParameterizedTest @EnumSource(AccountRole.class)
    void eachRoleSeesOnlyItsOwnProfileFields(AccountRole role) throws Exception {
        var account = fixture(role, "user");
        var grant = login("user");
        var before = state(role, account.getId());
        var result = mvc.perform(get("/api/v1/profile").cookie(access(grant)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.role").value(role.name()))
                .andExpect(jsonPath("$.message").value(VIEW)).andExpect(header().string("Cache-Control", "no-store")).andReturn();
        var data = json.readTree(result.getResponse().getContentAsString()).get("data");
        Set<String> expected = switch (role) {
            case ADMIN -> Set.of("role", "fullName", "phoneNumber", "email");
            case HOST -> Set.of("role", "businessName", "phoneNumber", "email", "officeAddress", "logoUrl");
            case CUSTOMER -> Set.of("role", "fullName", "phoneNumber", "email", "identityType", "identityNo", "birthDate", "address");
        };
        assertEquals(expected, data.propertyNames());
        assertEquals(before, state(role, account.getId()));
        assertFalse(result.getResponse().getContentAsString().contains("password"));
    }

    @Test void corsPreflightAllowsCacheControlHeaderOnProfileEndpoint() throws Exception {
        mvc.perform(options("/api/v1/profile")
                        .header("Origin", "http://localhost:3000")
                        .header("Access-Control-Request-Method", "GET")
                        .header("Access-Control-Request-Headers", "Cache-Control"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:3000"))
                .andExpect(header().string("Access-Control-Allow-Headers", org.hamcrest.Matchers.containsString("Cache-Control")));
    }

    @Test void adminPartialUpdatePreservesEmailAndAllowsExplicitPhoneRemoval() throws Exception {
        var account = fixture(AccountRole.ADMIN, "user");
        var grant = login("user");
        update(grant, "{\"fullName\":\"  New Admin  \"}").andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value(SUCCESS)).andExpect(jsonPath("$.data.fullName").value("New Admin"))
                .andExpect(jsonPath("$.data.phoneNumber").value("+84901234567"))
                .andExpect(jsonPath("$.data.email").value("user@example.test"));
        update(grant, "{\"phoneNumber\":null}").andExpect(status().isOk()).andExpect(jsonPath("$.data.phoneNumber").isEmpty());
        assertEquals("New Admin", state(AccountRole.ADMIN, account.getId()).get("full_name"));
        assertEquals(hash, accounts.findById(account.getId()).orElseThrow().getPasswordHash());
        assertEquals("user", accounts.findById(account.getId()).orElseThrow().getLoginName());
        verifyNoInteractions(images);
    }

    @Test void hostPartialUpdatePreservesContactAndLegacyLogo() throws Exception {
        fixture(AccountRole.HOST, "user");
        var grant = login("user");
        update(grant, "{\"businessName\":\"  New Brand  \"}").andExpect(status().isOk())
                .andExpect(jsonPath("$.data.businessName").value("New Brand"))
                .andExpect(jsonPath("$.data.phoneNumber").value("+84901234567"))
                .andExpect(jsonPath("$.data.email").value("user@example.test"))
                .andExpect(jsonPath("$.data.officeAddress").value("Old office"))
                .andExpect(jsonPath("$.data.logoUrl").value("https://legacy.example.test/logo.png"));
        update(grant, "{\"officeAddress\":null}").andExpect(status().isOk())
                .andExpect(jsonPath("$.data.officeAddress").isEmpty()).andExpect(jsonPath("$.data.businessName").value("New Brand"));
        verifyNoInteractions(images);
    }

    @Test void customerCannotUpdateEvenWhenOnlyAnAllowedLookingFieldIsSent() throws Exception {
        var account = fixture(AccountRole.CUSTOMER, "user");
        var before = state(AccountRole.CUSTOMER, account.getId());
        update(login("user"), "{\"fullName\":\"overwrite\"}").andExpect(status().isForbidden()).andExpect(jsonPath("$.message").value(FORBIDDEN));
        assertEquals(before, state(AccountRole.CUSTOMER, account.getId()));
        verifyNoInteractions(images);
    }

    @ParameterizedTest @ValueSource(strings = {"email", "businessEmail", "loginName", "password", "passwordHash", "role", "status", "ownerId", "googleSubject", "logoUrl", "logoObjectKey"})
    void protectedFieldsRejectTheWholeRequest(String field) throws Exception {
        var account = fixture(AccountRole.HOST, "user");
        var before = state(AccountRole.HOST, account.getId());
        update(login("user"), json.writeValueAsString(Map.of("businessName", "overwrite", field, "changed")))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.message").value(
                        field.equals("email") || field.equals("businessEmail") ? EMAIL_PROTECTED : FIELD_PROTECTED));
        assertEquals(before, state(AccountRole.HOST, account.getId()));
    }

    @Test void clientTargetIdsInBodyQueryOrHeadersCannotSelectAnotherProfile() throws Exception {
        var account = fixture(AccountRole.ADMIN, "user");
        var grant = login("user");
        var before = state(AccountRole.ADMIN, account.getId());
        update(grant, "{\"accountId\":\"" + UUID.randomUUID() + "\",\"fullName\":\"overwrite\"}")
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.message").value(FORBIDDEN));
        for (String query : List.of("accountId", "hostId", "customerId", "profileId", "id"))
            mvc.perform(CsrfTestClient.protect(mvc, patch("/api/v1/profile").param(query, UUID.randomUUID().toString()))
                            .cookie(access(grant)).contentType(MediaType.APPLICATION_JSON).content("{\"fullName\":\"overwrite\"}"))
                    .andExpect(status().isForbidden());
        mvc.perform(CsrfTestClient.protect(mvc, patch("/api/v1/profile").header("X-Account-Id", UUID.randomUUID().toString()))
                        .cookie(access(grant)).contentType(MediaType.APPLICATION_JSON).content("{\"fullName\":\"overwrite\"}"))
                .andExpect(status().isForbidden());
        assertEquals(before, state(AccountRole.ADMIN, account.getId()));
    }

    @ParameterizedTest @MethodSource("invalidFields")
    void validationsUseExactMessagesWithoutPartialWrites(AccountRole role, String payload, String field, String message) throws Exception {
        var account = fixture(role, "user");
        var before = state(role, account.getId());
        update(login("user"), payload).andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors." + field).value(message));
        assertEquals(before, state(role, account.getId()));
    }
    static Stream<Arguments> invalidFields() {
        return Stream.of(
                Arguments.of(AccountRole.ADMIN, "{\"fullName\":null}", "fullName", NAME_REQUIRED),
                Arguments.of(AccountRole.ADMIN, "{\"fullName\":\"  \"}", "fullName", NAME_REQUIRED),
                Arguments.of(AccountRole.HOST, "{\"businessName\":null}", "businessName", HOST_NAME_REQUIRED),
                Arguments.of(AccountRole.HOST, "{\"phoneNumber\":null}", "phoneNumber", PHONE_REQUIRED),
                Arguments.of(AccountRole.HOST, "{\"phoneNumber\":\" \"}", "phoneNumber", PHONE_REQUIRED),
                Arguments.of(AccountRole.HOST, "{\"phoneNumber\":\"034798324\"}", "phoneNumber", PHONE_INVALID),
                Arguments.of(AccountRole.HOST, "{\"phoneNumber\":\"03479832430\"}", "phoneNumber", PHONE_INVALID),
                Arguments.of(AccountRole.HOST, "{\"phoneNumber\":\"0247983243\"}", "phoneNumber", PHONE_INVALID),
                Arguments.of(AccountRole.HOST, "{\"phoneNumber\":\"034 7983243\"}", "phoneNumber", PHONE_INVALID),
                Arguments.of(AccountRole.HOST, "{\"phoneNumber\":\"+84 347983243\"}", "phoneNumber", PHONE_INVALID),
                Arguments.of(AccountRole.HOST, "{\"phoneNumber\":\"+0123456789\"}", "phoneNumber", PHONE_INVALID),
                Arguments.of(AccountRole.HOST, "{\"phoneNumber\":\"+1234567890123456\"}", "phoneNumber", PHONE_INVALID),
                Arguments.of(AccountRole.ADMIN, "{\"phoneNumber\":\"bad\"}", "phoneNumber", PHONE_INVALID),
                Arguments.of(AccountRole.ADMIN, "{\"phoneNumber\":42}", "phoneNumber", FIELD_PROTECTED));
    }

    @Test void phoneUniquenessExcludesSelfAndAppliesOnlyBetweenHosts() throws Exception {
        fixture(AccountRole.HOST, "user"); fixture(AccountRole.HOST, "other");
        var grant = login("user");
        update(grant, "{\"phoneNumber\":\"0901234567\"}").andExpect(status().isOk())
                .andExpect(jsonPath("$.data.phoneNumber").value("+84901234567"));
        update(grant, "{\"phoneNumber\":\"0901234568\",\"businessName\":\"overwrite\"}")
                .andExpect(status().isConflict()).andExpect(jsonPath("$.fieldErrors.phoneNumber").value(PHONE_DUPLICATE));
        fixture(AccountRole.ADMIN, "admin");
        update(login("admin"), "{\"phoneNumber\":\"0901234567\"}").andExpect(status().isOk());
    }

    @ParameterizedTest @EnumSource(value = AccountRole.class, names = {"ADMIN", "HOST"})
    void domesticPhonesAreNormalizedInStorageAndPatchAndGetResponses(AccountRole role) throws Exception {
        var account = fixture(role, "user");
        var grant = login("user");
        update(grant, "{\"phoneNumber\":\"  0347983243  \"}").andExpect(status().isOk())
                .andExpect(jsonPath("$.data.phoneNumber").value("+84347983243"));
        String column = role == AccountRole.ADMIN ? "phone_number" : "business_phone";
        assertEquals("+84347983243", state(role, account.getId()).get(column));
        mvc.perform(get("/api/v1/profile").cookie(access(grant))).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.phoneNumber").value("+84347983243"));
        update(grant, "{\"phoneNumber\":\"+84347983243\"}").andExpect(status().isOk());
    }

    @Test void multipartProfileNormalizesDomesticPhoneBeforeSaving() throws Exception {
        var account = fixture(AccountRole.HOST, "user");
        upload(login("user"), "{\"phoneNumber\":\"0989897676\"}", png()).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.phoneNumber").value("+84989897676"));
        assertEquals("+84989897676", state(AccountRole.HOST, account.getId()).get("business_phone"));
    }

    @ParameterizedTest @EnumSource(AccountRole.class)
    void missingProfilesReturn404WithoutChangingUc02Authentication(AccountRole role) throws Exception {
        var account = fixture(role, "user");
        var grant = login("user");
        jdbc.update("delete from " + table(role) + " where account_id=?", account.getId());
        mvc.perform(get("/api/v1/profile").cookie(access(grant))).andExpect(status().isNotFound()).andExpect(jsonPath("$.message").value(NOT_FOUND));
        if (role != AccountRole.CUSTOMER) update(grant, "{}").andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/auth/me").cookie(access(grant)))
                .andExpect(role == AccountRole.ADMIN ? status().isOk() : status().isForbidden());
        assertEquals(0, jdbc.queryForObject("select count(*) from " + table(role) + " where account_id=?", Integer.class, account.getId()));
    }

    @Test void invalidExpiredAndRevokedSessionsUseUc04MessageAndCsrfRemainsRequired() throws Exception {
        mvc.perform(get("/api/v1/profile")).andExpect(status().isUnauthorized()).andExpect(jsonPath("$.message").value(SESSION_INVALID));
        fixture(AccountRole.ADMIN, "user");
        var grant = login("user");
        mvc.perform(patch("/api/v1/profile").cookie(access(grant)).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.message").value(AuthMessages.CSRF_INVALID));
        mvc.perform(get("/api/v1/profile").cookie(new Cookie("crm_access", "forged"))).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value(SESSION_INVALID));
        clock.advance(Duration.ofMinutes(16));
        update(grant, "{}").andExpect(status().isUnauthorized()).andExpect(jsonPath("$.message").value(SESSION_INVALID));
        clock.reset(); jdbc.update("update auth_sessions set revoked_at=current_timestamp");
        mvc.perform(get("/api/v1/profile").cookie(access(grant))).andExpect(status().isUnauthorized()).andExpect(jsonPath("$.message").value(SESSION_INVALID));
    }

    @Test void uploadingReplacingAndRemovingLogoKeepsCommittedOldObjects() throws Exception {
        fixture(AccountRole.HOST, "user");
        var grant = login("user");
        upload(grant, "{\"businessName\":\"With Logo\"}", png()).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.logoUrl").value("https://private.example.test/logo?signature=fixture"));
        String first = jdbc.queryForObject("select logo_object_key from hosts", String.class);
        assertTrue(first.startsWith("profiles/hosts/"));
        assertNull(jdbc.queryForObject("select logo_url from hosts", String.class));
        mvc.perform(get("/api/v1/profile").cookie(access(grant))).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.logoUrl").value("https://private.example.test/logo?signature=fixture"));
        upload(grant, "{}", png()).andExpect(status().isOk());
        assertNotEquals(first, jdbc.queryForObject("select logo_object_key from hosts", String.class));
        update(grant, "{\"removeLogo\":true}").andExpect(status().isOk()).andExpect(jsonPath("$.data.logoUrl").isEmpty());
        assertNull(jdbc.queryForObject("select logo_object_key from hosts", String.class));
        verify(images, never()).deleteUnreferenced(anyString());
    }

    @Test void badImagesConflictingRemovalAndAdminUploadsAreRejectedBeforeStorage() throws Exception {
        var account = fixture(AccountRole.HOST, "user");
        var grant = login("user");
        var before = state(AccountRole.HOST, account.getId());
        for (byte[] bytes : List.of(new byte[0], "<svg></svg>".getBytes(), Arrays.copyOf(png(), 20), new byte[5242881]))
            upload(grant, "{\"businessName\":\"overwrite\"}", bytes).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value(IMAGE_FAILURE));
        upload(grant, "{\"removeLogo\":true}", png()).andExpect(status().isBadRequest()).andExpect(jsonPath("$.message").value(IMAGE_FAILURE));
        assertEquals(before, state(AccountRole.HOST, account.getId()));
        fixture(AccountRole.ADMIN, "admin");
        upload(login("admin"), "{}", png()).andExpect(status().isBadRequest()).andExpect(jsonPath("$.message").value(FIELD_PROTECTED));
        verifyNoInteractions(images);
    }

    @ParameterizedTest @ValueSource(strings = {"png", "jpeg"})
    void imageContentDeterminesTheStoredTypeInsteadOfTheClientFileName(String format) throws Exception {
        fixture(AccountRole.HOST, "user");
        var out = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(2, 2, BufferedImage.TYPE_INT_RGB), format, out);
        upload(login("user"), "{}", out.toByteArray()).andExpect(status().isOk());
        var image = org.mockito.ArgumentCaptor.forClass(vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.ValidatedProfileImage.class);
        verify(images).upload(any(), image.capture());
        assertEquals(format.equals("png") ? "image/png" : "image/jpeg", image.getValue().contentType());
        assertEquals(format.equals("png") ? "png" : "jpg", image.getValue().extension());
    }

    @Test void s3FailureAndSigningFailureCannotPersistPartialChanges() throws Exception {
        var account = fixture(AccountRole.HOST, "user");
        var grant = login("user");
        var before = state(AccountRole.HOST, account.getId());
        when(images.upload(any(), any())).thenThrow(new ProfileFailure(HttpStatus.INTERNAL_SERVER_ERROR, IMAGE_FAILURE));
        upload(grant, "{\"businessName\":\"overwrite\"}", png()).andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.message").value(IMAGE_FAILURE));
        assertEquals(before, state(AccountRole.HOST, account.getId()));
        String key = "profiles/hosts/" + UUID.randomUUID() + "/" + UUID.randomUUID() + ".png";
        doReturn(key).when(images).upload(any(), any());
        when(images.presign(key)).thenThrow(new ProfileFailure(HttpStatus.INTERNAL_SERVER_ERROR, IMAGE_FAILURE));
        upload(grant, "{\"businessName\":\"overwrite\"}", png()).andExpect(status().isInternalServerError());
        assertEquals(before, state(AccountRole.HOST, account.getId()));
        verify(images).deleteUnreferenced(key);
    }

    @Test void unavailableStoredLogoDegradesGracefullyOnReadTextUpdateAndRemoval() throws Exception {
        var account = fixture(AccountRole.HOST, "user");
        var grant = login("user");
        String foreignKey = "profiles/hosts/" + UUID.randomUUID() + "/" + UUID.randomUUID() + ".png";
        jdbc.update("update hosts set logo_object_key=?, logo_url=null where account_id=?", foreignKey, account.getId());
        when(images.presign(foreignKey)).thenThrow(new ProfileFailure(HttpStatus.INTERNAL_SERVER_ERROR, IMAGE_FAILURE));

        mvc.perform(get("/api/v1/profile").cookie(access(grant)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.businessName").value("Host user"))
                .andExpect(jsonPath("$.data.logoUrl").isEmpty());

        update(grant, "{\"businessName\":\"Updated Without Logo\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.businessName").value("Updated Without Logo"))
                .andExpect(jsonPath("$.data.logoUrl").isEmpty());
        assertEquals("Updated Without Logo", state(AccountRole.HOST, account.getId()).get("business_name"));
        assertEquals(foreignKey, state(AccountRole.HOST, account.getId()).get("logo_object_key"));

        update(grant, "{\"removeLogo\":true}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.logoUrl").isEmpty());
        assertNull(state(AccountRole.HOST, account.getId()).get("logo_object_key"));
    }

    Account fixture(AccountRole role, String name) {
        var account = accounts.saveAndFlush(new Account(name, hash, role));
        if (role == AccountRole.ADMIN) admins.saveAndFlush(new AdminProfile(account, "Admin " + name, name + "@example.test", "+84901234567"));
        if (role == AccountRole.HOST) hosts.saveAndFlush(new Host(account, new BrandInfo("Host " + name, "Old office",
                name.equals("user") ? "+84901234567" : "+84901234568", name + "@example.test", "https://legacy.example.test/logo.png")));
        if (role == AccountRole.CUSTOMER) {
            var owner = accounts.saveAndFlush(new Account("owner-" + name, hash, AccountRole.HOST));
            var host = hosts.saveAndFlush(new Host(owner, new BrandInfo("Owner", null, "+84901234569", "owner@example.test", null)));
            jdbc.update("insert into customers(id, account_id, host_id, full_name, email, phone, identity_type, identity_no, birth_date, address) values(?,?,?,?,?,?,?,?,?,?)",
                    UUID.randomUUID(), account.getId(), host.getId(), "Customer " + name, name + "@example.test", "+84901234567", "CCCD", "012345678901", java.sql.Date.valueOf("2000-01-01"), "Home");
        }
        return account;
    }
    MvcResult login(String name) throws Exception {
        return mvc.perform(CsrfTestClient.protect(mvc, post("/api/v1/auth/login")).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("loginName", name, "password", password)))).andExpect(status().isOk()).andReturn();
    }
    Cookie access(MvcResult grant) { return AuthApiTest.cookie(grant, "crm_access"); }
    ResultActions update(MvcResult grant, String payload) throws Exception {
        return mvc.perform(CsrfTestClient.protect(mvc, patch("/api/v1/profile")).cookie(access(grant))
                .contentType(MediaType.APPLICATION_JSON).content(payload));
    }
    ResultActions upload(MvcResult grant, String payload, byte[] bytes) throws Exception {
        return mvc.perform(CsrfTestClient.protect(mvc, multipart(HttpMethod.PATCH, "/api/v1/profile")
                .file(new MockMultipartFile("profile", "", "application/json", payload.getBytes(java.nio.charset.StandardCharsets.UTF_8)))
                .file(new MockMultipartFile("logo", "untrusted.png", "image/png", bytes))).cookie(access(grant)));
    }
    byte[] png() throws IOException {
        var out = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(2, 2, BufferedImage.TYPE_INT_RGB), "png", out);
        return out.toByteArray();
    }
    Map<String, Object> state(AccountRole role, UUID account) { return jdbc.queryForMap("select * from " + table(role) + " where account_id=?", account); }
    String table(AccountRole role) { return switch (role) { case ADMIN -> "admin_profiles"; case HOST -> "hosts"; case CUSTOMER -> "customers"; }; }
}
