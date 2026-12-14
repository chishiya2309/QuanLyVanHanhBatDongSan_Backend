package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.auth;

import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AccountRole;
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
import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.CatalogRoutes.BASE;
import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.PolicyMessages.*;

class ServicePolicyApiTest extends ServiceCatalogApiTest {
    @Autowired ServicePolicyService policies;
    @Autowired ServiceMethodUsageService usage;
    @Autowired ServiceTermsResolver resolver;
    @Autowired RoomServiceApplicationService applications;
    @Autowired RoomRepository roomRepository;
    @Autowired BuildingServiceConfigRepository buildingConfigs;
    @Autowired RoomServiceConfigRepository roomConfigs;
    @Autowired PriceRevisionRepository revisions;

    @Test void unconfiguredPolicyIsVisibleWithoutWrites() throws Exception {
        var actor = host("owner");
        var cookie = login(actor);
        var id = defaultId(actor);
        policy(cookie, id).andExpect(status().isOk()).andExpect(jsonPath("$.data.prorate").value(org.hamcrest.Matchers.nullValue()))
                .andExpect(jsonPath("$.data.methodChangeAllowed").value(true)).andExpect(jsonPath("$.data.buildingConfigurations").isEmpty())
                .andExpect(header().string("Cache-Control", "no-store"));
        assertEquals(0, revisionCount(id));
    }
    @Test void uc20FirstPriceAndProrateKeepInactiveAndUc19ActivationRemainsAvailable() throws Exception {
        var actor = host("owner");
        var cookie = login(actor);
        var id = defaultId(actor);
        patchPolicy(cookie, id, Map.of("version", 0, "method", "FIXED", "defaultPrice", 0, "prorate", true))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.service.pricingStatus").value("CONFIGURED"))
                .andExpect(jsonPath("$.data.service.active").value(false)).andExpect(jsonPath("$.data.service.version").value(1))
                .andExpect(jsonPath("$.data.prorate").value(true));
        assertEquals(1, revisionCount(id));
        assertEquals("FIXED", jdbc.queryForObject("select method from catalog_services where id=?", String.class, id));
        change(cookie, id, true, 1).andExpect(status().isOk());
    }
    @Test void methodOnlyOnUnpricedServiceCreatesNoPriceAndSameMethodIsANoop() throws Exception {
        var actor = host("owner");
        var cookie = login(actor);
        var id = defaultId(actor);
        patchPolicy(cookie, id, Map.of("version", 0, "method", "FIXED")).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.service.version").value(1)).andExpect(jsonPath("$.data.service.active").value(false));
        patchPolicy(cookie, id, Map.of("version", 1, "method", "FIXED")).andExpect(status().isOk()).andExpect(jsonPath("$.data.service.version").value(1));
        patchPolicy(cookie, id, Map.of("version", 1, "prorate", false)).andExpect(status().isConflict()).andExpect(jsonPath("$.message").value(PRICE_REQUIRED));
        assertEquals(0, revisionCount(id));
    }
    @Test void inactiveFirstPriceWithBuildingRollsBackEveryRequestedChange() throws Exception {
        var actor = host("owner");
        var cookie = login(actor);
        var id = defaultId(actor);
        var b = building(actor, "A");
        patchPolicy(cookie, id, Map.of("version", 0, "method", "FIXED", "defaultPrice", 1000, "prorate", true,
                "buildings", List.of(selection(b, true)))).andExpect(status().isConflict()).andExpect(jsonPath("$.message").value(INACTIVE));
        assertEquals(0, revisionCount(id));
        assertEquals("METERED", jdbc.queryForObject("select method from catalog_services where id=?", String.class, id));
        assertEquals(0, configCount());
    }
    @Test void fullPolicyIsAtomicAdditiveAndDefaultsNeverCreatePriceRevision() throws Exception {
        var actor = host("owner");
        var cookie = login(actor);
        var id = create(cookie, 100);
        var a = building(actor, "A");
        var b = building(actor, "B");
        clock.advance(Duration.ofSeconds(1));
        patchPolicy(cookie, id, Map.of("version", 0, "method", "FIXED", "defaultPrice", 200, "prorate", true,
                "buildings", List.of(selection(b, false), selection(a, true)))).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.service.version").value(1)).andExpect(jsonPath("$.data.buildingConfigurations.length()").value(2))
                .andExpect(jsonPath("$.data.buildingConfigurations[0].buildingName").value("A"))
                .andExpect(jsonPath("$.data.buildingConfigurations[0].unitPrice").value(org.hamcrest.Matchers.nullValue()))
                .andExpect(jsonPath("$.data.buildingConfigurations[0].prorate").value(org.hamcrest.Matchers.nullValue()));
        assertEquals(2, revisionCount(id));
        assertEquals(2, configCount());
        patchPolicy(cookie, id, Map.of("version", 1, "buildings", List.of(selection(a, false)))).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.service.version").value(2)).andExpect(jsonPath("$.data.buildingConfigurations.length()").value(2));
        patchPolicy(cookie, id, Map.of("version", 2, "buildings", List.of(Map.of("buildingId", a)))).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.service.version").value(2));
        assertEquals(2, revisionCount(id));
        assertEquals(2, jdbc.queryForObject("select count(*) from service_price_revisions where building_service_config_id is not null", Integer.class));
    }
    @Test void allBuildingsAreValidatedBeforeAnyWriteAndNewDefaultsAreRequired() throws Exception {
        var actor = host("owner");
        var cookie = login(actor);
        var id = create(cookie, 100);
        var a = building(actor, "A");
        var foreign = building(host("other"), "Private");
        for (var invalid : List.of(foreign, UUID.randomUUID())) {
            patchPolicy(cookie, id, Map.of("version", 0, "method", "QUANTITY", "buildings", List.of(selection(a, true), selection(invalid, true))))
                    .andExpect(status().isNotFound()).andExpect(jsonPath("$.message").value(BUILDING_NOT_FOUND));
            assertEquals(0, configCount());
        }
        patchPolicy(cookie, id, Map.of("version", 0, "buildings", List.of(Map.of("buildingId", a))))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors['buildings[0].defaultForNewRoom']").exists());
        assertEquals("FIXED", jdbc.queryForObject("select method from catalog_services where id=?", String.class, id));
    }
    @Test void usageLockIsPersistentGlobalAndOnlyRestrictsMethodChanges() throws Exception {
        var actor = host("owner");
        var cookie = login(actor);
        var id = create(cookie, 100);
        attach(cookie, id, building(actor, "A"), 0, true);
        identify(actor);
        new TransactionTemplate(transactions).executeWithoutResult(s -> usage.markUsed(id));
        var lockedAt = jdbc.queryForObject("select method_locked_at from catalog_services where id=?", Object.class, id);
        assertNotNull(lockedAt);
        policy(cookie, id).andExpect(status().isOk()).andExpect(jsonPath("$.data.methodChangeAllowed").value(false));
        patchPolicy(cookie, id, Map.of("version", 2, "method", "METERED", "buildings", List.of(selection(building(actor, "B"), false))))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.message").value(METHOD_LOCKED));
        patchPolicy(cookie, id, Map.of("version", 2, "method", "FIXED")).andExpect(status().isOk()).andExpect(jsonPath("$.data.service.version").value(2));
        clock.advance(Duration.ofSeconds(1));
        patchPolicy(cookie, id, Map.of("version", 2, "defaultPrice", 200, "prorate", true)).andExpect(status().isOk());
        assertEquals(1, configCount());
        assertEquals(lockedAt, jdbc.queryForObject("select method_locked_at from catalog_services where id=?", Object.class, id));
    }
    @Test void usageMarkerRequiresTheUsageWritersTransaction() throws Exception {
        var actor = host("owner"); var cookie = login(actor); var id = create(cookie, 100);
        identify(actor);
        assertThrows(org.springframework.transaction.IllegalTransactionStateException.class, () -> usage.markUsed(id));
        assertNull(jdbc.queryForObject("select method_locked_at from catalog_services where id=?", Object.class, id));
    }
    @Test void methodChangeKeepsProrateAndUc19PriceEditKeepsPolicyTerms() throws Exception {
        var cookie = login(host("owner"));
        var id = create(cookie, 100);
        clock.advance(Duration.ofSeconds(1));
        patchPolicy(cookie, id, Map.of("version", 0, "prorate", true)).andExpect(status().isOk());
        patchPolicy(cookie, id, Map.of("version", 1, "method", "METERED")).andExpect(status().isOk()).andExpect(jsonPath("$.data.prorate").value(true));
        assertEquals(2, revisionCount(id));
        patchPolicy(cookie, id, Map.of("version", 2, "prorate", false)).andExpect(status().isConflict()).andExpect(jsonPath("$.message").value(PRORATE_NOT_FIXED));
        clock.advance(Duration.ofSeconds(1));
        update(cookie, id, "Internet", "tháng", 300, 2).andExpect(status().isOk());
        policy(cookie, id).andExpect(status().isOk()).andExpect(jsonPath("$.data.prorate").value(true));
    }
    @Test void inactiveServiceAllowsExistingPolicyChangesButNoNewConfigurations() throws Exception {
        var actor = host("owner");
        var cookie = login(actor);
        var id = create(cookie, 100);
        var a = building(actor, "A");
        attach(cookie, id, a, 0, true);
        change(cookie, id, false, 1).andExpect(status().isOk());
        patchPolicy(cookie, id, Map.of("version", 2, "buildings", List.of(selection(a, false)))).andExpect(status().isOk());
        patchPolicy(cookie, id, Map.of("version", 3, "buildings", List.of(selection(building(actor, "B"), true))))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.message").value(INACTIVE));
        assertEquals(1, configCount());
    }
    @Test void newRoomsInheritOnlyEligibleDefaultsWithZeroQuantityAndTrustedTime() throws Exception {
        var actor = host("owner");
        var cookie = login(actor);
        var b = building(actor, "A");
        var id = create(cookie, 100);
        attach(cookie, id, b, 0, true);
        var first = newRoom(cookie, b, "101");
        var applied = roomConfig(first, id);
        assertEquals(BigDecimal.ZERO.setScale(6), jdbc.queryForObject("select default_quantity from room_service_configs where id=?", BigDecimal.class, applied));
        assertNull(jdbc.queryForObject("select unit_price from service_price_revisions where room_service_config_id=?", Object.class, applied));
        assertNull(jdbc.queryForObject("select prorate from service_price_revisions where room_service_config_id=?", Object.class, applied));
        assertEquals(jdbc.queryForObject("select created_at from rooms where id=?", Object.class, first),
                jdbc.queryForObject("select applied_at from room_service_configs where id=?", Object.class, applied));
        assertNull(jdbc.queryForObject("select method_locked_at from catalog_services where id=?", Object.class, id));
        assertEquals(1L, jdbc.queryForObject("select version from catalog_services where id=?", Long.class, id));
        patchPolicy(cookie, id, Map.of("version", 1, "buildings", List.of(selection(b, false)))).andExpect(status().isOk());
        var second = newRoom(cookie, b, "102");
        assertEquals(0, jdbc.queryForObject("select count(*) from room_service_configs where room_id=?", Integer.class, second));
        assertEquals(1, jdbc.queryForObject("select count(*) from room_service_configs where room_id=?", Integer.class, first));
        patchPolicy(cookie, id, Map.of("version", 2, "buildings", List.of(selection(b, true)))).andExpect(status().isOk());
        change(cookie, id, false, 3).andExpect(status().isOk());
        var third = newRoom(cookie, b, "103");
        assertEquals(0, jdbc.queryForObject("select count(*) from room_service_configs where room_id=?", Integer.class, third));
    }
    @Test void internalApplicationIsIdempotentWithinItsRoomCreationTransaction() throws Exception {
        var actor = host("owner");
        var cookie = login(actor);
        var b = building(actor, "A");
        var id = create(cookie, 1);
        attach(cookie, id, b, 0, true);
        var room = newRoom(cookie, b, "101");
        identify(actor);
        new TransactionTemplate(transactions).executeWithoutResult(s -> {
            var defaults = applications.prepare(b);
            applications.apply(roomRepository.findById(room).orElseThrow(), defaults);
            applications.apply(roomRepository.findById(room).orElseThrow(), defaults);
        });
        assertEquals(1, jdbc.queryForObject("select count(*) from room_service_configs", Integer.class));
        assertEquals(1, jdbc.queryForObject("select count(*) from service_price_revisions where room_service_config_id is not null", Integer.class));
    }
    @Test void inheritedPriceAndProrateUseOriginalBasisEvenAfterCatalogIsDisabled() throws Exception {
        var actor = host("owner");
        var cookie = login(actor);
        var b = building(actor, "A");
        var id = create(cookie, 100);
        attach(cookie, id, b, 0, true);
        var applied = roomConfig(newRoom(cookie, b, "101"), id);
        Instant cycleStart = clock.instant();
        clock.advance(Duration.ofSeconds(1));
        patchPolicy(cookie, id, Map.of("version", 1, "defaultPrice", 200, "prorate", true)).andExpect(status().isOk());
        change(cookie, id, false, 2).andExpect(status().isOk());
        identify(actor);
        var old = resolver.resolveAt(applied, cycleStart);
        assertEquals(new BigDecimal("100"), old.unitPrice().amount());
        assertFalse(old.prorate());
        assertTrue(old.enabled());
        var latest = resolver.resolveAt(applied, clock.instant());
        assertEquals(new BigDecimal("200"), latest.unitPrice().amount());
        assertTrue(latest.prorate());
        assertThrows(CatalogFailure.class, () -> resolver.resolveAt(applied, cycleStart.minusSeconds(1)));
    }
    @Test void explicitZeroAndFalseOverridesSurvivePolicyEditsAndResolveIndependently() throws Exception {
        var actor = host("owner");
        var cookie = login(actor);
        var b = building(actor, "A");
        var id = create(cookie, 100);
        attach(cookie, id, b, 0, true);
        var applied = roomConfig(newRoom(cookie, b, "101"), id);
        clock.advance(Duration.ofSeconds(1));
        identify(actor);
        new TransactionTemplate(transactions).executeWithoutResult(s -> {
            var config = buildingConfigs.findScoped(b, id, hosts.findByAccountId(actor.getId()).orElseThrow().getId()).orElseThrow();
            var old = revisions.historyForBuildings(config.getCatalogService().getHost().getId(), List.of(config.getId())).getLast();
            old.end(clock.instant()); revisions.flush();
            revisions.saveAndFlush(PriceRevision.forBuilding(config, new Money(BigDecimal.ZERO), false, true, clock.instant()));
        });
        patchPolicy(cookie, id, Map.of("version", 1, "defaultPrice", 200, "prorate", true, "buildings", List.of(selection(b, false))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.buildingConfigurations[0].unitPrice").value(0))
                .andExpect(jsonPath("$.data.buildingConfigurations[0].prorate").value(false));
        identify(actor);
        assertEquals(BigDecimal.ZERO, resolver.resolveAt(applied, clock.instant()).unitPrice().amount());
        assertFalse(resolver.resolveAt(applied, clock.instant()).prorate());
        clock.advance(Duration.ofSeconds(1));
        new TransactionTemplate(transactions).executeWithoutResult(s -> {
            var config = roomConfigs.findById(applied).orElseThrow();
            revisions.historyForRooms(config.getCatalogService().getHost().getId(), List.of(applied)).getLast().end(clock.instant());
            revisions.flush();
            revisions.saveAndFlush(PriceRevision.forRoom(config, null, true, true, clock.instant()));
        });
        assertEquals(BigDecimal.ZERO, resolver.resolveAt(applied, clock.instant()).unitPrice().amount());
        assertTrue(resolver.resolveAt(applied, clock.instant()).prorate());
    }
    @Test void disabledRoomDoesNotFallBackToCatalog() throws Exception {
        var actor = host("owner"); var cookie = login(actor); var b = building(actor, "A"); var id = create(cookie, 100);
        attach(cookie, id, b, 0, true);
        var applied = roomConfig(newRoom(cookie, b, "101"), id);
        clock.advance(Duration.ofSeconds(1)); identify(actor);
        new TransactionTemplate(transactions).executeWithoutResult(s -> {
            var config = roomConfigs.findById(applied).orElseThrow();
            revisions.historyForRooms(config.getCatalogService().getHost().getId(), List.of(applied)).getLast().end(clock.instant());
            revisions.flush(); revisions.saveAndFlush(PriceRevision.forRoom(config, null, null, false, clock.instant()));
        });
        var rate = resolver.resolveAt(applied, clock.instant());
        assertFalse(rate.enabled()); assertNull(rate.unitPrice()); assertNull(rate.catalogPriceRevisionId());
    }
    @Test void missingBuildingHistoryFailsReadsWritesAndRoomCreationWithoutRepair() throws Exception {
        var actor = host("owner"); var cookie = login(actor); var b = building(actor, "A"); var id = create(cookie, 100);
        attach(cookie, id, b, 0, true);
        jdbc.update("delete from service_price_revisions where building_service_config_id is not null");
        policy(cookie, id).andExpect(status().isInternalServerError()).andExpect(jsonPath("$.message").value(GET_FAILURE));
        patchPolicy(cookie, id, Map.of("version", 1, "method", "METERED")).andExpect(status().isConflict());
        createRoom(cookie, b, "101").andExpect(status().isInternalServerError());
        assertEquals(0, jdbc.queryForObject("select count(*) from rooms", Integer.class));
        assertEquals(0, jdbc.queryForObject("select count(*) from service_price_revisions where building_service_config_id is not null", Integer.class));
    }
    @ParameterizedTest @CsvSource({"building,first", "building,gap", "room,first", "room,gap"})
    void lowerHistoryCannotHideALostFirstRevisionOrAGap(String ownerType, String damage) throws Exception {
        var actor = host("owner"); var cookie = login(actor); var b = building(actor, "A"); var id = create(cookie, 100);
        attach(cookie, id, b, 0, true);
        var applied = roomConfig(newRoom(cookie, b, "101"), id);
        clock.advance(Duration.ofSeconds(1)); identify(actor);
        UUID first = new TransactionTemplate(transactions).execute(s -> {
            if (ownerType.equals("building")) {
                var config = buildingConfigs.findScoped(b, id, hosts.findByAccountId(actor.getId()).orElseThrow().getId()).orElseThrow();
                var old = revisions.historyForBuildings(config.getCatalogService().getHost().getId(), List.of(config.getId())).getFirst();
                old.end(clock.instant()); revisions.flush();
                revisions.saveAndFlush(PriceRevision.forBuilding(config, null, null, true, clock.instant()));
                return old.getId();
            }
            var config = roomConfigs.findById(applied).orElseThrow();
            var old = revisions.historyForRooms(config.getCatalogService().getHost().getId(), List.of(applied)).getFirst();
            old.end(clock.instant()); revisions.flush();
            revisions.saveAndFlush(PriceRevision.forRoom(config, null, null, true, clock.instant()));
            return old.getId();
        });
        if (damage.equals("first")) jdbc.update("delete from service_price_revisions where id=?", first);
        else jdbc.update("update service_price_revisions set effective_to=? where id=?", Timestamp.from(clock.instant().minusNanos(1000)), first);
        assertThrows(CatalogFailure.class, () -> resolver.resolveAt(applied, clock.instant()));
        if (ownerType.equals("building")) {
            policy(cookie, id).andExpect(status().isInternalServerError());
            patchPolicy(cookie, id, Map.of("version", 1, "method", "METERED")).andExpect(status().isConflict());
        }
        assertEquals(damage.equals("first") ? 1 : 2, jdbc.queryForObject(
                "select count(*) from service_price_revisions where " + (ownerType.equals("building") ? "building_service_config_id" : "room_service_config_id") + " is not null", Integer.class));
    }
    @Test void disabledBuildingTermsArePreservedAndSkippedForNewRooms() throws Exception {
        var actor = host("owner"); var cookie = login(actor); var b = building(actor, "A"); var id = create(cookie, 100);
        attach(cookie, id, b, 0, true); clock.advance(Duration.ofSeconds(1)); identify(actor);
        new TransactionTemplate(transactions).executeWithoutResult(s -> {
            var config = buildingConfigs.findScoped(b, id, hosts.findByAccountId(actor.getId()).orElseThrow().getId()).orElseThrow();
            revisions.historyForBuildings(config.getCatalogService().getHost().getId(), List.of(config.getId())).getFirst().end(clock.instant());
            revisions.flush(); revisions.saveAndFlush(PriceRevision.forBuilding(config, null, null, false, clock.instant()));
        });
        patchPolicy(cookie, id, Map.of("version", 1, "buildings", List.of(Map.of("buildingId", b))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.service.version").value(1))
                .andExpect(jsonPath("$.data.buildingConfigurations[0].enabled").value(false))
                .andExpect(jsonPath("$.data.buildingConfigurations[0].defaultForNewRoom").value(true));
        var room = newRoom(cookie, b, "101");
        assertEquals(0, jdbc.queryForObject("select count(*) from room_service_configs where room_id=?", Integer.class, room));
    }
    @Test void equalNumericPriceAndExplicitFalseAreANoop() throws Exception {
        var cookie = login(host("owner")); var id = create(cookie, 100);
        patchPolicy(cookie, id, Map.of("version", 0, "defaultPrice", new BigDecimal("100.0"), "prorate", false))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.service.version").value(0));
        assertEquals(1, revisionCount(id));
    }
    @ParameterizedTest @ValueSource(strings = {"{}", "{\"version\":0}", "{\"version\":null,\"method\":\"FIXED\"}",
            "{\"version\":0.0,\"method\":\"FIXED\"}", "{\"version\":0,\"prorate\":null}", "{\"version\":0,\"prorate\":\"false\"}",
            "{\"version\":0,\"defaultPrice\":null}", "{\"version\":0,\"defaultPrice\":\"1\"}", "{\"version\":0,\"defaultPrice\":1.0000000000000000000000000001}",
            "{\"version\":0,\"defaultPrice\":-1}", "{\"version\":0,\"defaultPrice\":10000000000000000000}", "{\"version\":0,\"method\":1}",
            "{\"version\":0,\"method\":\"OTHER\"}", "{\"version\":0,\"method\":\"FIXED\",\"active\":true}", "{\"version\":0,\"methodLockedAt\":null}",
            "{\"version\":0,\"buildings\":[]}", "{\"version\":0,\"buildings\":[null]}", "{\"version\":0,\"buildings\":[{\"buildingId\":\"bad\"}]}",
            "{\"version\":0,\"buildings\":[{\"buildingId\":\"11111111-1111-4111-8111-111111111111\",\"defaultForNewRoom\":null}]}",
            "{\"version\":0,\"buildings\":[{\"buildingId\":\"11111111-1111-4111-8111-111111111111\",\"defaultForNewRoom\":\"false\"}]}",
            "{\"version\":0,\"buildings\":[{\"buildingId\":\"11111111-1111-4111-8111-111111111111\",\"unitPrice\":0}]}",
            "{\"version\":0,\"buildings\":[{\"buildingId\":\"11111111-1111-4111-8111-111111111111\"},{\"buildingId\":\"11111111-1111-4111-8111-111111111111\"}]}"})
    void invalidPatchNeverMutatesAnything(String body) throws Exception {
        var cookie = login(host("owner")); var id = create(cookie, 100);
        write(patch(BASE + "/" + id + "/policy"), cookie, body).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors").isNotEmpty()).andExpect(header().string("Cache-Control", "no-store"));
        assertEquals(1, revisionCount(id)); assertEquals(0, configCount());
        detail(cookie, id).andExpect(status().isOk()).andExpect(jsonPath("$.data.version").value(0));
    }
    @Test void stalePolicyVersionAndSameTimestampPriceChangeAreRejected() throws Exception {
        var cookie = login(host("owner")); var id = create(cookie, 100);
        patchPolicy(cookie, id, Map.of("version", 0, "defaultPrice", 200)).andExpect(status().isConflict());
        patchPolicy(cookie, id, Map.of("version", 0, "method", "METERED")).andExpect(status().isOk());
        patchPolicy(cookie, id, Map.of("version", 0, "method", "QUANTITY")).andExpect(status().isConflict()).andExpect(jsonPath("$.message").value(STALE));
    }
    @Test void policyAuthScopeAndCsrfUseExistingSecurityContracts() throws Exception {
        var actor = host("owner"); var cookie = login(actor); var id = create(cookie, 100);
        mvc.perform(get(BASE + "/" + id + "/policy")).andExpect(status().isUnauthorized());
        write(patch(BASE + "/" + id + "/policy"), null, "{}").andExpect(status().isUnauthorized());
        mvc.perform(patch(BASE + "/" + id + "/policy").cookie(cookie).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isForbidden()).andExpect(header().string("Cache-Control", "no-store"));
        var otherCookie = login(host("other"));
        for (var target : List.of(id, UUID.randomUUID())) {
            policy(otherCookie, target).andExpect(status().isNotFound());
            patchPolicy(otherCookie, target, Map.of("version", 0, "method", "METERED")).andExpect(status().isNotFound());
        }
    }
    @ParameterizedTest @EnumSource(value = AccountRole.class, names = {"ADMIN", "CUSTOMER"})
    void nonHostsCannotProbePolicy(AccountRole role) throws Exception {
        var owner = host("owner");
        var actor = accounts.saveAndFlush(new Account("actor", hash, role));
        if (role == AccountRole.CUSTOMER) jdbc.update("insert into customers(id,full_name,host_id,account_id) values(?,?,?,?)",
                UUID.randomUUID(), "Tenant", hosts.findByAccountId(owner.getId()).orElseThrow().getId(), actor.getId());
        var cookie = login(actor);
        mvc.perform(get(BASE + "/bad/policy").cookie(cookie)).andExpect(status().isForbidden());
        write(patch(BASE + "/bad/policy"), cookie, "{}").andExpect(status().isForbidden());
    }

    org.springframework.test.web.servlet.ResultActions policy(Cookie cookie, UUID id) throws Exception { return mvc.perform(get(BASE + "/" + id + "/policy").cookie(cookie)); }
    org.springframework.test.web.servlet.ResultActions patchPolicy(Cookie cookie, UUID id, Map<String, ?> body) throws Exception {
        return write(patch(BASE + "/" + id + "/policy"), cookie, json.writeValueAsString(body));
    }
    Map<String,Object> selection(UUID building, boolean defaults) { return Map.of("buildingId", building, "defaultForNewRoom", defaults); }
    void attach(Cookie cookie, UUID service, UUID building, long version, boolean defaults) throws Exception {
        patchPolicy(cookie, service, Map.of("version", version, "buildings", List.of(selection(building, defaults)))).andExpect(status().isOk());
    }
    UUID building(Account owner, String name) {
        UUID area = UUID.randomUUID(), building = UUID.randomUUID(), floor = UUID.randomUUID();
        var at = Timestamp.from(clock.instant());
        jdbc.update("insert into areas(id,host_id,name,active,created_at,updated_at) values(?,?,?,true,?,?)", area, hosts.findByAccountId(owner.getId()).orElseThrow().getId(), "Area " + name, at, at);
        jdbc.update("insert into buildings(id,area_id,name,active,created_at,updated_at) values(?,?,?,true,?,?)", building, area, name, at, at);
        jdbc.update("insert into floors(id,building_id,name,level,created_at,updated_at) values(?,?,?,1,?,?)", floor, building, "Floor 1", at, at);
        return building;
    }
    org.springframework.test.web.servlet.ResultActions createRoom(Cookie cookie, UUID building, String code) throws Exception {
        var floor = jdbc.queryForObject("select id from floors where building_id=?", UUID.class, building);
        return write(post("/api/v1/buildings/" + building + "/rooms"), cookie,
                json.writeValueAsString(Map.of("floorId", floor, "expectedFloorLevel", 1, "code", code, "name", "Room " + code, "area", 20, "defaultRent", 100, "defaultDeposit", 0)));
    }
    UUID newRoom(Cookie cookie, UUID building, String code) throws Exception { return id(createRoom(cookie, building, code).andExpect(status().isCreated()).andReturn()); }
    UUID roomConfig(UUID room, UUID service) { return jdbc.queryForObject("select id from room_service_configs where room_id=? and service_id=?", UUID.class, room, service); }
    int configCount() { return jdbc.queryForObject("select count(*) from building_service_configs", Integer.class); }
}
