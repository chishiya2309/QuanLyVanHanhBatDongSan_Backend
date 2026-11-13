package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl;

import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.CatalogFailure;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.RoomServiceDefaults;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.security.CatalogHostAccess;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.*;
import java.time.*;
import java.time.temporal.ChronoUnit;
import java.util.*;

@Service @RequiredArgsConstructor
@Transactional(propagation = Propagation.MANDATORY, rollbackFor = Exception.class)
public class RoomServiceApplicationServiceImpl implements RoomServiceApplicationService {
    private final AccountRepository accounts;
    private final HostRepository hosts;
    private final BuildingRepository buildings;
    private final CatalogServiceRepository services;
    private final BuildingServiceConfigRepository buildingConfigs;
    private final RoomServiceConfigRepository roomConfigs;
    private final RoomRepository rooms;
    private final PriceRevisionRepository revisions;
    private final PriceRevisionService pricing;
    private final Clock clock;

    @Override public RoomServiceDefaults prepare(UUID buildingId) {
        UUID hostId = CatalogHostAccess.requireHost(accounts).getId();
        hosts.findByIdForUpdate(hostId).orElseThrow(() -> new CatalogFailure(HttpStatus.FORBIDDEN, CatalogMessages.FORBIDDEN));
        buildings.findByIdAndArea_Host_Id(buildingId, hostId)
                .orElseThrow(() -> new CatalogFailure(HttpStatus.NOT_FOUND, PolicyMessages.BUILDING_NOT_FOUND));
        // Query IDs only before locking: do not cache stale catalog entity state.
        var candidates = new ArrayList<CatalogService>();
        for (var id : buildingConfigs.defaultServiceIds(buildingId, hostId))
            candidates.add(services.lockByIdAndHostId(id, hostId)
                    .orElseThrow(() -> new CatalogFailure(HttpStatus.CONFLICT, PolicyMessages.STALE)));
        var at = clock.instant().truncatedTo(ChronoUnit.MICROS);
        var eligible = new ArrayList<UUID>();
        for (var owner : candidates) {
            if (!owner.isActive()) continue;
            if (owner.getPricingStatus() != PricingStatus.CONFIGURED || at.isBefore(owner.getUpdatedAt())) throw invalid();
            pricing.catalogCurrent(owner, revisions.historyForServices(hostId, List.of(owner.getId())), at, HttpStatus.CONFLICT, PolicyMessages.TIME_CONFLICT);
            var config = buildingConfigs.findScoped(buildingId, owner.getId(), hostId).orElseThrow(this::invalid);
            if (!config.isDefaultForNewRoom()) continue;
            if (at.isBefore(config.getUpdatedAt())) throw invalid();
            var terms = pricing.current(revisions.historyForBuildings(hostId, List.of(config.getId())), config.getInitializedAt(),
                    config.getCreatedAt(), at, HttpStatus.CONFLICT, PolicyMessages.TIME_CONFLICT);
            if (terms.isEnabled()) eligible.add(owner.getId());
        }
        return new RoomServiceDefaults(hostId, buildingId, at, eligible);
    }
    @Override public void apply(Room room, RoomServiceDefaults defaults) {
        UUID hostId = CatalogHostAccess.requireHost(accounts).getId();
        if (room == null || room.getId() == null || defaults == null || !hostId.equals(defaults.hostId())
                || !defaults.buildingId().equals(room.getFloor().getBuilding().getId())
                || !hostId.equals(room.getFloor().getBuilding().getArea().getHost().getId())
                || !defaults.at().equals(room.getCreatedAt())) throw invalid();
        // Keep preparation bound to the actual newly-created room, not client-supplied entities.
        rooms.findByIdAndHostId(room.getId(), hostId).orElseThrow(this::invalid);
        for (var serviceId : defaults.serviceIds()) {
            var owner = services.lockByIdAndHostId(serviceId, hostId).orElseThrow(this::invalid);
            var config = buildingConfigs.findScoped(defaults.buildingId(), serviceId, hostId).orElseThrow(this::invalid);
            if (!owner.isActive() || !config.isDefaultForNewRoom()) throw invalid();
            if (roomConfigs.existsByRoomIdAndCatalogServiceId(room.getId(), serviceId)) continue;
            var applied = roomConfigs.save(new RoomServiceConfig(room, owner, defaults.at(), RoomServiceSource.BUILDING_INHERITED));
            revisions.save(PriceRevision.forRoom(applied, null, null, true, defaults.at()));
        }
        revisions.flush();
    }
    private CatalogFailure invalid() { return new CatalogFailure(HttpStatus.CONFLICT, PolicyMessages.TIME_CONFLICT); }
}
