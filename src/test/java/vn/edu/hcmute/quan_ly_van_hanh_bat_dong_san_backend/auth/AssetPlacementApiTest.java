package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.auth;

import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MvcResult;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AccountRole;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.Account;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.AssetPlacementRepository;
import java.sql.Timestamp;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AssetMessages.*;
import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AssetRoutes.BASE;

@SpringBootTest(properties = "uc18.api-tests=true")
class AssetPlacementApiTest extends AssetManagementApiTest {
    @MockitoSpyBean AssetPlacementRepository placementQueries;

    @Test void placementAndConditionHistoriesRemainIndependentAcrossTransfers() throws Exception {
        Account owner = account(AccountRole.HOST, "owner");
        Cookie cookie = login(owner);
        UUID asset = create(cookie, "Máy lạnh", 100);
        UUID firstRoom = room(owner, "101");
        UUID secondRoom = room(owner, "202"); // Different building, same Host.
        var assigned = assign(cookie, asset, firstRoom).andExpect(status().isCreated())
                .andExpect(jsonPath("$.message").value(ASSIGN_SUCCESS))
                .andExpect(jsonPath("$.data.conditionAtStart").value("GOOD")).andReturn();
        UUID source = placementId(assigned);
        var sourceBefore = jdbc.queryForMap("select * from asset_placements where id=?", source);
        assertEquals(1, recordCount(asset));
        clock.advance(Duration.ofSeconds(1));
        inspect(cookie, asset, "DAMAGED");
        clock.advance(Duration.ofSeconds(1));
        inspect(cookie, asset, "REPAIRING");
        clock.advance(Duration.ofSeconds(1));
        var moved = transfer(cookie, asset, secondRoom, source).andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value(TRANSFER_SUCCESS))
                .andExpect(jsonPath("$.data.conditionAtStart").value("REPAIRING")).andReturn();
        UUID destination = placementId(moved);
        assertEquals(3, recordCount(asset));
        inspect(cookie, asset, "GOOD"); // Same timestamp as transfer belongs to the new interval.
        var sourceAfter = jdbc.queryForMap("select * from asset_placements where id=?", source);
        for (String field : List.of("asset_id", "room_id", "from_at", "condition_at_start"))
            assertEquals(sourceBefore.get(field), sourceAfter.get(field));
        assertEquals(sourceAfter.get("to_at"), jdbc.queryForObject("select from_at from asset_placements where id=?", Object.class, destination));
        var assetsBefore = jdbc.queryForList("select * from assets");
        var placesBefore = jdbc.queryForList("select * from asset_placements order by id");
        var recordsBefore = jdbc.queryForList("select * from asset_condition_records order by id");
        mvc.perform(get(BASE + "/" + asset + "/history").cookie(cookie))
                .andExpect(status().isOk()).andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.data.locationHistory.length()").value(2))
                .andExpect(jsonPath("$.data.locationHistory[0].placementId").value(destination.toString()))
                .andExpect(jsonPath("$.data.locationHistory[1].conditionAtStart").value("GOOD"))
                .andExpect(jsonPath("$.data.conditionHistory.length()").value(4))
                .andExpect(jsonPath("$.data.conditionHistory[0].roomId").value(secondRoom.toString()))
                .andExpect(jsonPath("$.data.conditionHistory[1].roomId").value(firstRoom.toString()))
                .andExpect(jsonPath("$.data.conditionHistory[2].roomId").value(firstRoom.toString()))
                .andExpect(jsonPath("$.data.conditionHistory[3].placementId").value(org.hamcrest.Matchers.nullValue()))
                .andExpect(jsonPath("$.data.conditionHistory[3].roomId").value(org.hamcrest.Matchers.nullValue()));
        mvc.perform(get(BASE + "/" + asset).cookie(cookie)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.currentPlacement.placementId").value(destination.toString()))
                .andExpect(jsonPath("$.data.condition").value("GOOD"));
        list(cookie).andExpect(jsonPath("$.data.content[0].currentPlacement.roomId").value(secondRoom.toString()));
        assertEquals(assetsBefore, jdbc.queryForList("select * from assets"));
        assertEquals(placesBefore, jdbc.queryForList("select * from asset_placements order by id"));
        assertEquals(recordsBefore, jdbc.queryForList("select * from asset_condition_records order by id"));
    }

