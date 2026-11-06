package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl;

import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.CatalogServiceResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.CatalogFailure;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.ServiceCatalogService;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.validation.CatalogInputValidator;
import java.time.*;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.stream.Collectors;
import static org.springframework.http.HttpStatus.*;
import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.CatalogMessages.*;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
public class ServiceCatalogServiceImpl implements ServiceCatalogService {
    private final CatalogServiceRepository services;
    private final PriceRevisionRepository revisions;
    private final AccountRepository accounts;
    private final Clock clock;

    @Override public List<CatalogServiceResponse> list() {
        UUID hostId = currentHost().getId();
        var catalog = services.findAllByHostIdOrderByNameAscIdAsc(hostId);
        var at = now();
        Map<UUID, List<PriceRevision>> histories = catalog.isEmpty() ? Map.of() : revisions.historyForServices(hostId,
                catalog.stream().map(CatalogService::getId).toList()).stream()
                .collect(Collectors.groupingBy(p -> p.getCatalogService().getId()));
        return catalog.stream().map(s -> CatalogServiceResponse.from(s,
                current(s, histories.getOrDefault(s.getId(), List.of()), at, INTERNAL_SERVER_ERROR, LIST_FAILURE))).toList();
    }

    @Override public CatalogServiceResponse get(UUID serviceId) {
        UUID hostId = currentHost().getId();
        var service = find(serviceId, hostId);
        return CatalogServiceResponse.from(service, current(service, history(service, hostId), now(), INTERNAL_SERVER_ERROR, DETAIL_FAILURE));
    }

    @Override @Transactional(rollbackFor = Exception.class)
    public CatalogServiceResponse create(CreateCatalogServiceRequest request) {
        Host host = currentHost();
        if (request == null) throw CatalogFailure.validation(Map.of());
        var input = CatalogInputValidator.info(request.name(), request.unit(), request.defaultPrice(), request.method(), true);
        var at = now();
        var service = services.save(new CatalogService(host, input.name(), input.unit(), request.method(), at));
        var revision = revisions.save(new PriceRevision(service, input.price(), at));
        revisions.flush();
        return CatalogServiceResponse.from(service, revision);
    }

    @Override @Transactional(rollbackFor = Exception.class)
    public CatalogServiceResponse update(UUID serviceId, UpdateCatalogServiceRequest request) {
        UUID hostId = currentHost().getId();
        var service = lock(serviceId, hostId);
        if (request == null) throw CatalogFailure.validation(Map.of());
        checkVersion(service, request.version());
        var input = CatalogInputValidator.info(request.name(), request.unit(), request.defaultPrice(), null, false);
        var at = now();
        chronology(service, at);
        var previous = current(service, history(service, hostId), at, CONFLICT, PRICE_CONFLICT);
        boolean initializing = service.getPricingStatus() == PricingStatus.UNCONFIGURED;
        boolean priceChanged = previous == null || previous.getUnitPrice().amount().compareTo(input.price().amount()) != 0;
        if (!priceChanged && service.getName().equals(input.name()) && service.getUnit().equals(input.unit()))
            return CatalogServiceResponse.from(service, previous);
        PriceRevision result = previous;
        if (priceChanged) {
            if (initializing) service.initializePrice(at);
            else {
                if (!at.isAfter(previous.getEffectiveFrom())) throw new CatalogFailure(CONFLICT, PRICE_CONFLICT);
                previous.end(at);
                revisions.flush();
            }
            result = revisions.save(new PriceRevision(service, input.price(), at,
                    previous != null && previous.isProrate(), previous == null || previous.isEnabled()));
        }
        service.updateInfo(input.name(), input.unit());
        service.changedAt(at);
        services.flush();
        return CatalogServiceResponse.from(service, result);
    }

    @Override @Transactional(rollbackFor = Exception.class)
    public CatalogServiceResponse changeStatus(UUID serviceId, ChangeCatalogServiceStatusRequest request) {
        UUID hostId = currentHost().getId();
        var service = lock(serviceId, hostId);
        if (request == null) throw CatalogFailure.validation(Map.of());
        checkVersion(service, request.version());
        if (request.active() == null) throw CatalogFailure.validation(Map.of("active", "Vui lòng xác định trạng thái dịch vụ"));
        if (request.active() && service.getPricingStatus() == PricingStatus.UNCONFIGURED)
            throw new CatalogFailure(CONFLICT, PRICE_REQUIRED);
        if (request.active() == service.isActive())
            throw new CatalogFailure(CONFLICT, STATUS_CONFLICT, Map.of("active", Boolean.toString(service.isActive())));
        var at = now();
        chronology(service, at);
        var price = current(service, history(service, hostId), at, CONFLICT, PRICE_CONFLICT);
        service.setActive(request.active());
        service.changedAt(at);
        services.flush();
        return CatalogServiceResponse.from(service, price);
    }

