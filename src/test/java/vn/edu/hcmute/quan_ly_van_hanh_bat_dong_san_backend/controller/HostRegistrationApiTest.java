package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.ObjectMapper;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AccountRole;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AccountStatus;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.AccountRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.HostRepository;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.RegistrationMessages.*;

@SpringBootTest(properties = "app.security.bcrypt-strength=12")
@AutoConfigureMockMvc
@ExtendWith(OutputCaptureExtension.class)
class HostRegistrationApiTest {
    private static final String PATH = "/api/v1/auth/register-host";
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired AccountRepository accounts;
    @Autowired HostRepository hosts;
    @Autowired JdbcTemplate jdbc;
    @Autowired PasswordEncoder encoder;

    @BeforeEach
    void cleanDatabase() {
        jdbc.update("delete from service_price_revisions");
        jdbc.update("delete from room_service_configs");
        jdbc.update("delete from building_service_configs");
        jdbc.update("delete from catalog_services");
        hosts.deleteAll();
        accounts.deleteAll();
    }

    @Test
    void registersAnonymouslyWithNormalizedContactsAndUnmodifiedPassword(CapturedOutput output) throws Exception {
        Map<String, Object> request = valid();
        String password = "  password  ";
        request.put("fullName", "  Nguyễn Văn An  ");
        request.put("email", "  HOST@Example.com  ");
        request.put("phoneNumber", "  +14155552671  ");
        request.put("password", password);
        request.put("confirmPassword", password);

        String response = submit(request).andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value(201))
                .andExpect(jsonPath("$.message").value(SUCCESS))
                .andReturn().getResponse().getContentAsString();
        assertTrue(json.readTree(response).has("data"));
        assertTrue(json.readTree(response).get("data").isNull());
        assertEquals(3, json.readTree(response).size());

