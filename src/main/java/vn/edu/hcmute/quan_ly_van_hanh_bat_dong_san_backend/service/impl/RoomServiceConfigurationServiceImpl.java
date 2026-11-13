package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl;

import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.RoomServiceRequests.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.RoomServiceConfigurationResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.RoomServiceConfigurationResponse.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.CatalogFailure;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.Money;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.security.CatalogHostAccess;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.time.*;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;
import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.RoomServiceMessages.*;

@Service @RequiredArgsConstructor
@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
public class RoomServiceConfigurationServiceImpl implements RoomServiceConfigurationService {
    private final AccountRepository accounts;
    private final HostRepository hosts;
    private final RoomRepository rooms;
    private final CatalogServiceRepository catalog;
    private final RoomServiceConfigRepository configs;
    private final BuildingServiceConfigRepository buildings;
    private final PriceRevisionRepository revisions;
    private final PriceRevisionService pricing;
    private final Clock clock;

    @Override public RoomServiceConfigurationResponse get(UUID roomId) {
        var state = read(roomId);
        var room = state.room;
        var building = room.getFloor().getBuilding();
        var items = state.applied.values().stream().sorted(Comparator.comparing((RoomServiceConfig c) -> c.getCatalogService().getName())
                .thenComparing(c -> c.getCatalogService().getId())).map(c -> item(state, c.getCatalogService().getId())).toList();
        return new RoomServiceConfigurationResponse(room.getId(), room.getCode(), room.getName(), building.getId(), building.getName(), items);
    }
    @Override public Available available(UUID roomId) {
        var state = read(roomId);
        var result = new ArrayList<Candidate>();
        for (var service : state.services.values().stream().sorted(Comparator.comparing(CatalogService::getName).thenComparing(CatalogService::getId)).toList()) {
            if (state.applied.containsKey(service.getId()) || !service.isActive() || service.getPricingStatus() != PricingStatus.CONFIGURED) continue;
            var rates = rates(state, service.getId());
            result.add(new Candidate(service.getId(), service.getName(), service.getUnit(), service.getMethod(),
                    rates.inherited.amount(), rates.buildingPrice == null ? PriceSource.CATALOG : PriceSource.BUILDING, version(state, service.getId())));
        }
        return new Available(roomId, List.copyOf(result));
    }
    @Override @Transactional(rollbackFor = Exception.class, isolation = Isolation.READ_COMMITTED)
    public Item add(UUID roomId, Add request) {
        requireBody(request);
        var state = write(roomId, request.serviceId());
        var id = request.serviceId();
        if (state.applied.containsKey(id)) throw conflict(DUPLICATE);
        var service = state.services.get(id);
        if (!service.isActive() || service.getPricingStatus() != PricingStatus.CONFIGURED) throw conflict(INELIGIBLE);
        rates(state, id);
        checkVersion(state, id, request.version());
        var config = configs.save(new RoomServiceConfig(state.room, service, state.at, RoomServiceSource.ROOM_PRIVATE));
        var first = revisions.saveAndFlush(PriceRevision.forRoom(config, null, null, true, state.at));
        state.applied.put(id, config);
        state.roomHistory.put(config.getId(), List.of(first));
        return item(state, id);
    }
    @Override @Transactional(rollbackFor = Exception.class, isolation = Isolation.READ_COMMITTED)
    public StatusResult setStatus(UUID roomId, UUID serviceId, Status request) {
        requireBody(request);
        var state = write(roomId, serviceId);
        var config = requiredConfig(state, serviceId);
        if (config.getApplicationSource() != RoomServiceSource.ROOM_PRIVATE) throw conflict(PRIVATE_ONLY);
        if (request.enabled() == null) throw CatalogFailure.validation(Map.of("enabled", "Vui lòng chọn trạng thái bật/tắt"));
        checkVersion(state, serviceId, request.version());
        var old = rates(state, serviceId).room;
        boolean changed = old.isEnabled() != request.enabled();
        if (changed) revise(state, config, old, old.getUnitPrice(), request.enabled());
        return new StatusResult(item(state, serviceId), changed);
    }
    @Override @Transactional(rollbackFor = Exception.class, isolation = Isolation.READ_COMMITTED)
    public Item setPrice(UUID roomId, UUID serviceId, Price request) {
        requireBody(request);
        var state = write(roomId, serviceId);
        var config = requiredConfig(state, serviceId);
        Money price;
        try { price = new Money(request.unitPrice()); }
        catch (IllegalArgumentException | ArithmeticException | NullPointerException e) { throw CatalogFailure.validation(Map.of("unitPrice", PRICE_INVALID)); }
        checkVersion(state, serviceId, request.version());
        var old = rates(state, serviceId).room;
        if (!price.equals(old.getUnitPrice())) revise(state, config, old, price, old.isEnabled());
        return item(state, serviceId);
    }
    private void revise(State state, RoomServiceConfig config, PriceRevision old, Money price, boolean enabled) {
        if (!state.at.isAfter(old.getEffectiveFrom()) || state.at.isBefore(config.getUpdatedAt())) throw conflict(HISTORY);
        old.end(state.at);
        revisions.flush(); // Close before inserting to satisfy PostgreSQL's exclusion constraint.
        var next = revisions.save(PriceRevision.forRoom(config, price, old.getProrate(), enabled, state.at));
        config.changedAt(state.at);
        configs.flush();
        var history = new ArrayList<>(state.roomHistory.get(config.getId()));
        history.add(next);
        state.roomHistory.put(config.getId(), history);
    }
    private State read(UUID roomId) {
        UUID hostId = CatalogHostAccess.requireHost(accounts).getId();
        var room = rooms.findByIdAndHostIdWithHierarchy(requiredId(roomId, "roomId"), hostId).orElseThrow(this::notFound);
        return load(room, hostId);
    }
    private State write(UUID roomId, UUID serviceId) {
        UUID hostId = CatalogHostAccess.requireHost(accounts).getId();
        // Same lock ordering as UC19/UC20. READ_COMMITTED prevents an old pre-lock snapshot.
        hosts.findByIdForUpdate(hostId).orElseThrow(this::notFound);
        catalog.lockByIdAndHostId(requiredId(serviceId, "serviceId"), hostId).orElseThrow(this::notFound);
        var room = rooms.findByIdAndHostIdForUpdate(requiredId(roomId, "roomId"), hostId).orElseThrow(this::notFound);
        return load(room, hostId);
    }
    private State load(Room room, UUID hostId) {
        var s = new State(room, clock.instant().truncatedTo(ChronoUnit.MICROS));
        s.services = catalog.findAllByHostIdOrderByNameAscIdAsc(hostId).stream().collect(Collectors.toMap(CatalogService::getId, Function.identity()));
        s.applied = configs.forRoom(room.getId(), hostId).stream().collect(Collectors.toMap(c -> c.getCatalogService().getId(), Function.identity()));
        s.buildingConfigs = buildings.forBuilding(room.getFloor().getBuilding().getId(), hostId).stream()
                .collect(Collectors.toMap(c -> c.getCatalogService().getId(), Function.identity()));
        s.catalogHistory = s.services.isEmpty() ? new HashMap<>() : revisions.historyForServices(hostId, s.services.keySet()).stream()
                .collect(Collectors.groupingBy(p -> p.getCatalogService().getId()));
        s.roomHistory = s.applied.isEmpty() ? new HashMap<>() : revisions.historyForRooms(hostId, s.applied.values().stream().map(RoomServiceConfig::getId).toList()).stream()
                .collect(Collectors.groupingBy(p -> p.getRoomServiceConfig().getId()));
        s.buildingHistory = s.buildingConfigs.isEmpty() ? new HashMap<>() : revisions.historyForBuildings(hostId, s.buildingConfigs.values().stream().map(BuildingServiceConfig::getId).toList()).stream()
                .collect(Collectors.groupingBy(p -> p.getBuildingServiceConfig().getId()));
        for (var id : s.applied.keySet()) rates(s, id);
        return s;
    }
    private Rates rates(State s, UUID id) {
        var owner = s.services.get(id);
        if (owner == null || s.at.isBefore(owner.getUpdatedAt())) throw conflict(HISTORY);
        var catalogRate = pricing.catalogCurrent(owner, s.catalogHistory.getOrDefault(id, List.of()), s.at, HttpStatus.CONFLICT, HISTORY);
        if (catalogRate == null) throw conflict(HISTORY);
        var b = s.buildingConfigs.get(id);
        PriceRevision building = null;
        if (b != null) {
            if (s.at.isBefore(b.getUpdatedAt())) throw conflict(HISTORY);
            building = pricing.current(s.buildingHistory.getOrDefault(b.getId(), List.of()), b.getInitializedAt(), b.getCreatedAt(), s.at, HttpStatus.CONFLICT, HISTORY);
        }
        var c = s.applied.get(id);
        PriceRevision room = null;
        if (c != null) {
            if (c.getApplicationSource() == null || s.at.isBefore(c.getUpdatedAt()) || !c.getAppliedAt().equals(c.getInitializedAt())) throw conflict(HISTORY);
            room = pricing.current(s.roomHistory.getOrDefault(c.getId(), List.of()), c.getInitializedAt(), c.getCreatedAt(), s.at, HttpStatus.CONFLICT, HISTORY);
        }
        Money buildingPrice = building == null ? null : building.getUnitPrice();
        Money inherited = PriceRevisionService.resolvePrice(null, building, catalogRate);
        return new Rates(room, buildingPrice, catalogRate.getUnitPrice(), inherited);
    }
    private Item item(State s, UUID id) {
        var c = requiredConfig(s, id);
        var service = s.services.get(id);
        var rates = rates(s, id);
        var roomPrice = rates.room.getUnitPrice();
        var source = roomPrice != null ? PriceSource.ROOM : rates.buildingPrice != null ? PriceSource.BUILDING : PriceSource.CATALOG;
        return new Item(id, c.getId(), service.getName(), service.getUnit(), service.getMethod(), c.getApplicationSource(), rates.room.isEnabled(),
                (roomPrice != null ? roomPrice : rates.inherited).amount(), source, amount(roomPrice), amount(rates.buildingPrice),
                rates.catalogPrice.amount(), rates.inherited.amount(), c.getAppliedAt(), rates.room.getEffectiveFrom(), version(s, id));
    }
    private String version(State s, UUID id) {
        // Length-prefixed fields provide an unambiguous opaque snapshot token, not a client-writable counter.
        // Include full history evidence so a missing/changed historical row cannot silently pass a stale check.
        try {
            var digest = MessageDigest.getInstance("SHA-256");
            var service = s.services.get(id);
            hash(digest, s.room.getId(), s.room.getUpdatedAt(), s.room.getFloor().getBuilding().getId(), id,
                    service.getVersion(), service.getUpdatedAt(), service.isActive(), service.getPricingStatus(), service.getMethod(), service.getName(), service.getUnit());
            var c = s.applied.get(id);
            if (c != null) {
                hash(digest, c.getId(), c.getApplicationSource(), c.getUpdatedAt(), c.getAppliedAt(), c.getDefaultQuantity());
                hashHistory(digest, s.roomHistory.getOrDefault(c.getId(), List.of()));
            } else hash(digest, "no-room-configuration");
            var b = s.buildingConfigs.get(id);
            if (b != null) {
                hash(digest, b.getId(), b.getUpdatedAt(), b.isDefaultForNewRoom());
                hashHistory(digest, s.buildingHistory.getOrDefault(b.getId(), List.of()));
            } else hash(digest, "no-building-configuration");
            hashHistory(digest, s.catalogHistory.getOrDefault(id, List.of()));
            return HexFormat.of().formatHex(digest.digest());
        } catch (NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
    }
    private static void hashHistory(MessageDigest digest, List<PriceRevision> history) {
        hash(digest, history.size());
        for (var p : history) hash(digest, p.getId(), p.getEffectiveFrom(), p.getEffectiveTo(), amount(p.getUnitPrice()), p.getProrate(), p.isEnabled());
    }
    private static void hash(MessageDigest digest, Object... values) {
        for (var value : values) {
            String raw = value == null ? "null" : value.toString();
            digest.update((raw.length() + ":" + raw).getBytes(StandardCharsets.UTF_8));
        }
    }
    private void checkVersion(State s, UUID id, String expected) {
        if (expected == null || !expected.matches("[a-f0-9]{64}")) throw CatalogFailure.validation(Map.of("version", "Vui lòng cung cấp phiên bản dữ liệu đã tải"));
        if (!version(s, id).equals(expected)) throw conflict(STALE);
    }
    private RoomServiceConfig requiredConfig(State s, UUID id) { var c = s.applied.get(id); if (c == null) throw notFound(); return c; }
    private UUID requiredId(UUID id, String field) { if (id == null) throw CatalogFailure.validation(Map.of(field, field.equals("serviceId") ? SERVICE_REQUIRED : "Dữ liệu không hợp lệ")); return id; }
    private void requireBody(Object request) { if (request == null) throw CatalogFailure.validation(Map.of("body", "Dữ liệu không hợp lệ")); }
    private CatalogFailure notFound() { return new CatalogFailure(HttpStatus.NOT_FOUND, NOT_FOUND); }
    private CatalogFailure conflict(String message) { return new CatalogFailure(HttpStatus.CONFLICT, message); }
    private static java.math.BigDecimal amount(Money price) { return price == null ? null : price.amount(); }
    private record Rates(PriceRevision room, Money buildingPrice, Money catalogPrice, Money inherited) {}
    private static final class State {
        final Room room;
        final Instant at;
        Map<UUID, CatalogService> services;
        Map<UUID, RoomServiceConfig> applied;
        Map<UUID, BuildingServiceConfig> buildingConfigs;
        Map<UUID, List<PriceRevision>> catalogHistory, roomHistory, buildingHistory;
        State(Room room, Instant at) { this.room = room; this.at = at; }
    }
}
