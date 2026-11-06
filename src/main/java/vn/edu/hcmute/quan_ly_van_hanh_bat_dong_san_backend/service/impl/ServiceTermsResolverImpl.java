package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl;

import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.CatalogFailure;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.PriceRevision;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.ResolvedServiceTerms;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.security.CatalogHostAccess;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.*;
import java.time.*;
import java.time.temporal.ChronoUnit;
import java.util.*;

@Service @RequiredArgsConstructor
@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
public class ServiceTermsResolverImpl implements ServiceTermsResolver {
    private final AccountRepository accounts;
    private final RoomServiceConfigRepository rooms;
    private final BuildingServiceConfigRepository buildings;
    private final PriceRevisionRepository revisions;
    private final PriceRevisionService pricing;
    private final Clock clock;
    @Override public ResolvedServiceTerms resolveAt(UUID roomServiceConfigId, Instant basisAt) {
        UUID hostId = CatalogHostAccess.requireHost(accounts).getId();
        if (roomServiceConfigId == null || basisAt == null) throw CatalogFailure.validation(Map.of("basisAt", CatalogMessages.INVALID_DATA));
        var config = rooms.findScoped(roomServiceConfigId, hostId)
                .orElseThrow(() -> new CatalogFailure(HttpStatus.NOT_FOUND, PolicyMessages.ROOM_SERVICE_NOT_FOUND));
        var at = clock.instant().truncatedTo(ChronoUnit.MICROS);
        var basis = basisAt.truncatedTo(ChronoUnit.MICROS);
        var roomHistory = revisions.historyForRooms(hostId, List.of(config.getId()));
        pricing.current(roomHistory, config.getInitializedAt(), config.getCreatedAt(), at, HttpStatus.CONFLICT, PolicyMessages.TIME_CONFLICT);
        var roomRate = effective(roomHistory, basis);
        if (!roomRate.isEnabled()) return new ResolvedServiceTerms(config.getId(), basis, null, null, false, null, null, roomRate.getId());
        var owner = config.getCatalogService();
        var catalogHistory = revisions.historyForServices(hostId, List.of(owner.getId()));
        if (pricing.catalogCurrent(owner, catalogHistory, at, HttpStatus.CONFLICT, PolicyMessages.TIME_CONFLICT) == null) throw invalid();
        var catalogRate = effective(catalogHistory, basis);
        var building = buildings.findScoped(config.getRoom().getFloor().getBuilding().getId(), owner.getId(), hostId);
        PriceRevision buildingRate = null;
        if (building.isPresent()) {
            var b = building.get();
            var history = revisions.historyForBuildings(hostId, List.of(b.getId()));
            pricing.current(history, b.getInitializedAt(), b.getCreatedAt(), at, HttpStatus.CONFLICT, PolicyMessages.TIME_CONFLICT);
            // A building configuration created later did not exist at the original basis.
            if (!basis.isBefore(b.getInitializedAt())) buildingRate = effective(history, basis);
        }
        var price = roomRate.getUnitPrice() != null ? roomRate.getUnitPrice()
                : buildingRate != null && buildingRate.getUnitPrice() != null ? buildingRate.getUnitPrice() : catalogRate.getUnitPrice();
        var prorate = roomRate.getProrate() != null ? roomRate.getProrate()
                : buildingRate != null && buildingRate.getProrate() != null ? buildingRate.getProrate() : catalogRate.getProrate();
        return new ResolvedServiceTerms(config.getId(), basis, price, prorate, true, catalogRate.getId(),
                buildingRate == null ? null : buildingRate.getId(), roomRate.getId());
    }
    private PriceRevision effective(List<PriceRevision> history, Instant at) { return history.stream().filter(p -> p.effectiveAt(at)).findFirst().orElseThrow(this::invalid); }
    private CatalogFailure invalid() { return new CatalogFailure(HttpStatus.CONFLICT, PolicyMessages.TIME_CONFLICT); }
}
