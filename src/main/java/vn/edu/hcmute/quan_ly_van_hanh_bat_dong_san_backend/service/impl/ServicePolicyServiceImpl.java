package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl;

import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.UpdateServicePolicyRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.CatalogFailure;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.security.CatalogHostAccess;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.validation.ServicePolicyValidator;
import java.time.*;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.stream.Collectors;
import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.PolicyMessages.*;

@Service @RequiredArgsConstructor
@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
public class ServicePolicyServiceImpl implements ServicePolicyService {
    private final AccountRepository accounts;
    private final HostRepository hosts;
    private final CatalogServiceRepository services;
    private final BuildingRepository buildings;
    private final BuildingServiceConfigRepository configs;
    private final PriceRevisionRepository revisions;
    private final PriceRevisionService pricing;
    private final Clock clock;

    @Override public ServicePolicyResponse get(UUID serviceId) {
        UUID hostId = CatalogHostAccess.requireHost(accounts).getId();
        var service = services.findByIdAndHostId(id(serviceId), hostId).orElseThrow(this::notFound);
        return response(service, hostId, now(), HttpStatus.INTERNAL_SERVER_ERROR, GET_FAILURE);
    }
    @Override @Transactional(rollbackFor = Exception.class)
    public ServicePolicyResponse update(UUID serviceId, UpdateServicePolicyRequest request) {
        UUID hostId = CatalogHostAccess.requireHost(accounts).getId();
        hosts.findByIdForUpdate(hostId).orElseThrow(this::notFound);
        var service = services.lockByIdAndHostId(id(serviceId), hostId).orElseThrow(this::notFound);
        var requestedPrice = ServicePolicyValidator.validate(request);
        if (request.version() != service.getVersion()) throw conflict(STALE);
        var at = now();
        if (at.isBefore(service.getUpdatedAt())) throw conflict(TIME_CONFLICT);
        var old = pricing.catalogCurrent(service, revisions.historyForServices(hostId, List.of(serviceId)), at, HttpStatus.CONFLICT, TIME_CONFLICT);
        var method = request.has("method") ? request.method() : service.getMethod();
        boolean methodChanged = method != service.getMethod();
        if (methodChanged && service.getMethodLockedAt() != null) throw conflict(METHOD_LOCKED);
        if (request.has("prorate") && method != ChargeMethod.FIXED) throw conflict(PRORATE_NOT_FIXED);
        if (request.has("prorate") && old == null && !request.has("defaultPrice")) throw conflict(PRICE_REQUIRED);

        var existing = configs.forPolicy(serviceId, hostId);
        Map<UUID, BuildingServiceConfig> byBuilding = existing.stream().collect(Collectors.toMap(c -> c.getBuilding().getId(), c -> c));
        Map<UUID, Building> selected = new HashMap<>();
        if (request.has("buildings")) for (int i = 0; i < request.buildings().size(); i++) {
            var selection = request.buildings().get(i);
            var building = buildings.findByIdAndArea_Host_Id(selection.buildingId(), hostId)
                    .orElseThrow(() -> new CatalogFailure(HttpStatus.NOT_FOUND, BUILDING_NOT_FOUND));
            selected.put(building.getId(), building);
            var config = byBuilding.get(building.getId());
            if (config == null) {
                if (selection.defaultForNewRoom() == null) throw CatalogFailure.validation(Map.of("buildings[" + i + "].defaultForNewRoom", "Vui lòng chọn mặc định cho phòng mới"));
                if (!service.isActive()) throw conflict(INACTIVE);
                if (service.getPricingStatus() != PricingStatus.CONFIGURED) throw conflict(PRICE_REQUIRED);
            } else if (at.isBefore(config.getUpdatedAt())) throw conflict(TIME_CONFLICT);
        }
        // Validate all existing histories before changing anything; building overrides are never reset.
        buildingResponses(existing, hostId, at, HttpStatus.CONFLICT, TIME_CONFLICT);
        boolean changed = methodChanged;
        var current = old;
        if (request.has("defaultPrice") || request.has("prorate")) {
            var price = request.has("defaultPrice") ? requestedPrice : old.getUnitPrice();
            boolean prorate = request.has("prorate") ? request.prorate() : old != null && old.isProrate();
            current = pricing.reviseCatalog(service, old, price, prorate, at, false, TIME_CONFLICT);
            changed |= current != old;
        }
        if (methodChanged) service.configureMethod(method);
        if (request.has("buildings")) for (var selection : request.buildings()) {
            var config = byBuilding.get(selection.buildingId());
            if (config == null) {
                config = configs.save(new BuildingServiceConfig(selected.get(selection.buildingId()), service, selection.defaultForNewRoom(), at));
                revisions.save(PriceRevision.forBuilding(config, null, null, true, at));
                changed = true;
            } else if (selection.defaultForNewRoom() != null && selection.defaultForNewRoom() != config.isDefaultForNewRoom()) {
                config.setDefaultForNewRoom(selection.defaultForNewRoom(), at);
                changed = true;
            }
        }
        if (changed) service.changedAt(at);
        services.flush();
        return response(service, hostId, at, HttpStatus.CONFLICT, TIME_CONFLICT);
    }
    private ServicePolicyResponse response(CatalogService service, UUID hostId, Instant at, HttpStatus status, String message) {
        var price = pricing.catalogCurrent(service, revisions.historyForServices(hostId, List.of(service.getId())), at, status, message);
        return new ServicePolicyResponse(CatalogServiceResponse.from(service, price), price == null ? null : price.getProrate(),
                service.getMethodLockedAt() == null, buildingResponses(configs.forPolicy(service.getId(), hostId), hostId, at, status, message));
    }
    private List<BuildingServicePolicyResponse> buildingResponses(List<BuildingServiceConfig> owners, UUID hostId, Instant at, HttpStatus status, String message) {
        if (owners.isEmpty()) return List.of();
        var histories = revisions.historyForBuildings(hostId, owners.stream().map(BuildingServiceConfig::getId).toList()).stream()
                .collect(Collectors.groupingBy(p -> p.getBuildingServiceConfig().getId()));
        return owners.stream().map(c -> BuildingServicePolicyResponse.from(c, pricing.current(histories.getOrDefault(c.getId(), List.of()),
                c.getInitializedAt(), c.getCreatedAt(), at, status, message))).toList();
    }
    private UUID id(UUID id) { if (id == null) throw CatalogFailure.validation(Map.of("serviceId", CatalogMessages.INVALID_DATA)); return id; }
    private CatalogFailure notFound() { return new CatalogFailure(HttpStatus.NOT_FOUND, CatalogMessages.NOT_FOUND); }
    private CatalogFailure conflict(String message) { return new CatalogFailure(HttpStatus.CONFLICT, message); }
    private Instant now() { return clock.instant().truncatedTo(ChronoUnit.MICROS); }
}