    @Override public CatalogRate resolveRateAt(UUID serviceId, Instant basisAt) {
        UUID hostId = currentHost().getId();
        var service = find(serviceId, hostId);
        if (basisAt == null) throw CatalogFailure.validation(Map.of("basisAt", INVALID_DATA));
        basisAt = basisAt.truncatedTo(ChronoUnit.MICROS);
        var history = history(service, hostId);
        // Validate the entire chain before resolving; missing history never falls back to today's price.
        current(service, history, now(), CONFLICT, PRICE_CONFLICT);
        var basis = basisAt;
        var price = history.stream().filter(p -> p.effectiveAt(basis)).findFirst()
                .orElseThrow(() -> new CatalogFailure(CONFLICT, PRICE_CONFLICT));
        return new CatalogRate(serviceId, price.getId(), basisAt, price.getUnitPrice(), price.isProrate(), price.isEnabled());
    }

    private List<PriceRevision> history(CatalogService service, UUID hostId) {
        return revisions.historyForServices(hostId, List.of(service.getId()));
    }
    private PriceRevision current(CatalogService service, List<PriceRevision> history, Instant at, HttpStatus status, String message) {
        if (service.getPricingStatus() == PricingStatus.UNCONFIGURED) {
            if (service.getSystemCode() == null || service.isActive() || service.getPriceInitializedAt() != null || !history.isEmpty())
                throw new CatalogFailure(status, message);
            return null;
        }
        if (history.isEmpty() || !Objects.equals(service.getPriceInitializedAt(), history.getFirst().getEffectiveFrom()))
            throw new CatalogFailure(status, message);
        PriceRevision previous = null;
        for (var price : history) {
            if (price.getEffectiveFrom().isBefore(service.getCreatedAt()) || price.getEffectiveFrom().isAfter(at)
                    || (price.getEffectiveTo() != null && !price.getEffectiveTo().isAfter(price.getEffectiveFrom()))
                    || (previous != null && !Objects.equals(previous.getEffectiveTo(), price.getEffectiveFrom())))
                throw new CatalogFailure(status, message);
            previous = price;
        }
        if (previous.getEffectiveTo() != null || !previous.effectiveAt(at)) throw new CatalogFailure(status, message);
        return previous;
    }
    private void chronology(CatalogService service, Instant at) {
        if (at.isBefore(service.getCreatedAt()) || at.isBefore(service.getUpdatedAt())) throw new CatalogFailure(CONFLICT, PRICE_CONFLICT);
    }
    private void checkVersion(CatalogService service, Long version) {
        CatalogInputValidator.version(version);
        if (version != service.getVersion()) throw new CatalogFailure(CONFLICT, STALE);
    }
    private CatalogService find(UUID id, UUID hostId) {
        if (id == null) throw CatalogFailure.validation(Map.of("serviceId", INVALID_DATA));
        return services.findByIdAndHostId(id, hostId).orElseThrow(() -> new CatalogFailure(HttpStatus.NOT_FOUND, CatalogMessages.NOT_FOUND));
    }
    private CatalogService lock(UUID id, UUID hostId) {
        if (id == null) throw CatalogFailure.validation(Map.of("serviceId", INVALID_DATA));
        return services.lockByIdAndHostId(id, hostId).orElseThrow(() -> new CatalogFailure(HttpStatus.NOT_FOUND, CatalogMessages.NOT_FOUND));
    }
    private Instant now() { return clock.instant().truncatedTo(ChronoUnit.MICROS); }
    private Host currentHost() {
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()
                || !(authentication.getPrincipal() instanceof SessionIdentity identity)
                || identity.sessionId() == null || identity.principal() == null || identity.principal().accountId() == null)
            throw new CatalogFailure(UNAUTHORIZED, SESSION_INVALID);
        var principal = identity.principal();
        if (principal.role() != AccountRole.HOST || principal.hostId() == null) throw new CatalogFailure(HttpStatus.FORBIDDEN, CatalogMessages.FORBIDDEN);
        var account = accounts.findById(principal.accountId()).orElseThrow(() -> new CatalogFailure(UNAUTHORIZED, SESSION_INVALID));
        if (!account.canLogin()) throw new CatalogFailure(UNAUTHORIZED, SESSION_INVALID);
        if (account.getRole() != AccountRole.HOST || account.getHostProfile() == null
                || !Objects.equals(account.getHostProfile().getId(), principal.hostId()))
            throw new CatalogFailure(HttpStatus.FORBIDDEN, CatalogMessages.FORBIDDEN);
        return account.getHostProfile();
    }
}
