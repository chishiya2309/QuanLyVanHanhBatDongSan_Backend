package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.auth;

import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AccountRole;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.RoomServiceRequests;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.CatalogFailure;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.Money;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.*;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.RoomServiceMessages.*;

class RoomServiceConfigurationApiTest extends ServiceCatalogApiTest {
    @Autowired RoomServiceConfigurationService roomServices;
    @Autowired ServicePolicyService policies;
    @Autowired ServiceTermsResolver resolver;
    @Autowired BuildingServiceConfigRepository buildingConfigs;
    @Autowired RoomServiceConfigRepository roomConfigs;
    @Autowired PriceRevisionRepository revisions;

    @Test void emptyReadsAreSuccessfulAndNeverCreateDefaults() throws Exception {
        var f = fixture(false);
        long before = revisionTotal();
        list(f).andExpect(status().isOk()).andExpect(jsonPath("$.message").value(EMPTY))
                .andExpect(jsonPath("$.data.services").isEmpty()).andExpect(jsonPath("$.data.roomId").value(f.room.toString()))
                .andExpect(header().string("Cache-Control", "no-store"));
        available(f).andExpect(status().isOk()).andExpect(jsonPath("$.data.services.length()").value(1));
        assertEquals(before, revisionTotal());
        assertEquals(0, roomConfigs.count());
        change(f.cookie, f.service, false, 0).andExpect(status().isOk());
        available(f).andExpect(status().isOk()).andExpect(jsonPath("$.message").value(NONE_AVAILABLE)).andExpect(jsonPath("$.data.services").isEmpty());
    }
    @Test void addPrivateInheritsCatalogAndNeverChangesOtherOwners() throws Exception {
        var f = fixture(false);
        var before = jdbc.queryForMap("select * from catalog_services where id=?", f.service);
        var added = add(f).andExpect(status().isCreated()).andExpect(jsonPath("$.data.serviceSource").value("ROOM_PRIVATE"))
                .andExpect(jsonPath("$.data.enabled").value(true)).andExpect(jsonPath("$.data.priceSource").value("CATALOG"))
                .andExpect(jsonPath("$.data.unitPrice").value(100)).andExpect(jsonPath("$.data.roomPrice").value(org.hamcrest.Matchers.nullValue()));
        assertNotNull(data(added.andReturn()).get("version").asText());
        assertEquals(before, jdbc.queryForMap("select * from catalog_services where id=?", f.service));
        assertEquals(0, buildingConfigs.count());
        var second = newRoom(f.cookie, f.building, "102");
        mvc.perform(get(base(second)).cookie(f.cookie)).andExpect(status().isOk()).andExpect(jsonPath("$.data.services").isEmpty());
    }
    @Test void privateStatusKeepsPriceAndHistoryAndNoopCreatesNothing() throws Exception {
        var f = fixture(false); add(f).andExpect(status().isCreated());
        clock.advance(Duration.ofSeconds(1));
        price(f, 0).andExpect(status().isOk()).andExpect(jsonPath("$.data.roomPrice").value(0));
        clock.advance(Duration.ofSeconds(1));
        setStatus(f, false).andExpect(status().isOk()).andExpect(jsonPath("$.data.unitPrice").value(0)).andExpect(jsonPath("$.data.enabled").value(false));
        long total = revisionTotal();
        setStatus(f, false).andExpect(status().isOk()).andExpect(jsonPath("$.message").value(SAME_STATUS));
        assertEquals(total, revisionTotal());
        list(f).andExpect(jsonPath("$.data.services.length()").value(1)).andExpect(jsonPath("$.data.services[0].unitPrice").value(0));
        available(f).andExpect(jsonPath("$.data.services").isEmpty());
        clock.advance(Duration.ofSeconds(1));
        setStatus(f, true).andExpect(status().isOk()).andExpect(jsonPath("$.data.roomPrice").value(0));
        assertEquals(1, roomConfigs.count());
        assertEquals(total + 1, revisionTotal());
    }
    @Test void disabledPrivateWithoutOverrideRetainsInheritedPriceAndCanBeRepriced() throws Exception {
        var f = fixture(false); add(f).andExpect(status().isCreated()); clock.advance(Duration.ofSeconds(1));
        setStatus(f, false).andExpect(status().isOk()).andExpect(jsonPath("$.data.unitPrice").value(100))
                .andExpect(jsonPath("$.data.roomPrice").value(org.hamcrest.Matchers.nullValue()));
        clock.advance(Duration.ofSeconds(1)); price(f, 200).andExpect(status().isOk()).andExpect(jsonPath("$.data.enabled").value(false));
        clock.advance(Duration.ofSeconds(1)); setStatus(f, true).andExpect(status().isOk()).andExpect(jsonPath("$.data.unitPrice").value(200));
    }
    @Test void inheritedOriginSurvivesOverrideAndCannotBeToggledOrAddedAgain() throws Exception {
        var f = fixture(true);
        list(f).andExpect(status().isOk()).andExpect(jsonPath("$.data.services[0].serviceSource").value("BUILDING_INHERITED"));
        clock.advance(Duration.ofSeconds(1));
        price(f, 50).andExpect(status().isOk()).andExpect(jsonPath("$.data.serviceSource").value("BUILDING_INHERITED"))
                .andExpect(jsonPath("$.data.priceSource").value("ROOM"));
        setStatus(f, false).andExpect(status().isConflict()).andExpect(jsonPath("$.message").value(PRIVATE_ONLY));
        write(post(base(f.room)), f.cookie, json.writeValueAsString(Map.of("serviceId", f.service, "version", version(f))))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.message").value(DUPLICATE));
        assertEquals(1, roomConfigs.count());
    }
    @Test void roomBuildingAndCatalogPricesAreIndependentAndZeroIsNotMissing() throws Exception {
        var f = fixture(false);
        attach(f, false); clock.advance(Duration.ofSeconds(1));
        buildingPrice(f, 75);
        add(f).andExpect(status().isCreated()).andExpect(jsonPath("$.data.priceSource").value("BUILDING"))
                .andExpect(jsonPath("$.data.unitPrice").value(75));
        clock.advance(Duration.ofSeconds(1));
        price(f, 0).andExpect(status().isOk()).andExpect(jsonPath("$.data.priceSource").value("ROOM"))
                .andExpect(jsonPath("$.data.buildingPrice").value(75)).andExpect(jsonPath("$.data.catalogPrice").value(100));
        assertEquals(new BigDecimal("75"), jdbc.queryForObject("select unit_price from service_price_revisions where building_service_config_id is not null and effective_to is null", BigDecimal.class));
        assertEquals(new BigDecimal("100"), jdbc.queryForObject("select unit_price from service_price_revisions where service_id=? and effective_to is null", BigDecimal.class, f.service));
    }
    @Test void equalPriceDoesNotAddHistoryAndOlderBasisIsPreserved() throws Exception {
        var f = fixture(false); add(f).andExpect(status().isCreated());
        Instant basis = clock.instant(); clock.advance(Duration.ofMinutes(1));
        price(f, 200).andExpect(status().isOk());
        long total = revisionTotal();
        price(f, 200).andExpect(status().isOk()); assertEquals(total, revisionTotal());
        identify(f.actor);
        var config = configId(f);
        assertEquals(new Money(BigDecimal.valueOf(100)), resolver.resolveAt(config, basis).unitPrice());
        assertEquals(new Money(BigDecimal.valueOf(200)), resolver.resolveAt(config, clock.instant()).unitPrice());
    }
    @ParameterizedTest @ValueSource(strings = {"null", "-1", "0.1", "1.000000000000000000000000001", "\"100\"", "true", "[]", "10000000000000000000"})
    void invalidPriceReturnsFieldErrorWithoutChangingData(String raw) throws Exception {
        var f = fixture(false); add(f).andExpect(status().isCreated());
        var before = jdbc.queryForList("select * from service_price_revisions");
        write(put(base(f.room) + "/" + f.service + "/price"), f.cookie, "{\"version\":\"" + version(f) + "\",\"unitPrice\":" + raw + "}")
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors.unitPrice").value(PRICE_INVALID));
        assertEquals(before, jdbc.queryForList("select * from service_price_revisions"));
    }
    @Test void missingPriceServiceVersionAndUnknownFieldsAreRejected() throws Exception {
        var f = fixture(false);
        write(post(base(f.room)), f.cookie, "{\"version\":\"" + candidateVersion(f) + "\"}").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.serviceId").value(SERVICE_REQUIRED));
        add(f).andExpect(status().isCreated());
        write(put(base(f.room) + "/" + f.service + "/price"), f.cookie, "{\"version\":\"" + version(f) + "\"}")
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors.unitPrice").value(PRICE_INVALID));
        for (String raw : List.of("{}", "null", "{\"unitPrice\":0}", "{\"version\":0,\"unitPrice\":0}",
                "{\"version\":\"bad\",\"unitPrice\":0}", "{\"hostId\":null}", "{\"unitPrice\":0,\"unitPrice\":1}"))
            write(put(base(f.room) + "/" + f.service + "/price"), f.cookie, raw).andExpect(status().isBadRequest());
        write(patch(base(f.room) + "/" + f.service + "/status"), f.cookie, "{\"enabled\":\"false\",\"version\":\"" + version(f) + "\"}")
                .andExpect(status().isBadRequest());
        assertEquals(1, roomConfigs.count());
    }
    @Test void staleRoomAndCatalogAndBuildingVersionsAreRejected() throws Exception {
        var f = fixture(false); add(f).andExpect(status().isCreated());
        String stale = version(f); clock.advance(Duration.ofSeconds(1)); price(f, 200).andExpect(status().isOk());
        write(patch(base(f.room) + "/" + f.service + "/status"), f.cookie, json.writeValueAsString(Map.of("enabled", false, "version", stale)))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.message").value(STALE));
        stale = version(f); clock.advance(Duration.ofSeconds(1));
        update(f.cookie, f.service, "Edited", "u", 300, 0).andExpect(status().isOk());
        stalePrice(f, stale);
        stale = version(f); attach(f, false); stalePrice(f, stale);
        stale = version(f); clock.advance(Duration.ofSeconds(1)); buildingPrice(f, 60); stalePrice(f, stale);
        list(f).andExpect(jsonPath("$.data.services[0].unitPrice").value(200));
    }
    @Test void addingRechecksEligibilityAndSelectedServiceVersion() throws Exception {
        var f = fixture(false); String old = candidateVersion(f);
        change(f.cookie, f.service, false, 0).andExpect(status().isOk());
        addWith(f, old).andExpect(status().isConflict()).andExpect(jsonPath("$.message").value(INELIGIBLE));
        change(f.cookie, f.service, true, 1).andExpect(status().isOk());
        addWith(f, old).andExpect(status().isConflict()).andExpect(jsonPath("$.message").value(STALE));
        add(f).andExpect(status().isCreated()); clock.advance(Duration.ofSeconds(1)); setStatus(f, false).andExpect(status().isOk());
        addWith(f, old).andExpect(status().isConflict()).andExpect(jsonPath("$.message").value(DUPLICATE));
    }
    @ParameterizedTest @ValueSource(strings = {"catalog", "building", "room"})
    void missingHistoryIsNeverReplacedByCurrentPriceOrZero(String owner) throws Exception {
        var f = fixture(true);
        String version = version(f);
        String column = owner.equals("catalog") ? "service_id" : owner.equals("building") ? "building_service_config_id" : "room_service_config_id";
        jdbc.update("delete from service_price_revisions where " + column + " is not null");
        list(f).andExpect(status().isConflict()).andExpect(jsonPath("$.message").value(HISTORY));
        write(put(base(f.room) + "/" + f.service + "/price"), f.cookie, json.writeValueAsString(Map.of("unitPrice", 0, "version", version)))
                .andExpect(status().isConflict());
    }
    @Test void scopeSessionAndCsrfAreCheckedOnEveryOperation() throws Exception {
        var f = fixture(false); add(f).andExpect(status().isCreated());
        var stranger = login(host("stranger"));
        for (UUID id : List.of(f.room, UUID.randomUUID())) {
            mvc.perform(get(base(id)).cookie(stranger)).andExpect(status().isNotFound()).andExpect(jsonPath("$.message").value(NOT_FOUND));
            write(post(base(id)), stranger, json.writeValueAsString(Map.of("serviceId", f.service, "version", version(f)))).andExpect(status().isNotFound());
        }
        mvc.perform(get(base(f.room))).andExpect(status().isUnauthorized()).andExpect(header().string("Cache-Control", "no-store"));
        mvc.perform(put(base(f.room) + "/" + f.service + "/price").cookie(f.cookie).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isForbidden());
        jdbc.update("update auth_sessions set revoked_at=? where account_id=?", Timestamp.from(clock.instant()), f.actor.getId());
        list(f).andExpect(status().isUnauthorized());
        priceWith(f, "a".repeat(64), 0).andExpect(status().isUnauthorized());
    }
    @ParameterizedTest @EnumSource(value = AccountRole.class, names = {"ADMIN", "CUSTOMER"})
    void otherRolesAreRejectedBeforeObjectLookup(AccountRole role) throws Exception {
        var f = fixture(false);
        var actor = accounts.saveAndFlush(new Account("actor", hash, role));
        if (role == AccountRole.CUSTOMER) jdbc.update("insert into customers(id,full_name,host_id,account_id) values(?,?,?,?)", UUID.randomUUID(), "Tenant", hosts.findByAccountId(f.actor.getId()).orElseThrow().getId(), actor.getId());
        var cookie = login(actor);
        for (var route : List.of(get(base(f.room)), get(base(f.room) + "/available"), post(base(f.room)),
                patch(base(f.room) + "/bad/status"), put(base(f.room) + "/bad/price")))
            write(route, cookie, "{}").andExpect(status().isForbidden()).andExpect(header().string("Cache-Control", "no-store"));
    }
    @Test void serviceLayerEnforcesHostAndInvalidInputToo() throws Exception {
        assertEquals(401, assertThrows(CatalogFailure.class, () -> roomServices.get(UUID.randomUUID())).getStatus().value());
        var f = fixture(false); identify(f.actor);
        assertEquals(400, assertThrows(CatalogFailure.class, () -> roomServices.add(f.room, new RoomServiceRequests.Add(null, "a".repeat(64)))).getStatus().value());
    }
    @Test void swaggerExposesAllEndpointsAndCombinedSecurity() throws Exception {
        var schema = json.readTree(mvc.perform(get("/v3/api-docs")).andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        var paths = schema.get("paths");
        var route = paths.get("/api/v1/rooms/{roomId}/services");
        assertNotNull(route.get("get")); assertNotNull(route.get("post"));
        assertEquals(1, route.get("post").get("security").size());
        assertNotNull(route.get("post").get("security").get(0).get("accessCookie"));
        assertNotNull(route.get("post").get("security").get(0).get("csrfHeader"));
        assertNotNull(paths.get("/api/v1/rooms/{roomId}/services/available"));
        assertNotNull(paths.get("/api/v1/rooms/{roomId}/services/{serviceId}/status").get("patch"));
        assertNotNull(paths.get("/api/v1/rooms/{roomId}/services/{serviceId}/price").get("put"));
    }

    record Fixture(Account actor, Cookie cookie, UUID building, UUID room, UUID service) {}
    Fixture fixture(boolean inherited) throws Exception {
        var actor = host("owner"); var cookie = login(actor); var building = building(actor, "A"); var service = create(cookie, 100);
        var f = new Fixture(actor, cookie, building, null, service);
        if (inherited) attach(f, true);
        return new Fixture(actor, cookie, building, newRoom(cookie, building, "101"), service);
    }
    static String base(UUID room) { return "/api/v1/rooms/" + room + "/services"; }
    ResultActions list(Fixture f) throws Exception { return mvc.perform(get(base(f.room)).cookie(f.cookie)); }
    ResultActions available(Fixture f) throws Exception { return mvc.perform(get(base(f.room) + "/available").cookie(f.cookie)); }
    JsonNode current(Fixture f) throws Exception { return data(list(f).andExpect(status().isOk()).andReturn()).get("services").get(0); }
    String version(Fixture f) throws Exception { return current(f).get("version").asText(); }
    String candidateVersion(Fixture f) throws Exception { return data(available(f).andExpect(status().isOk()).andReturn()).get("services").get(0).get("version").asText(); }
    ResultActions add(Fixture f) throws Exception { return addWith(f, candidateVersion(f)); }
    ResultActions addWith(Fixture f, String version) throws Exception { return write(post(base(f.room)), f.cookie, json.writeValueAsString(Map.of("serviceId", f.service, "version", version))); }
    ResultActions setStatus(Fixture f, boolean enabled) throws Exception { return write(patch(base(f.room) + "/" + f.service + "/status"), f.cookie, json.writeValueAsString(Map.of("enabled", enabled, "version", version(f)))); }
    ResultActions price(Fixture f, long price) throws Exception { return priceWith(f, version(f), price); }
    ResultActions priceWith(Fixture f, String version, long price) throws Exception { return write(put(base(f.room) + "/" + f.service + "/price"), f.cookie, json.writeValueAsString(Map.of("unitPrice", price, "version", version))); }
    void stalePrice(Fixture f, String version) throws Exception { priceWith(f, version, 0).andExpect(status().isConflict()).andExpect(jsonPath("$.message").value(STALE)); }
    long revisionTotal() { return revisions.count(); }
    UUID configId(Fixture f) { return jdbc.queryForObject("select id from room_service_configs where room_id=? and service_id=?", UUID.class, f.room, f.service); }
    void attach(Fixture f, boolean defaults) throws Exception {
        long version = jdbc.queryForObject("select version from catalog_services where id=?", Long.class, f.service);
        write(patch("/api/v1/services/" + f.service + "/policy"), f.cookie,
                json.writeValueAsString(Map.of("version", version, "buildings", List.of(Map.of("buildingId", f.building, "defaultForNewRoom", defaults))))).andExpect(status().isOk());
    }
    void buildingPrice(Fixture f, long price) {
        new TransactionTemplate(transactions).executeWithoutResult(s -> {
            var config = buildingConfigs.findScoped(f.building, f.service, hosts.findByAccountId(f.actor.getId()).orElseThrow().getId()).orElseThrow();
            var history = revisions.historyForBuildings(config.getCatalogService().getHost().getId(), List.of(config.getId()));
            var old = history.getLast(); old.end(clock.instant()); revisions.flush();
            revisions.saveAndFlush(PriceRevision.forBuilding(config, new Money(BigDecimal.valueOf(price)), old.getProrate(), old.isEnabled(), clock.instant()));
        });
    }
    UUID building(Account owner, String name) {
        UUID area = UUID.randomUUID(), building = UUID.randomUUID(), floor = UUID.randomUUID(); var at = Timestamp.from(clock.instant());
        jdbc.update("insert into areas(id,host_id,name,active,created_at,updated_at) values(?,?,?,true,?,?)", area, hosts.findByAccountId(owner.getId()).orElseThrow().getId(), "Area " + name, at, at);
        jdbc.update("insert into buildings(id,area_id,name,active,created_at,updated_at) values(?,?,?,true,?,?)", building, area, name, at, at);
        jdbc.update("insert into floors(id,building_id,name,level,created_at,updated_at) values(?,?,?,1,?,?)", floor, building, "Floor 1", at, at); return building;
    }
    UUID newRoom(Cookie cookie, UUID building, String code) throws Exception {
        var floor = jdbc.queryForObject("select id from floors where building_id=?", UUID.class, building);
        return id(write(post("/api/v1/buildings/" + building + "/rooms"), cookie,
                json.writeValueAsString(Map.of("floorId", floor, "expectedFloorLevel", 1, "code", code, "name", "Room " + code, "area", 20, "defaultRent", 100, "defaultDeposit", 0)))
                .andExpect(status().isCreated()).andReturn());
    }
}