        var account = accounts.findAll().getFirst();
        assertEquals(1, accounts.count());
        assertEquals(1, hosts.count());
        assertEquals(2, jdbc.queryForObject("select count(*) from catalog_services where pricing_status='UNCONFIGURED' and not active", Integer.class));
        assertEquals(0, jdbc.queryForObject("select count(*) from service_price_revisions", Integer.class));
        var host = hosts.findAll().getFirst();
        assertEquals("Nguyễn Văn An", host.getBusinessName());
        assertEquals("host@example.com", host.getBusinessEmail());
        assertEquals("host@example.com", account.getLoginName());
        assertEquals("+14155552671", host.getBusinessPhone());
        assertEquals(AccountRole.HOST, account.getRole());
        assertEquals(AccountStatus.ACTIVE, account.getStatus());
        assertTrue(account.getPasswordHash().startsWith("$2a$12$"));
        assertTrue(encoder.matches(password, account.getPasswordHash()));
        assertFalse(encoder.matches(password.trim(), account.getPasswordHash()));
        assertEquals(account.getId(), hosts.findAll().getFirst().getAccount().getId());
        assertFalse(response.contains(password));
        assertFalse(output.getAll().contains(password));
        assertFalse(output.getAll().contains(account.getPasswordHash()));
        assertFalse(json.writeValueAsString(account).contains("passwordHash"));
        assertEquals(0, jdbc.queryForObject("select count(*) from information_schema.columns where lower(table_name)='accounts' and lower(column_name)='confirm_password'", Integer.class));
        assertEquals(0, jdbc.queryForObject("select count(*) from information_schema.columns where lower(table_name)='accounts' and lower(column_name) in ('email','phone_number','full_name')", Integer.class));
    }

    @Test
    void returnsOnlyRequiredErrorsForAllBlankFields() throws Exception {
        Map<String, Object> request = valid();
        request.replaceAll((key, value) -> "   ");
        submit(request).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.fullName").value(FULL_NAME_REQUIRED))
                .andExpect(jsonPath("$.fieldErrors.email").value(EMAIL_REQUIRED))
                .andExpect(jsonPath("$.fieldErrors.phoneNumber").value(PHONE_REQUIRED))
                .andExpect(jsonPath("$.fieldErrors.password").value(PASSWORD_REQUIRED))
                .andExpect(jsonPath("$.fieldErrors.confirmPassword").value(CONFIRM_PASSWORD_REQUIRED));
        assertEquals(0, accounts.count());
        assertEquals(0, hosts.count());
    }

    @Test
    void reportsMissingNullFields() throws Exception {
        submit(Map.of()).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.password").value(PASSWORD_REQUIRED))
                .andExpect(jsonPath("$.fieldErrors.phoneNumber").value(PHONE_REQUIRED));
        assertEquals(0, accounts.count());
    }

    @ParameterizedTest
    @CsvSource({
            "email,not-an-email,Email không đúng định dạng",
            "phoneNumber,034798324,Số điện thoại không hợp lệ",
            "phoneNumber,03479832430,Số điện thoại không hợp lệ",
            "phoneNumber,0247983243,Số điện thoại không hợp lệ",
            "phoneNumber,034 7983243,Số điện thoại không hợp lệ",
            "phoneNumber,034-798-3243,Số điện thoại không hợp lệ",
            "phoneNumber,034798324a,Số điện thoại không hợp lệ",
            "phoneNumber,+1,Số điện thoại không hợp lệ",
            "phoneNumber,+0123456789,Số điện thoại không hợp lệ",
            "phoneNumber,+1234567890123456,Số điện thoại không hợp lệ",
            "phoneNumber,+84 901234567,Số điện thoại không hợp lệ",
            "password,short,Mật khẩu phải có tối thiểu 8 ký tự",
            "confirmPassword,different-password,Xác nhận mật khẩu không trùng khớp"
    })
    void rejectsInvalidFields(String field, String value, String expected) throws Exception {
        Map<String, Object> request = valid();
        request.put(field, value);
        submit(request).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors." + field).value(expected));
        assertEquals(0, accounts.count());
    }

    @Test
    void doesNotTrimPasswordForConfirmationComparison() throws Exception {
        Map<String, Object> request = valid();
        request.put("confirmPassword", " Password123 ");
        submit(request).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.confirmPassword").value(PASSWORD_MISMATCH));
    }

    @Test
    void rejectsBcryptByteLimitWithoutTruncation() throws Exception {
        Map<String, Object> request = valid();
        request.put("password", "é".repeat(37));
        request.put("confirmPassword", "é".repeat(37));
        submit(request).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.password").value(LONG_PASSWORD));
    }

    @Test
    void detectsCaseInsensitiveEmailAndPhoneConflicts() throws Exception {
        submit(valid()).andExpect(status().isCreated());
        Map<String, Object> request = valid();
        request.put("email", "  HOST@EXAMPLE.COM  ");
        submit(request).andExpect(status().isConflict())
                .andExpect(jsonPath("$.fieldErrors.email").value(DUPLICATE_EMAIL))
                .andExpect(jsonPath("$.fieldErrors.phoneNumber").value(DUPLICATE_PHONE));
        assertEquals(1, accounts.count());
        assertEquals(1, hosts.count());
    }

    @ParameterizedTest
    @CsvSource({
            "0347983243,+84347983243",
            "0989897676,+84989897676",
            "0547983243,+84547983243",
            "0747983243,+84747983243",
            "0847983243,+84847983243",
            "'  0347983243  ',+84347983243",
            "+84347983243,+84347983243",
            "+442079460958,+442079460958"
    })
    void acceptsAndStoresNormalizedPhones(String input, String expected) throws Exception {
        var request = valid();
        request.put("phoneNumber", input);
        submit(request).andExpect(status().isCreated());
        assertEquals(expected, hosts.findAll().getFirst().getBusinessPhone());
    }

    @ParameterizedTest
    @CsvSource({"0347983243,+84347983243", "+84347983243,0347983243"})
    void detectsTheSamePhoneAcrossDomesticAndInternationalForms(String first, String second) throws Exception {
        var request = valid();
        request.put("phoneNumber", first);
        submit(request).andExpect(status().isCreated());
        request.put("email", "other@example.com");
        request.put("phoneNumber", second);
        submit(request).andExpect(status().isConflict())
                .andExpect(jsonPath("$.fieldErrors.phoneNumber").value(DUPLICATE_PHONE));
        assertEquals(1, accounts.count());
        assertEquals(1, hosts.count());
    }

    @ParameterizedTest
    @ValueSource(strings = {"email", "phoneNumber"})
    void mapsUniqueConstraintRaceToConflict(String duplicateField) throws Exception {
        CountDownLatch start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var tasks = List.of(1, 2).stream().map(number ->
                    executor.submit(() -> {
                        assertTrue(start.await(5, TimeUnit.SECONDS));
                        Map<String, Object> request = valid();
                        if (duplicateField.equals("email")) {
                            request.put("phoneNumber", number == 1 ? "+14155552671" : "+442079460958");
                        } else {
                            request.put("email", "host" + number + "@example.com");
                            request.put("phoneNumber", number == 1 ? "0347983243" : "+84347983243");
                        }
                        return submit(request).andReturn();
                    })).toList();
            start.countDown();
            var results = List.of(tasks.get(0).get(30, TimeUnit.SECONDS), tasks.get(1).get(30, TimeUnit.SECONDS));
            assertEquals(List.of(201, 409), results.stream().map(r -> r.getResponse().getStatus()).sorted().toList());
            MvcResult conflict = results.stream().filter(r -> r.getResponse().getStatus() == 409).findFirst().orElseThrow();
            String expected = duplicateField.equals("email") ? DUPLICATE_EMAIL : DUPLICATE_PHONE;
            assertEquals(expected, json.readTree(conflict.getResponse().getContentAsString()).path("fieldErrors").path(duplicateField).asText());
        }
        assertEquals(1, accounts.count());
        assertEquals(1, hosts.count());
    }

    @Test
    void rollsBackAccountWhenHostInsertFails() throws Exception {
        jdbc.execute("alter table hosts add constraint test_fail_host check (business_name <> '__FAIL_HOST__')");
        try {
            Map<String, Object> request = valid();
            request.put("fullName", "__FAIL_HOST__");
            submit(request).andExpect(status().isInternalServerError())
                    .andExpect(jsonPath("$.message").value(FAILURE))
                    .andExpect(jsonPath("$.path").value(PATH))
                    .andExpect(jsonPath("$.error").value("Internal Server Error"));
            assertEquals(0, accounts.count());
            assertEquals(0, hosts.count());
        } finally {
            jdbc.execute("alter table hosts drop constraint test_fail_host");
        }
    }

    @Test
    void malformedJsonDoesNotExposePayload(CapturedOutput output) throws Exception {
        String secret = "super-secret-password";
        String response = mvc.perform(post(PATH).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"password\":\"" + secret + "\",broken}"))
                .andExpect(status().isBadRequest()).andReturn().getResponse().getContentAsString();
        assertFalse(response.contains(secret));
        assertFalse(output.getAll().contains(secret));
        assertEquals(0, accounts.count());
    }

    @Test
    void keepsOtherRoutesProtectedAndDocumentsEndpoint() throws Exception {
        mvc.perform(get("/user/1")).andExpect(status().isForbidden());
        var docs = mvc.perform(get("/v3/api-docs")).andExpect(status().isOk())
                .andExpect(jsonPath("$.paths['" + PATH + "'].post.responses['201']").exists())
                .andExpect(jsonPath("$.paths['" + PATH + "'].post.responses['409']").exists())
                .andReturn().getResponse().getContentAsString();
        var phoneSchema = json.readTree(docs).path("components").path("schemas")
                .path("HostRegistrationRequest").path("properties").path("phoneNumber");
        assertEquals("0347983243", phoneSchema.path("example").asText());
        String pattern = phoneSchema.path("pattern").asText();
        assertTrue("0347983243".matches(pattern));
        assertTrue("+84347983243".matches(pattern));
        assertTrue("+14155552671".matches(pattern));
        assertFalse("034798324".matches(pattern));
    }

    private org.springframework.test.web.servlet.ResultActions submit(Map<String, Object> request) throws Exception {
        return mvc.perform(post(PATH).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(request)));
    }

    private Map<String, Object> valid() {
        Map<String, Object> request = new LinkedHashMap<>();
        request.put("fullName", "Nguyễn Văn An");
        request.put("email", "host@example.com");
        request.put("phoneNumber", "+84901234567");
        request.put("password", "Password123");
        request.put("confirmPassword", "Password123");
        return request;
    }
}