    @Test void emptyHistoriesAndUnassignedRecordsAreReturnedWithoutInventingLocations() throws Exception {
        Cookie cookie = login(account(AccountRole.HOST, "owner"));
        UUID asset = create(cookie, "Bed", 1);
        mvc.perform(get(BASE + "/" + asset + "/history").cookie(cookie)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.locationHistory").isEmpty())
                .andExpect(jsonPath("$.data.conditionHistory.length()").value(1))
                .andExpect(jsonPath("$.data.conditionHistory[0].roomName").value(org.hamcrest.Matchers.nullValue()));
        jdbc.update("delete from asset_condition_records where asset_id=?", asset);
        mvc.perform(get(BASE + "/" + asset + "/history").cookie(cookie)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.locationHistory").isEmpty()).andExpect(jsonPath("$.data.conditionHistory").isEmpty());
        mvc.perform(get(BASE + "/" + asset).cookie(cookie))
                .andExpect(jsonPath("$.data.currentPlacement").value(org.hamcrest.Matchers.nullValue()));
    }

    @Test void invalidOrStaleOperationsNeverChangePlacementOrConditionHistory() throws Exception {
        Account owner = account(AccountRole.HOST, "owner");
        Cookie cookie = login(owner);
        UUID asset = create(cookie, "Bed", 1), firstRoom = room(owner, "101"), nextRoom = room(owner, "202");
        transfer(cookie, asset, nextRoom, UUID.randomUUID()).andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value(SOURCE_CHANGED));
        UUID source = placementId(assign(cookie, asset, firstRoom).andExpect(status().isCreated()).andReturn());
        assign(cookie, asset, nextRoom).andExpect(status().isConflict()).andExpect(jsonPath("$.message").value(ALREADY_PLACED));
        transfer(cookie, asset, firstRoom, source).andExpect(status().isConflict()).andExpect(jsonPath("$.message").value(SAME_ROOM));
        transfer(cookie, asset, nextRoom, source).andExpect(status().isConflict()).andExpect(jsonPath("$.message").value(PLACEMENT_TIME_INVALID));
        clock.advance(Duration.ofSeconds(1));
        inspect(cookie, asset, "DAMAGED");
        transfer(cookie, asset, nextRoom, source).andExpect(status().isConflict()).andExpect(jsonPath("$.message").value(PLACEMENT_TIME_INVALID));
        clock.advance(Duration.ofSeconds(1));
        transfer(cookie, asset, nextRoom, source).andExpect(status().isOk());
        transfer(cookie, asset, firstRoom, source).andExpect(status().isConflict()).andExpect(jsonPath("$.message").value(SOURCE_CHANGED));
        clock.advance(Duration.ofSeconds(-1));
        assign(cookie, asset, firstRoom).andExpect(status().isConflict()).andExpect(jsonPath("$.message").value(PLACEMENT_TIME_INVALID));
        assertEquals(2, recordCount(asset));
        assertEquals(2, placementCount(asset));
    }

    @Test void assignmentUsesLatestConditionAndAllowsSharedRoomsAndAllAssetStates() throws Exception {
        Account owner = account(AccountRole.HOST, "owner");
        Cookie cookie = login(owner);
        UUID room = room(owner, "101");
        jdbc.update("update rooms set maintenance=true where id=?", room);
        for (String state : List.of("GOOD", "DAMAGED", "REPAIRING", "RETIRED")) {
            UUID asset = create(cookie, state, 1);
            inspect(cookie, asset, state);
            assign(cookie, asset, room).andExpect(status().isCreated()).andExpect(jsonPath("$.data.conditionAtStart").value(state));
            assertEquals(2, recordCount(asset));
        }
    }

    @Test void validationReportsMissingAndMalformedIds() throws Exception {
        Cookie cookie = login(account(AccountRole.HOST, "owner"));
        UUID asset = create(cookie, "Bed", 1);
        write(post(BASE + "/" + asset + "/placements"), cookie, "{}")
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors.roomId").value(ROOM_REQUIRED));
        write(post(BASE + "/" + asset + "/transfers"), cookie, "{}")
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors.roomId").value(ROOM_REQUIRED))
                .andExpect(jsonPath("$.fieldErrors.sourcePlacementId").value(SOURCE_REQUIRED));
        for (String field : List.of("roomId", "sourcePlacementId"))
            write(post(BASE + "/" + asset + "/transfers"), cookie, "{\"" + field + "\":\"bad-uuid\"}")
                    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors." + field).exists());
        write(post(BASE + "/bad-uuid/placements"), cookie, "{}")
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors.assetId").exists());
        write(post(BASE + "/" + asset + "/placements"), cookie, "{")
                .andExpect(status().isBadRequest());
    }

    @Test void serverTimestampsUseMicrosecondsWithoutSilentlyAdvancingAnInvalidTransfer() throws Exception {
        var owner = account(AccountRole.HOST, "owner");
        var cookie = login(owner);
        clock.advance(Duration.ofNanos(123456789));
        var expected = clock.instant().truncatedTo(java.time.temporal.ChronoUnit.MICROS).toString();
        var created = write(post(BASE), cookie, "{\"name\":\"Bed\",\"purchaseValue\":1}")
                .andExpect(status().isCreated()).andExpect(jsonPath("$.data.createdAt").value(expected)).andReturn();
        var asset = id(created);
        var source = placementId(assign(cookie, asset, room(owner, "101")).andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.fromAt").value(expected)).andReturn());
        var target = room(owner, "202");
        clock.advance(Duration.ofNanos(1));
        transfer(cookie, asset, target, source).andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value(PLACEMENT_TIME_INVALID));
        clock.advance(Duration.ofNanos(1000));
        transfer(cookie, asset, target, source).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.fromAt").value(clock.instant().truncatedTo(java.time.temporal.ChronoUnit.MICROS).toString()));
    }

    @Test void resourcesFromAnotherHostAreIndistinguishableFromMissingResources() throws Exception {
        Account owner = account(AccountRole.HOST, "owner"), other = account(AccountRole.HOST, "other");
        Cookie cookie = login(owner), otherCookie = login(other);
        UUID asset = create(cookie, "Bed", 1), foreign = create(otherCookie, "Private", 1);
        UUID ownRoom = room(owner, "101"), foreignRoom = room(other, "202");
        for (UUID deniedAsset : List.of(foreign, UUID.randomUUID())) {
            assign(cookie, deniedAsset, ownRoom).andExpect(status().isNotFound()).andExpect(jsonPath("$.message").value(NOT_FOUND));
            transfer(cookie, deniedAsset, ownRoom, UUID.randomUUID()).andExpect(status().isNotFound());
            mvc.perform(get(BASE + "/" + deniedAsset + "/history").cookie(cookie))
                    .andExpect(status().isNotFound()).andExpect(jsonPath("$.message").value(NOT_FOUND));
        }
        for (UUID deniedRoom : List.of(foreignRoom, UUID.randomUUID()))
            assign(cookie, asset, deniedRoom).andExpect(status().isNotFound()).andExpect(jsonPath("$.message").value(ROOM_NOT_FOUND));
        UUID source = placementId(assign(cookie, asset, ownRoom).andExpect(status().isCreated()).andReturn());
        clock.advance(Duration.ofSeconds(1));
        transfer(cookie, asset, foreignRoom, source).andExpect(status().isNotFound()).andExpect(jsonPath("$.message").value(ROOM_NOT_FOUND));
        transfer(cookie, asset, ownRoom, UUID.randomUUID()).andExpect(status().isConflict()).andExpect(jsonPath("$.message").value(SOURCE_CHANGED));
        assertEquals(1, placementCount(asset));
    }

    @ParameterizedTest @EnumSource(value = AccountRole.class, names = {"ADMIN", "CUSTOMER"})
    void otherRolesCannotAccessAnyUc18Endpoint(AccountRole role) throws Exception {
        var actor = account(role, "actor");
        if (role == AccountRole.CUSTOMER) {
            var owner = account(AccountRole.HOST, "owner");
            jdbc.update("insert into customers(id,full_name,host_id,account_id) values(?,?,?,?)", UUID.randomUUID(),
                    "Tenant", hosts.findByAccountId(owner.getId()).orElseThrow().getId(), actor.getId());
        }
        var cookie = login(actor);
        for (String operation : List.of("placements", "transfers"))
            write(post(BASE + "/bad-uuid/" + operation), cookie, "{}").andExpect(status().isForbidden());
        mvc.perform(get(BASE + "/bad-uuid/history").cookie(cookie)).andExpect(status().isForbidden());
    }

    @Test void authenticationCsrfAndHistoryFailuresKeepTheirRealStatus() throws Exception {
        Account owner = account(AccountRole.HOST, "owner");
        Cookie cookie = login(owner);
        UUID asset = create(cookie, "Bed", 1);
        for (String operation : List.of("placements", "transfers")) {
            var path = BASE + "/" + asset + "/" + operation;
            write(post(path), null, "{}").andExpect(status().isUnauthorized()).andExpect(jsonPath("$.message").value(SESSION_INVALID));
            mvc.perform(post(path).cookie(cookie).contentType(MediaType.APPLICATION_JSON).content("{}"))
                    .andExpect(status().isForbidden()).andExpect(header().string("Cache-Control", "no-store"));
            mvc.perform(post(path).cookie(cookie, new Cookie("crm_csrf", "a")).header("X-CSRF-TOKEN", "b")
                    .contentType(MediaType.APPLICATION_JSON).content("{}")).andExpect(status().isForbidden());
        }
        mvc.perform(get(BASE + "/" + asset + "/history")).andExpect(status().isUnauthorized());
        doThrow(new DataAccessResourceFailureException("private database detail"))
                .when(placementQueries).history(eq(asset), any(UUID.class));
        mvc.perform(get(BASE + "/" + asset + "/history").cookie(cookie)).andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.message").value(HISTORY_FAILURE)).andExpect(jsonPath("$.fieldErrors").isEmpty())
                .andExpect(header().string("Cache-Control", "no-store"));
        jdbc.update("update auth_sessions set revoked_at=? where account_id=?", Timestamp.from(clock.instant()), owner.getId());
        mvc.perform(get(BASE + "/" + asset + "/history").cookie(cookie)).andExpect(status().isUnauthorized());
    }

    @Test void onlyKnownPlacementConstraintsAreExposedAsConflicts() throws Exception {
        var owner = account(AccountRole.HOST, "owner");
        var cookie = login(owner);
        var asset = create(cookie, "Bed", 1);
        var target = room(owner, "101");
        var known = new org.hibernate.exception.ConstraintViolationException("private SQL",
                new java.sql.SQLException("private SQL", "23P01"), "ex_asset_placements_no_overlap");
        doThrow(new org.springframework.dao.DataIntegrityViolationException("private detail", known))
                .when(placementQueries).save(any());
        assign(cookie, asset, target).andExpect(status().isConflict()).andExpect(jsonPath("$.message").value(PLACEMENT_TIME_INVALID));
        var unknown = new org.hibernate.exception.ConstraintViolationException("private SQL",
                new java.sql.SQLException("private SQL", "23514"), "unrelated_constraint");
        doThrow(new org.springframework.dao.DataIntegrityViolationException("private detail", unknown))
                .when(placementQueries).save(any());
        assign(cookie, asset, target).andExpect(status().isInternalServerError()).andExpect(jsonPath("$.message").value(ASSIGN_FAILURE));
        assertEquals(0, placementCount(asset));
    }

    UUID room(Account owner, String code) {
        UUID area = UUID.randomUUID(), building = UUID.randomUUID(), floor = UUID.randomUUID(), room = UUID.randomUUID();
        UUID host = hosts.findByAccountId(owner.getId()).orElseThrow().getId();
        Timestamp at = Timestamp.from(clock.instant());
        jdbc.update("insert into areas(id,host_id,name,active,created_at,updated_at) values(?,?,?,true,?,?)", area, host, "Area", at, at);
        jdbc.update("insert into buildings(id,area_id,name,active,created_at,updated_at) values(?,?,?,true,?,?)", building, area, "Building", at, at);
        jdbc.update("insert into floors(id,building_id,name,level,created_at,updated_at) values(?,?,?,1,?,?)", floor, building, "Floor", at, at);
        jdbc.update("insert into rooms(id,floor_id,code,name,area,default_rent,default_deposit,maintenance,created_at,updated_at) values(?,?,?,?,20,0,0,false,?,?)",
                room, floor, code, "Room " + code, at, at);
        return room;
    }

    org.springframework.test.web.servlet.ResultActions assign(Cookie cookie, UUID asset, UUID room) throws Exception {
        return write(post(BASE + "/" + asset + "/placements"), cookie, json.writeValueAsString(Map.of("roomId", room)));
    }

    org.springframework.test.web.servlet.ResultActions transfer(Cookie cookie, UUID asset, UUID room, UUID source) throws Exception {
        return write(post(BASE + "/" + asset + "/transfers"), cookie,
                json.writeValueAsString(Map.of("roomId", room, "sourcePlacementId", source)));
    }

    void inspect(Cookie cookie, UUID asset, String condition) throws Exception {
        write(post(BASE + "/" + asset + "/condition-records"), cookie,
                json.writeValueAsString(Map.of("condition", condition))).andExpect(status().isCreated());
    }

    UUID placementId(MvcResult result) throws Exception { return UUID.fromString(data(result).get("placementId").asText()); }
    int placementCount(UUID asset) { return jdbc.queryForObject("select count(*) from asset_placements where asset_id=?", Integer.class, asset); }
}
