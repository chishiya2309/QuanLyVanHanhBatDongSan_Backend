package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.auth;

import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.*;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AccountRole;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.CatalogFailure;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.*;
import java.time.*;
import java.math.BigDecimal;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.CatalogMessages.*;
import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.CatalogRoutes.BASE;

@SpringBootTest(properties = "uc19.api-tests=true")
@AutoConfigureMockMvc
@Import(AuthTestConfiguration.class)
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class ServiceCatalogApiTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate jdbc;
    @Autowired AccountRepository accounts;
    @Autowired HostRepository hosts;
    @Autowired PasswordEncoder encoder;
    @Autowired MutableClock clock;
    @Autowired HostAccountCreator creator;
    @Autowired CatalogProvisioningService provisioning;
    @Autowired ServiceCatalogService catalog;
    @Autowired PlatformTransactionManager transactions;
    @MockitoBean ProfileImageStorageService images;
    String hash;
    int hostNumber;
    static final String PASSWORD = "catalog-password-123";

    @BeforeAll void password() { hash = encoder.encode(PASSWORD); }
    @BeforeEach void clean() {
        MeterTestCleanup.clear(jdbc);
        clock.reset();
        hostNumber = 0;
        for (var table : List.of("service_price_revisions", "room_service_configs", "building_service_configs", "catalog_services", "asset_condition_records", "asset_placements", "assets",
                "room_state_records", "rooms", "floors", "property_activity_records", "buildings", "areas",
                "password_reset_tokens", "admin_profiles", "refresh_token_history", "auth_sessions", "external_identities",
                "pending_external_logins", "vehicles", "customers", "hosts", "accounts")) jdbc.update("delete from " + table);
    }
    @AfterEach void clearIdentity() { SecurityContextHolder.clearContext(); }

    @Test void provisionedCatalogHasTwoUnpricedDefinitionsAndReadsNeverWrite() throws Exception {
        Account owner = host("owner");
        Cookie cookie = login(owner);
        long total = jdbc.queryForObject("select count(*) from catalog_services", Long.class);
        var data = data(mvc.perform(get(BASE).cookie(cookie)).andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store")).andReturn());
        assertEquals(2, data.size());
        assertEquals(Set.of("ELECTRICITY", "WATER"), Set.of(data.get(0).get("systemCode").asText(), data.get(1).get("systemCode").asText()));
        for (var item : data) {
            assertFalse(item.get("active").asBoolean());
            assertEquals("UNCONFIGURED", item.get("pricingStatus").asText());
            assertTrue(item.get("defaultPrice").isNull());
            assertTrue(item.get("currentPriceRevisionId").isNull());
            assertTrue(item.get("effectiveFrom").isNull());
            detail(cookie, UUID.fromString(item.get("id").asText())).andExpect(status().isOk());
        }
        assertEquals(total, jdbc.queryForObject("select count(*) from catalog_services", Long.class));
        assertEquals(0, jdbc.queryForObject("select count(*) from service_price_revisions", Integer.class));
        new TransactionTemplate(transactions).executeWithoutResult(s -> provisioning.provisionDefaults(hosts.findByAccountId(owner.getId()).orElseThrow()));
        assertEquals(total, jdbc.queryForObject("select count(*) from catalog_services", Long.class));
    }

    @Test void firstExplicitPriceIncludingZeroInitializesAndActivatesOnce() throws Exception {
        Account owner = host("owner");
        Cookie cookie = login(owner);
        UUID id = defaultId(owner);
        change(cookie, id, true, 0).andExpect(status().isConflict()).andExpect(jsonPath("$.message").value(PRICE_REQUIRED));
        update(cookie, id, "Điện", "kWh", 0, 0).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.active").value(true)).andExpect(jsonPath("$.data.pricingStatus").value("CONFIGURED"))
                .andExpect(jsonPath("$.data.defaultPrice").value(0)).andExpect(jsonPath("$.data.version").value(1));
        assertEquals(1, revisionCount(id));
        update(cookie, id, "Điện", "kWh", 100, 0).andExpect(status().isConflict()).andExpect(jsonPath("$.message").value(STALE));
        assertEquals(1, revisionCount(id));
        new TransactionTemplate(transactions).executeWithoutResult(s -> provisioning.provisionDefaults(hosts.findByAccountId(owner.getId()).orElseThrow()));
        detail(cookie, id).andExpect(status().isOk()).andExpect(jsonPath("$.data.version").value(1))
                .andExpect(jsonPath("$.data.defaultPrice").value(0));
    }

    @ParameterizedTest @ValueSource(strings = {"METERED", "FIXED", "QUANTITY", "CUSTOM"})
    void createAcceptsEveryMethodAndReturnsLocation(String method) throws Exception {
        Cookie cookie = login(host("owner"));
        var result = write(post(BASE), cookie, """
                {"name":"  Dịch vụ  ","unit":"  lần  ","method":"%s","defaultPrice":0}
                """.formatted(method)).andExpect(status().isCreated()).andExpect(jsonPath("$.data.name").value("Dịch vụ"))
                .andExpect(jsonPath("$.data.unit").value("lần")).andExpect(jsonPath("$.data.method").value(method))
                .andExpect(jsonPath("$.data.active").value(true)).andExpect(jsonPath("$.data.version").value(0))
                .andExpect(header().string("Cache-Control", "no-store")).andReturn();
        UUID id = id(result);
        assertTrue(result.getResponse().getHeader("Location").endsWith(BASE + "/" + id));
        assertEquals(1, revisionCount(id));
    }

    @Test void metadataAndEquivalentPriceNeverCreateRevisionAndNoopKeepsVersion() throws Exception {
        Cookie cookie = login(host("owner"));
        UUID id = create(cookie, 1000);
        update(cookie, id, "Tên mới", "tháng", 1000, 0).andExpect(status().isOk()).andExpect(jsonPath("$.data.version").value(1));
        write(put(BASE + "/" + id), cookie, """
                {"name":"Tên mới","unit":"tháng","defaultPrice":1000.0,"version":1}
                """).andExpect(status().isOk()).andExpect(jsonPath("$.data.version").value(1));
        assertEquals(1, revisionCount(id));
    }

    @Test void priceAndStatusPreserveHistoryAndReturnLatestVersion() throws Exception {
        Account owner = host("owner");
        Cookie cookie = login(owner);
        UUID id = create(cookie, 1000);
        Instant initial = clock.instant();
        UUID first = jdbc.queryForObject("select id from service_price_revisions where service_id=?", UUID.class, id);
        clock.advance(Duration.ofDays(10));
        cookie = login(owner);
        update(cookie, id, "Internet", "tháng", 2000, 0).andExpect(status().isOk()).andExpect(jsonPath("$.data.version").value(1));
        Instant changed = clock.instant();
        change(cookie, id, false, 1).andExpect(status().isOk()).andExpect(jsonPath("$.data.version").value(2));
        change(cookie, id, false, 2).andExpect(status().isConflict()).andExpect(jsonPath("$.fieldErrors.active").value("false"));
        clock.advance(Duration.ofSeconds(1));
        update(cookie, id, "Internet", "tháng", 3000, 2).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.active").value(false)).andExpect(jsonPath("$.data.version").value(3));
        change(cookie, id, true, 3).andExpect(status().isOk()).andExpect(jsonPath("$.data.version").value(4));
        assertEquals(3, revisionCount(id));
        assertEquals(new BigDecimal("1000"), jdbc.queryForObject("select unit_price from service_price_revisions where id=?", BigDecimal.class, first));
        identify(owner);
        assertEquals(new BigDecimal("1000"), catalog.resolveRateAt(id, initial).unitPrice().amount());
        assertEquals(new BigDecimal("1000"), catalog.resolveRateAt(id, changed.minusNanos(1000)).unitPrice().amount());
        assertEquals(new BigDecimal("2000"), catalog.resolveRateAt(id, changed).unitPrice().amount());
        assertEquals(new BigDecimal("3000"), catalog.resolveRateAt(id, clock.instant()).unitPrice().amount());
        // The original cycle start keeps its original rate even after a later price and status change.
        assertEquals(first, catalog.resolveRateAt(id, initial).priceRevisionId());
    }

    @Test void sameMicrosecondAndBackwardsClockCannotCorruptHistory() throws Exception {
        Account owner = host("owner");
        Cookie cookie = login(owner);
        UUID id = create(cookie, 1);
        update(cookie, id, "Internet", "tháng", 2, 0).andExpect(status().isConflict());
        clock.advance(Duration.ofSeconds(-1));
        identify(owner);
        assertEquals(409, assertThrows(CatalogFailure.class, () -> catalog.update(id,
                new vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.UpdateCatalogServiceRequest("New", "u", BigDecimal.ONE, 0L))).getStatus().value());
        assertEquals(409, assertThrows(CatalogFailure.class, () -> catalog.changeStatus(id,
                new vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.ChangeCatalogServiceStatusRequest(false, 0L))).getStatus().value());
        assertEquals(1, revisionCount(id));
        assertEquals(500, assertThrows(CatalogFailure.class, () -> catalog.get(id)).getStatus().value());
    }

    @ParameterizedTest @ValueSource(strings = {"{}", "{\"name\":\"n\",\"unit\":\"u\",\"method\":\"FIXED\"}",
            "{\"name\":3,\"unit\":\"u\",\"method\":\"FIXED\",\"defaultPrice\":1}",
            "{\"name\":\"n\",\"unit\":\"u\",\"method\":1,\"defaultPrice\":1}",
            "{\"name\":\"n\",\"unit\":\"u\",\"method\":\"OTHER\",\"defaultPrice\":1}",
            "{\"name\":\"n\",\"unit\":\"u\",\"method\":\"FIXED\",\"defaultPrice\":\"1\"}",
            "{\"name\":\"n\",\"unit\":\"u\",\"method\":\"FIXED\",\"defaultPrice\":-1}",
            "{\"name\":\"n\",\"unit\":\"u\",\"method\":\"FIXED\",\"defaultPrice\":0.1}",
            "{\"name\":\"n\",\"unit\":\"u\",\"method\":\"FIXED\",\"defaultPrice\":10000000000000000000}",
            "{\"name\":\"n\",\"unit\":\"u\",\"method\":\"FIXED\",\"defaultPrice\":1,\"hostId\":\"fake\"}"})
    void invalidCreateNeverLeavesPartialData(String body) throws Exception {
        Cookie cookie = login(host("owner"));
        write(post(BASE), cookie, body).andExpect(status().isBadRequest()).andExpect(jsonPath("$.message").value(INVALID_DATA));
        assertEquals(2, jdbc.queryForObject("select count(*) from catalog_services", Integer.class));
        assertEquals(0, jdbc.queryForObject("select count(*) from service_price_revisions", Integer.class));
    }

    @ParameterizedTest @ValueSource(strings = {"{\"name\":\"n\",\"unit\":\"u\",\"version\":0}",
            "{\"name\":\"n\",\"unit\":\"u\",\"defaultPrice\":1}",
            "{\"name\":\"n\",\"unit\":\"u\",\"defaultPrice\":1,\"version\":0.0}",
            "{\"name\":\"n\",\"unit\":\"u\",\"defaultPrice\":1,\"version\":-1}",
            "{\"name\":\"n\",\"unit\":\"u\",\"defaultPrice\":1,\"version\":0,\"method\":\"METERED\"}"})
    void invalidUpdateNeverChangesData(String body) throws Exception {
        Cookie cookie = login(host("owner"));
        UUID id = create(cookie, 1);
        write(put(BASE + "/" + id), cookie, body).andExpect(status().isBadRequest());
        assertEquals(1, revisionCount(id));
        detail(cookie, id).andExpect(status().isOk()).andExpect(jsonPath("$.data.version").value(0));
    }

    @ParameterizedTest @ValueSource(strings = {"{\"version\":0}", "{\"active\":\"false\",\"version\":0}",
            "{\"active\":0,\"version\":0}", "{\"active\":false}", "{\"active\":false,\"version\":\"0\"}"})
    void statusUsesStrictTypes(String body) throws Exception {
        Cookie cookie = login(host("owner"));
        write(patch(BASE + "/" + create(cookie, 1) + "/status"), cookie, body).andExpect(status().isBadRequest());
    }

    @Test void textLengthsAndMalformedRequestsHaveFieldErrors() throws Exception {
        Cookie cookie = login(host("owner"));
        for (var field : List.of("name", "unit")) {
            var payload = new HashMap<String, Object>(Map.of("name", "n", "unit", "u", "method", "FIXED", "defaultPrice", 1));
            payload.put(field, "x".repeat(field.equals("name") ? 256 : 51));
            write(post(BASE), cookie, json.writeValueAsString(payload)).andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors." + field).exists());
        }
        detail(cookie, UUID.randomUUID()).andExpect(status().isNotFound());
        mvc.perform(get(BASE + "/not-a-uuid").cookie(cookie)).andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors.serviceId").exists());
        write(post(BASE), cookie, "{").andExpect(status().isBadRequest());
    }

    @Test void missingHistoryIsAnErrorAndNeverRegeneratesPrices() throws Exception {
        Cookie cookie = login(host("owner"));
        UUID id = create(cookie, 1);
        jdbc.update("delete from service_price_revisions where service_id=?", id);
        detail(cookie, id).andExpect(status().isInternalServerError()).andExpect(jsonPath("$.message").value(DETAIL_FAILURE));
        mvc.perform(get(BASE).cookie(cookie)).andExpect(status().isInternalServerError()).andExpect(jsonPath("$.message").value(LIST_FAILURE));
        update(cookie, id, "Internet", "tháng", 2, 0).andExpect(status().isConflict());
        assertEquals(0, revisionCount(id));
    }

    @Test void missingFirstRevisionIsDetectedEvenWhenCurrentRevisionExists() throws Exception {
        var owner = host("owner");
        Cookie cookie = login(owner);
        // Use a provisioned service: its first price legitimately starts after service creation.
        UUID id = defaultId(owner);
        clock.advance(Duration.ofSeconds(1));
        update(cookie, id, "Điện", "kWh", 1000, 0).andExpect(status().isOk());
        clock.advance(Duration.ofSeconds(1));
        update(cookie, id, "Điện", "kWh", 2000, 1).andExpect(status().isOk());
        jdbc.update("delete from service_price_revisions where service_id=? and effective_to is not null", id);
        detail(cookie, id).andExpect(status().isInternalServerError());
        update(cookie, id, "Điện", "kWh", 2000, 2).andExpect(status().isConflict());
        assertEquals(1, revisionCount(id));
    }

    @Test void crossHostAndMissingIdsHaveIdenticalErrorsAcrossOperations() throws Exception {
        Cookie owner = login(host("owner"));
        UUID foreign = create(login(host("other")), 1);
        for (var id : List.of(foreign, UUID.randomUUID())) {
            detail(owner, id).andExpect(status().isNotFound()).andExpect(jsonPath("$.message").value(NOT_FOUND));
            update(owner, id, "probe", "u", 1, 0).andExpect(status().isNotFound()).andExpect(jsonPath("$.message").value(NOT_FOUND));
            change(owner, id, false, 0).andExpect(status().isNotFound()).andExpect(jsonPath("$.message").value(NOT_FOUND));
        }
    }

    @ParameterizedTest @EnumSource(value = AccountRole.class, names = {"ADMIN", "CUSTOMER"})
    void otherRolesCannotUseApiOrService(AccountRole role) throws Exception {
        Account owner = host("owner");
        Account actor = accounts.saveAndFlush(new Account("actor", hash, role));
        if (role == AccountRole.CUSTOMER) jdbc.update("insert into customers(id,full_name,host_id,account_id) values(?,?,?,?)",
                UUID.randomUUID(), "Tenant", hosts.findByAccountId(owner.getId()).orElseThrow().getId(), actor.getId());
        Cookie cookie = login(actor);
        for (var route : List.of(get(BASE), get(BASE + "/bad"), post(BASE), put(BASE + "/bad"), patch(BASE + "/bad/status")))
            write(route, cookie, "{}").andExpect(status().isForbidden()).andExpect(jsonPath("$.message").value(FORBIDDEN))
                    .andExpect(header().string("Cache-Control", "no-store"));
        SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                new SessionIdentity(UUID.randomUUID(), new Principal(actor.getId(), role, null, null), actor.getLoginName()), null, List.of()));
        assertEquals(403, assertThrows(CatalogFailure.class, () -> catalog.list()).getStatus().value());
    }

    @Test void invalidSessionsAndCsrfAreEnforced() throws Exception {
        mvc.perform(get(BASE)).andExpect(status().isUnauthorized()).andExpect(jsonPath("$.message").value(SESSION_INVALID));
        assertEquals(401, assertThrows(CatalogFailure.class, () -> catalog.list()).getStatus().value());
        Account owner = host("owner");
        Cookie cookie = login(owner);
        UUID id = create(cookie, 1);
        for (var route : List.of(post(BASE), put(BASE + "/" + id), patch(BASE + "/" + id + "/status"))) {
            mvc.perform(route.cookie(cookie).contentType(MediaType.APPLICATION_JSON).content("{}"))
                    .andExpect(status().isForbidden()).andExpect(header().string("Cache-Control", "no-store"));
        }
        write(post(BASE), null, "{}").andExpect(status().isUnauthorized()).andExpect(jsonPath("$.message").value(SESSION_INVALID));
        jdbc.update("update auth_sessions set revoked_at=? where account_id=?", java.sql.Timestamp.from(clock.instant()), owner.getId());
        detail(cookie, id).andExpect(status().isUnauthorized());
        cookie = login(owner);
        jdbc.update("update accounts set status='LOCKED' where id=?", owner.getId());
        detail(cookie, id).andExpect(status().isUnauthorized());
        jdbc.update("update accounts set status='ACTIVE' where id=?", owner.getId());
        clock.advance(Duration.ofMinutes(16));
        detail(cookie, id).andExpect(status().isUnauthorized());
    }

    Account host(String name) {
        int number = ++hostNumber;
        return new TransactionTemplate(transactions).execute(s -> creator.create(name + "@example.test", name,
                "+8490000" + String.format("%05d", number), hash));
    }
    Cookie login(Account actor) throws Exception {
        return AuthApiTest.cookie(write(post("/api/v1/auth/login"), null,
                json.writeValueAsString(Map.of("loginName", actor.getLoginName(), "password", PASSWORD)))
                .andExpect(status().isOk()).andReturn(), "crm_access");
    }
    void identify(Account owner) {
        var hostId = hosts.findByAccountId(owner.getId()).orElseThrow().getId();
        SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                new SessionIdentity(UUID.randomUUID(), new Principal(owner.getId(), AccountRole.HOST, hostId, null), owner.getLoginName()), null, List.of()));
    }
    ResultActions write(MockHttpServletRequestBuilder route, Cookie cookie, String body) throws Exception {
        var request = CsrfTestClient.protect(mvc, route).contentType(MediaType.APPLICATION_JSON).content(body);
        return mvc.perform(cookie == null ? request : request.cookie(cookie));
    }
    ResultActions detail(Cookie cookie, UUID id) throws Exception { return mvc.perform(get(BASE + "/" + id).cookie(cookie)); }
    ResultActions update(Cookie cookie, UUID id, String name, String unit, long price, long version) throws Exception {
        return write(put(BASE + "/" + id), cookie, json.writeValueAsString(Map.of("name", name, "unit", unit, "defaultPrice", price, "version", version)));
    }
    ResultActions change(Cookie cookie, UUID id, boolean active, long version) throws Exception {
        return write(patch(BASE + "/" + id + "/status"), cookie, json.writeValueAsString(Map.of("active", active, "version", version)));
    }
    UUID create(Cookie cookie, long price) throws Exception {
        return id(write(post(BASE), cookie, json.writeValueAsString(Map.of("name", "Internet", "unit", "tháng", "method", "FIXED", "defaultPrice", price)))
                .andExpect(status().isCreated()).andReturn());
    }
    UUID defaultId(Account owner) {
        return jdbc.queryForObject("select s.id from catalog_services s join hosts h on h.id=s.host_id where h.account_id=? and s.system_code='ELECTRICITY'", UUID.class, owner.getId());
    }
    int revisionCount(UUID id) { return jdbc.queryForObject("select count(*) from service_price_revisions where service_id=?", Integer.class, id); }
    JsonNode data(MvcResult r) throws Exception { return json.readTree(r.getResponse().getContentAsString()).get("data"); }
    UUID id(MvcResult r) throws Exception { return UUID.fromString(data(r).get("id").asText()); }
}
