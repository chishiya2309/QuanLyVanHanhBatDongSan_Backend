package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.auth;

import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.*;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AccountRole;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.Account;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.Host;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.BrandInfo;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.AccountRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.HostRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.ProfileImageStorageService;
import java.time.Duration;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AssetMessages.*;
import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AssetRoutes.BASE;

@SpringBootTest(properties = "uc17.api-tests=true")
@AutoConfigureMockMvc
@Import(AuthTestConfiguration.class)
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class AssetManagementApiTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate jdbc;
    @Autowired AccountRepository accounts;
    @Autowired HostRepository hosts;
    @Autowired PasswordEncoder encoder;
    @Autowired MutableClock clock;
    @MockitoBean ProfileImageStorageService images;
    private String passwordHash;
    private int hostNumber;
    static final String PASSWORD = "asset-password-123";

    @BeforeAll void hashPassword() { passwordHash = encoder.encode(PASSWORD); }

    @BeforeEach void clean() {
        clock.reset();
        hostNumber = 0;
        clearAssets();
        for (String table : List.of("password_reset_tokens", "admin_profiles", "refresh_token_history", "auth_sessions",
                "external_identities", "pending_external_logins", "vehicles", "customers", "service_price_revisions", "room_service_configs", "building_service_configs", "catalog_services", "hosts", "accounts"))
            jdbc.update("delete from " + table);
    }

    @AfterEach void clearAssets() {
        jdbc.update("delete from service_price_revisions where room_service_config_id is not null or building_service_config_id is not null");
        jdbc.update("delete from room_service_configs");
        jdbc.update("delete from building_service_configs");
        jdbc.update("delete from asset_condition_records");
        jdbc.update("delete from asset_placements");
        jdbc.update("delete from assets");
        for (String table : List.of("room_state_records", "rooms", "floors", "property_activity_records", "buildings", "areas"))
            jdbc.update("delete from " + table);
    }

    @Test void emptyAndOutOfRangePagesHaveStableMetadata() throws Exception {
        Cookie cookie = login(account(AccountRole.HOST, "owner"));
        list(cookie).andExpect(status().isOk()).andExpect(jsonPath("$.message").value(LIST_SUCCESS))
                .andExpect(jsonPath("$.data.content").isEmpty()).andExpect(jsonPath("$.data.page").value(0))
                .andExpect(jsonPath("$.data.size").value(20)).andExpect(jsonPath("$.data.totalElements").value(0))
                .andExpect(jsonPath("$.data.totalPages").value(0)).andExpect(jsonPath("$.data.first").value(true))
                .andExpect(jsonPath("$.data.last").value(true)).andExpect(header().string("Cache-Control", "no-store"));
        create(cookie, "Bed", 100);
        mvc.perform(get(BASE).cookie(cookie).param("page", "5").param("size", "1"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.content").isEmpty())
                .andExpect(jsonPath("$.data.totalElements").value(1)).andExpect(jsonPath("$.data.totalPages").value(1))
                .andExpect(jsonPath("$.data.first").value(false)).andExpect(jsonPath("$.data.last").value(true));
        mvc.perform(get(BASE).cookie(cookie).param("page", "2147483647").param("size", "100"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.content").isEmpty())
                .andExpect(jsonPath("$.data.totalElements").value(1));
    }

    @Test void createSetsTrustedOwnerAndExactlyOneInitialRecordWithTheSameTime() throws Exception {
        Account owner = account(AccountRole.HOST, "owner");
        Account other = account(AccountRole.HOST, "other");
        Cookie cookie = login(owner);
        var created = write(post(BASE), cookie, """
                {"name":"  Máy lạnh  ","purchaseValue":0,"hostId":"%s","condition":"DAMAGED","note":"ignored"}
                """.formatted(hosts.findByAccountId(other.getId()).orElseThrow().getId()))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.message").value(CREATE_SUCCESS))
                .andExpect(jsonPath("$.data.name").value("Máy lạnh")).andExpect(jsonPath("$.data.purchaseValue").value(0))
                .andExpect(jsonPath("$.data.condition").value("GOOD"))
                .andExpect(jsonPath("$.data.note").value(org.hamcrest.Matchers.nullValue()))
                .andExpect(jsonPath("$.data.createdAt").value(clock.instant().toString()))
                .andExpect(jsonPath("$.data.updatedAt").value(clock.instant().toString())).andReturn();
        UUID id = id(created);
        assertTrue(created.getResponse().getHeader("Location").endsWith(BASE + "/" + id));
        assertEquals(hosts.findByAccountId(owner.getId()).orElseThrow().getId(),
                jdbc.queryForObject("select host_id from assets where id=?", UUID.class, id));
        assertEquals(1, recordCount(id));
        assertEquals(owner.getId(), jdbc.queryForObject("select actor_account_id from asset_condition_records where asset_id=?", UUID.class, id));
        assertEquals("GOOD", jdbc.queryForObject("select condition from asset_condition_records where asset_id=?", String.class, id));
        assertEquals(jdbc.queryForObject("select created_at from assets where id=?", Object.class, id),
                jdbc.queryForObject("select recorded_at from asset_condition_records where asset_id=?", Object.class, id));
        assertEquals(Set.of("assetId", "name", "purchaseValue", "condition", "note", "createdAt", "updatedAt", "currentPlacement"), data(created).propertyNames());
    }

    @Test void searchIsScopedAcrossBothFieldsAndEscapesWildcards() throws Exception {
        Cookie owner = login(account(AccountRole.HOST, "owner"));
        Cookie other = login(account(AccountRole.HOST, "other"));
        UUID first = create(owner, "Máy lạnh 100%_!", 100);
        UUID second = create(owner, "Giường", 200);
        write(put(BASE + "/" + second), owner,
                "{\"name\":\"Giường\",\"purchaseValue\":200,\"note\":\"Máy LẠNH dự phòng\"}").andExpect(status().isOk());
        create(other, "Máy lạnh 100%_!", 300);
        var found = mvc.perform(get(BASE).cookie(owner).param("q", "  MÁY LẠNH  ").param("size", "1"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.content.length()").value(1))
                .andExpect(jsonPath("$.data.totalElements").value(2)).andExpect(jsonPath("$.data.totalPages").value(2)).andReturn();
        UUID expectedFirst = List.of(first, second).stream().min(Comparator.comparing(UUID::toString)).orElseThrow();
        assertEquals(expectedFirst.toString(), data(found).get("content").get(0).get("assetId").asText());
        for (String q : List.of("%", "_", "!", "%_!")) {
            mvc.perform(get(BASE).cookie(owner).param("q", q)).andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.totalElements").value(1))
                    .andExpect(jsonPath("$.data.content[0].assetId").value(first.toString()));
        }
        mvc.perform(get(BASE).cookie(owner).param("q", "may lanh")).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(0));
        mvc.perform(get(BASE).cookie(owner).param("q", "  ")).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(2));
        mvc.perform(get(BASE).cookie(owner).param("page", "1").param("size", "1"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.content.length()").value(1))
                .andExpect(jsonPath("$.data.last").value(true));
    }

    @Test void newestCreatedFirstAndReadsNeverWriteAssetData() throws Exception {
        Cookie cookie = login(account(AccountRole.HOST, "owner"));
        UUID older = create(cookie, "Bed", 10);
        clock.advance(Duration.ofSeconds(1));
        UUID newer = create(cookie, "Bed", 10);
        var before = jdbc.queryForList("select * from assets order by id");
        list(cookie).andExpect(jsonPath("$.data.content[0].assetId").value(newer.toString()))
                .andExpect(jsonPath("$.data.content[1].assetId").value(older.toString()));
        mvc.perform(get(BASE + "/" + older).cookie(cookie)).andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value(DETAIL_SUCCESS));
        assertEquals(before, jdbc.queryForList("select * from assets order by id"));
    }

    @Test void updatesPreserveConditionHistoryAndInspectionsPreserveGeneralInformation() throws Exception {
        Account owner = account(AccountRole.HOST, "owner");
        Cookie cookie = login(owner);
        UUID id = create(cookie, "Bed", 100);
        write(put(BASE + "/" + id), cookie, """
                {"name":"  Bed updated ","purchaseValue":200,"note":" general note ","condition":"RETIRED","hostId":"%s"}
                """.formatted(UUID.randomUUID()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.message").value(UPDATE_SUCCESS))
                .andExpect(jsonPath("$.data.condition").value("GOOD")).andExpect(jsonPath("$.data.note").value("general note"));
        assertEquals(1, recordCount(id));
        var historyBefore = jdbc.queryForList("select * from asset_condition_records where asset_id=?", id);
        clock.advance(Duration.ofSeconds(5));
        for (String state : List.of("DAMAGED", "DAMAGED", "REPAIRING", "RETIRED", "GOOD")) {
            write(post(BASE + "/" + id + "/condition-records"), cookie, """
                    {"condition":"%s","note":" inspection ","recordedByAccountId":"%s","recordedAt":"2000-01-01T00:00:00Z"}
                    """.formatted(state, UUID.randomUUID()))
                    .andExpect(status().isCreated()).andExpect(jsonPath("$.message").value(CONDITION_SUCCESS))
                    .andExpect(jsonPath("$.data.recordedByAccountId").value(owner.getId().toString()))
                    .andExpect(jsonPath("$.data.recordedAt").value(clock.instant().toString()))
                    .andExpect(jsonPath("$.data.condition").value(state)).andExpect(jsonPath("$.data.note").value("inspection"));
        }
        assertEquals(6, recordCount(id));
        assertEquals(historyBefore.getFirst(), jdbc.queryForMap("select * from asset_condition_records where id=?", historyBefore.getFirst().get("id")));
        mvc.perform(get(BASE + "/" + id).cookie(cookie)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.name").value("Bed updated")).andExpect(jsonPath("$.data.purchaseValue").value(200))
                .andExpect(jsonPath("$.data.note").value("general note")).andExpect(jsonPath("$.data.condition").value("GOOD"));
        for (String notePart : List.of("", ",\"note\":null", ",\"note\":\"  \"")) {
            write(put(BASE + "/" + id), cookie, "{\"name\":\"Bed\",\"purchaseValue\":200" + notePart + "}")
                    .andExpect(status().isOk()).andExpect(jsonPath("$.data.note").value(org.hamcrest.Matchers.nullValue()));
        }
        assertEquals(6, recordCount(id));
    }

    @ParameterizedTest
    @ValueSource(strings = {"null", "-1", "0.1", "10000000000000000000", "1e1000000", "\"100\"", "true", "[]"})
    void invalidValuesNeverWritePartialAssets(String value) throws Exception {
        Cookie cookie = login(account(AccountRole.HOST, "owner"));
        write(post(BASE), cookie, "{\"name\":\"Bed\",\"purchaseValue\":" + value + "}")
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.message").value(VALUE_INVALID))
                .andExpect(jsonPath("$.fieldErrors.purchaseValue").value(VALUE_INVALID));
        assertEquals(0, jdbc.queryForObject("select count(*) from assets", Integer.class));
        assertEquals(0, jdbc.queryForObject("select count(*) from asset_condition_records", Integer.class));
    }

    @Test void validationCoversBoundariesRequiredFieldsAndMalformedPayloads() throws Exception {
        Cookie cookie = login(account(AccountRole.HOST, "owner"));
        write(post(BASE), cookie, "{}").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(INVALID_DATA)).andExpect(jsonPath("$.fieldErrors.name").value(NAME_REQUIRED))
                .andExpect(jsonPath("$.fieldErrors.purchaseValue").value(VALUE_INVALID));
        write(post(BASE), cookie, "{\"name\":\"  \",\"purchaseValue\":1}")
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.message").value(NAME_REQUIRED));
        write(post(BASE), cookie, json.writeValueAsString(Map.of("name", "x".repeat(256), "purchaseValue", 1)))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors.name").value(NAME_TOO_LONG));
        UUID id = id(write(post(BASE), cookie, "{\"name\":\"" + "x".repeat(255) + "\",\"purchaseValue\":9999999999999999999}")
                .andExpect(status().isCreated()).andReturn());
        for (MockHttpServletRequestBuilder route : List.of(put(BASE + "/" + id), post(BASE + "/" + id + "/condition-records"))) {
            write(route, cookie, json.writeValueAsString(Map.of("name", "Bed", "purchaseValue", 1, "condition", "GOOD", "note", "x".repeat(2001))))
                    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors.note").value(NOTE_TOO_LONG));
        }
        write(put(BASE + "/" + id), cookie, json.writeValueAsString(Map.of("name", "Bed", "purchaseValue", 1, "note", "x".repeat(2000))))
                .andExpect(status().isOk());
        write(post(BASE), cookie, "{\"name\":\"private-note").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(INVALID_DATA));
        mvc.perform(get(BASE + "/bad-uuid").cookie(cookie)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(INVALID_DATA));
        for (String[] pair : List.of(new String[]{"page", "-1"}, new String[]{"page", "abc"},
                new String[]{"size", "0"}, new String[]{"size", "101"}, new String[]{"size", "1.5"}, new String[]{"q", "x".repeat(201)})) {
            mvc.perform(get(BASE).cookie(cookie).param(pair[0], pair[1])).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.fieldErrors['" + pair[0] + "']").exists());
        }
        mvc.perform(get(BASE).cookie(cookie).param("size", "100").param("q", "x".repeat(200)))
                .andExpect(status().isOk());
    }

    @ParameterizedTest @ValueSource(strings = {"{}", "{\"condition\":null}", "{\"condition\":\"unknown\"}", "{\"condition\":0}", "{\"condition\":true}"})
    void invalidConditionsPreserveBothCurrentStateAndHistory(String payload) throws Exception {
        Cookie cookie = login(account(AccountRole.HOST, "owner"));
        UUID id = create(cookie, "Bed", 10);
        var before = jdbc.queryForMap("select * from assets where id=?", id);
        write(post(BASE + "/" + id + "/condition-records"), cookie, payload)
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.message").value(CONDITION_INVALID))
                .andExpect(jsonPath("$.fieldErrors.condition").value(CONDITION_INVALID));
        assertEquals(before, jdbc.queryForMap("select * from assets where id=?", id));
        assertEquals(1, recordCount(id));
    }

    @Test void missingAndForeignAssetsHaveIdenticalErrorsForAllObjectEndpoints() throws Exception {
        Cookie owner = login(account(AccountRole.HOST, "owner"));
        Cookie other = login(account(AccountRole.HOST, "other"));
        UUID foreign = create(other, "Private asset", 100);
        for (UUID id : List.of(foreign, UUID.randomUUID())) {
            mvc.perform(get(BASE + "/" + id).cookie(owner)).andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.message").value(NOT_FOUND)).andExpect(jsonPath("$.fieldErrors").isEmpty());
            write(put(BASE + "/" + id), owner, "{\"name\":\"probe\",\"purchaseValue\":1}")
                    .andExpect(status().isNotFound()).andExpect(jsonPath("$.message").value(NOT_FOUND));
            write(post(BASE + "/" + id + "/condition-records"), owner, "{\"condition\":\"DAMAGED\"}")
                    .andExpect(status().isNotFound()).andExpect(jsonPath("$.message").value(NOT_FOUND));
        }
        assertEquals("Private asset", jdbc.queryForObject("select name from assets where id=?", String.class, foreign));
        assertEquals(1, recordCount(foreign));
    }

    @ParameterizedTest @EnumSource(value = AccountRole.class, names = {"ADMIN", "CUSTOMER"})
    void otherRolesCannotUseAnyEndpointOrProbeMalformedIds(AccountRole role) throws Exception {
        Account owner = account(AccountRole.HOST, "owner");
        Account actor = account(role, "actor");
        if (role == AccountRole.CUSTOMER)
            jdbc.update("insert into customers(id, full_name, host_id, account_id) values(?,?,?,?)", UUID.randomUUID(),
                    "Tenant", hosts.findByAccountId(owner.getId()).orElseThrow().getId(), actor.getId());
        Cookie cookie = login(actor);
        for (MockHttpServletRequestBuilder route : List.of(get(BASE), get(BASE + "/bad-uuid"), post(BASE),
                put(BASE + "/bad-uuid"), post(BASE + "/bad-uuid/condition-records"))) {
            write(route, cookie, "{}").andExpect(status().isForbidden()).andExpect(jsonPath("$.message").value(FORBIDDEN))
                    .andExpect(header().string("Cache-Control", "no-store"));
        }
    }

    @Test void invalidExpiredRevokedAndLockedSessionsCannotAccessAssets() throws Exception {
        list(null).andExpect(status().isUnauthorized()).andExpect(jsonPath("$.message").value(SESSION_INVALID));
        list(new Cookie("crm_access", "invalid-jwt")).andExpect(status().isUnauthorized());
        Account owner = account(AccountRole.HOST, "owner");
        Cookie cookie = login(owner);
        jdbc.update("update auth_sessions set revoked_at=? where account_id=?", java.sql.Timestamp.from(clock.instant()), owner.getId());
        list(cookie).andExpect(status().isUnauthorized()).andExpect(jsonPath("$.message").value(SESSION_INVALID));
        Cookie active = login(owner);
        jdbc.update("update accounts set status='LOCKED' where id=?", owner.getId());
        list(active).andExpect(status().isUnauthorized());
        jdbc.update("update accounts set status='ACTIVE' where id=?", owner.getId());
        clock.advance(Duration.ofMinutes(16));
        list(active).andExpect(status().isUnauthorized());
        for (MockHttpServletRequestBuilder route : List.of(post(BASE), put(BASE + "/" + UUID.randomUUID()),
                post(BASE + "/" + UUID.randomUUID() + "/condition-records"))) {
            mvc.perform(CsrfTestClient.protect(mvc, route).contentType(MediaType.APPLICATION_JSON).content("{}"))
                    .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.message").value(SESSION_INVALID));
        }
    }

    @Test void validSessionWithoutAHostProfileHasNoManagementScope() throws Exception {
        Account owner = account(AccountRole.HOST, "owner");
        Cookie cookie = login(owner);
        jdbc.update("delete from hosts where account_id=?", owner.getId());
        list(cookie).andExpect(status().isForbidden()).andExpect(jsonPath("$.message").value(FORBIDDEN));
    }

    @Test void writeEndpointsRequireRealCookieCsrfAndAllResponsesAreNoStore() throws Exception {
        Cookie cookie = login(account(AccountRole.HOST, "owner"));
        UUID id = create(cookie, "Bed", 1);
        for (MockHttpServletRequestBuilder route : List.of(post(BASE), put(BASE + "/" + id), post(BASE + "/" + id + "/condition-records"))) {
            mvc.perform(route.cookie(cookie).contentType(MediaType.APPLICATION_JSON).content("{}"))
                    .andExpect(status().isForbidden()).andExpect(jsonPath("$.message").value(
                            vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AuthMessages.CSRF_INVALID))
                    .andExpect(header().string("Cache-Control", "no-store"));
        }
        mvc.perform(post(BASE).cookie(cookie, new Cookie("crm_csrf", "a")).header("X-CSRF-TOKEN", "b")
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isForbidden()).andExpect(header().string("Cache-Control", "no-store"));
        write(post(BASE), cookie, "{}").andExpect(status().isBadRequest()).andExpect(header().string("Cache-Control", "no-store"));
        mvc.perform(get(BASE + "/" + UUID.randomUUID()).cookie(cookie))
                .andExpect(status().isNotFound()).andExpect(header().string("Cache-Control", "no-store"));
        list(null).andExpect(status().isUnauthorized()).andExpect(header().string("Cache-Control", "no-store"));
        list(cookie).andExpect(status().isOk()).andExpect(header().string("Cache-Control", "no-store"));
    }

    Account account(AccountRole role, String login) {
        Account account = accounts.saveAndFlush(new Account(login, passwordHash, role));
        if (role == AccountRole.HOST) {
            hostNumber++;
            hosts.saveAndFlush(new Host(account, new BrandInfo("Business " + hostNumber, null,
                    "+8490000" + String.format("%05d", hostNumber), "asset" + hostNumber + "@example.test", null)));
        }
        return account;
    }

    Cookie login(Account account) throws Exception {
        var result = write(post("/api/v1/auth/login"), null,
                json.writeValueAsString(Map.of("loginName", account.getLoginName(), "password", PASSWORD)))
                .andExpect(status().isOk()).andReturn();
        return AuthApiTest.cookie(result, "crm_access");
    }

    ResultActions write(MockHttpServletRequestBuilder route, Cookie cookie, String payload) throws Exception {
        var request = CsrfTestClient.protect(mvc, route).contentType(MediaType.APPLICATION_JSON).content(payload);
        return mvc.perform(cookie == null ? request : request.cookie(cookie));
    }

    ResultActions list(Cookie cookie) throws Exception {
        return mvc.perform(cookie == null ? get(BASE) : get(BASE).cookie(cookie));
    }

    UUID create(Cookie cookie, String name, long value) throws Exception {
        return id(write(post(BASE), cookie, json.writeValueAsString(Map.of("name", name, "purchaseValue", value)))
                .andExpect(status().isCreated()).andExpect(header().string("Cache-Control", "no-store")).andReturn());
    }

    UUID id(MvcResult result) throws Exception { return UUID.fromString(data(result).get("assetId").asText()); }
    JsonNode data(MvcResult result) throws Exception { return json.readTree(result.getResponse().getContentAsString()).get("data"); }
    int recordCount(UUID id) { return jdbc.queryForObject("select count(*) from asset_condition_records where asset_id=?", Integer.class, id); }
}
