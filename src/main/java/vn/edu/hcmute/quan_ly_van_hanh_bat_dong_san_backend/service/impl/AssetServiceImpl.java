package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl;

import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Isolation;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AccountRole;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AssetState;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.AssetFailure;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.Asset;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.AssetPlacement;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.Host;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.AssetSearchQuery;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.SessionIdentity;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.AssetService;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.validation.AssetInputValidator;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import java.util.LinkedHashMap;
import java.util.stream.Collectors;
import java.util.Locale;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AssetMessages.*;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AssetServiceImpl implements AssetService {
    private final AssetRepository assets;
    private final AssetConditionRecordRepository records;
    private final AccountRepository accounts;
    private final AssetPlacementRepository placements;
    private final RoomRepository rooms;
    private final Clock clock;

    @Override public PageResponse<AssetResponse> listAssets(AssetSearchQuery query) {
        Host host = currentHost();
        query = AssetInputValidator.search(query);
        var pageable = PageRequest.of(query.page(), query.size(), Sort.by(
                Sort.Order.desc("createdAt"), Sort.Order.asc("id")));
        // Preserve the API contract for valid pages beyond JPA's int offset range.
        if (pageable.getOffset() > Integer.MAX_VALUE) {
            String pattern = query.q() == null ? null : pattern(query.q());
            long total = pattern == null ? assets.countByHostId(host.getId()) : assets.countSearch(host.getId(), pattern);
            List<Asset> content = pageable.getOffset() >= total ? List.of()
                    : assets.largeOffsetWindow(host.getId(), pattern, query.size(), pageable.getOffset());
            return responses(new PageImpl<>(content, pageable, total), host.getId());
        }
        var page = query.q() == null ? assets.findAllByHostId(host.getId(), pageable)
                : assets.search(host.getId(), pattern(query.q()), pageable);
        return responses(page, host.getId());
    }

    @Override public AssetResponse getAsset(UUID assetId) {
        UUID hostId = currentHost().getId();
        var asset = assets.findByIdAndHostId(assetId, hostId)
                .orElseThrow(() -> new AssetFailure(HttpStatus.NOT_FOUND, NOT_FOUND));
        return response(asset, hostId, now());
    }

    @Override @Transactional(rollbackFor = Exception.class)
    public AssetResponse createAsset(CreateAssetRequest request) {
        Host host = currentHost();
        var input = AssetInputValidator.info(request.name(), request.purchaseValue(), null);
        var now = now();
        var asset = assets.save(new Asset(host, input.name(), input.value(), now));
        records.save(asset.recordCondition(AssetState.GOOD, null, host.getAccount(), now));
        return AssetResponse.from(asset);
    }

    @Override @Transactional(rollbackFor = Exception.class)
    public AssetResponse updateAsset(UUID assetId, UpdateAssetRequest request) {
        UUID hostId = currentHost().getId();
        Asset asset = lockAsset(assetId, hostId);
        var input = AssetInputValidator.info(request.name(), request.purchaseValue(), request.note());
        var at = now();
        validateChronology(asset, hostId, at);
        asset.update(input.name(), input.value(), input.note(), at);
        return response(asset, hostId, at);
    }

    @Override @Transactional(rollbackFor = Exception.class)
    public AssetConditionRecordResponse recordCondition(UUID assetId, RecordAssetConditionRequest request) {
        Host host = currentHost();
        Asset asset = lockAsset(assetId, host.getId());
        String note = AssetInputValidator.inspection(request.condition(), request.note());
        var at = now();
        validateChronology(asset, host.getId(), at);
        var placement = placements.effective(assetId, host.getId(), at).orElse(null);
        var record = records.save(asset.recordCondition(request.condition(), note, host.getAccount(), at, placement));
        return AssetConditionRecordResponse.from(record);
    }

    @Override @Transactional(rollbackFor = Exception.class)
    public AssetPlacementResponse assignAsset(UUID assetId, AssignAssetPlacementRequest request) {
        UUID hostId = currentHost().getId();
        Asset asset = lockAsset(assetId, hostId);
        validatePlacementRequest(request == null ? null : request.roomId(), null, false);
        var room = rooms.findByIdAndHostId(request.roomId(), hostId)
                .orElseThrow(() -> new AssetFailure(HttpStatus.NOT_FOUND, ROOM_NOT_FOUND));
        var at = now();
        validateChronology(asset, hostId, at);
        if (placements.effective(assetId, hostId, at).isPresent())
            throw new AssetFailure(HttpStatus.CONFLICT, ALREADY_PLACED);
        if (placements.countOverlappingOpenInterval(assetId, hostId, at, null) != 0)
            throw new AssetFailure(HttpStatus.CONFLICT, PLACEMENT_TIME_INVALID);
        return AssetPlacementResponse.from(placements.save(
                new AssetPlacement(asset, room, at)));
    }

    @Override @Transactional(rollbackFor = Exception.class)
    public AssetPlacementResponse transferAsset(UUID assetId, TransferAssetRequest request) {
        UUID hostId = currentHost().getId();
        Asset asset = lockAsset(assetId, hostId);
        validatePlacementRequest(request == null ? null : request.roomId(),
                request == null ? null : request.sourcePlacementId(), true);
        var at = now();
        validateChronology(asset, hostId, at);
        var source = placements.effective(assetId, hostId, at)
                .filter(p -> p.getToAt() == null && p.getId().equals(request.sourcePlacementId()))
                .orElseThrow(() -> new AssetFailure(HttpStatus.CONFLICT, SOURCE_CHANGED));
        rooms.findByIdAndHostId(source.getRoom().getId(), hostId)
                .orElseThrow(() -> new AssetFailure(HttpStatus.CONFLICT, SOURCE_CHANGED));
        var target = rooms.findByIdAndHostId(request.roomId(), hostId)
                .orElseThrow(() -> new AssetFailure(HttpStatus.NOT_FOUND, ROOM_NOT_FOUND));
        if (source.getRoom().getId().equals(target.getId()))
            throw new AssetFailure(HttpStatus.CONFLICT, SAME_ROOM);
        Instant lastInspection = records.latestAtPlacement(source.getId(), assetId, hostId);
        if (!at.isAfter(source.getFromAt()) || (lastInspection != null && !at.isAfter(lastInspection))
                || placements.countOverlappingOpenInterval(assetId, hostId, at, source.getId()) != 0)
            throw new AssetFailure(HttpStatus.CONFLICT, PLACEMENT_TIME_INVALID);
        source.end(at);
        // Hibernate inserts precede updates; flush the closed interval before opening the next one.
        placements.flush();
        return AssetPlacementResponse.from(placements.save(
                new AssetPlacement(asset, target, at)));
    }

    @Override @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public AssetHistoryResponse history(UUID assetId) {
        UUID hostId = currentHost().getId();
        assets.findByIdAndHostId(assetId, hostId)
                .orElseThrow(() -> new AssetFailure(HttpStatus.NOT_FOUND, NOT_FOUND));
        return new AssetHistoryResponse(assetId,
                placements.history(assetId, hostId).stream().map(AssetPlacementResponse::from).toList(),
                records.history(assetId, hostId).stream().map(AssetConditionHistoryItemResponse::from).toList());
    }

    private Instant now() { return clock.instant().truncatedTo(ChronoUnit.MICROS); }

    private void validateChronology(Asset asset, UUID hostId, Instant at) {
        Instant latestRecord = records.latestRecordedAt(asset.getId(), hostId);
        Instant latestStart = placements.latestStart(asset.getId(), hostId);
        Instant latestEnd = placements.latestEnd(asset.getId(), hostId);
        for (Instant boundary : new Instant[]{asset.getCreatedAt(), asset.getUpdatedAt(), latestRecord, latestStart, latestEnd})
            if (boundary != null && at.isBefore(boundary))
                throw new AssetFailure(HttpStatus.CONFLICT, PLACEMENT_TIME_INVALID);
    }

    private static void validatePlacementRequest(UUID roomId, UUID sourceId, boolean transfer) {
        Map<String, String> fields = new LinkedHashMap<>();
        if (roomId == null) fields.put("roomId", ROOM_REQUIRED);
        if (transfer && sourceId == null) fields.put("sourcePlacementId", SOURCE_REQUIRED);
        if (!fields.isEmpty()) throw AssetFailure.validation(fields);
    }

    private AssetResponse response(Asset asset, UUID hostId, Instant at) {
        return AssetResponse.from(asset, placements.effective(asset.getId(), hostId, at)
                .map(AssetPlacementResponse::from).orElse(null));
    }

    private PageResponse<AssetResponse> responses(Page<Asset> page, UUID hostId) {
        var ids = page.getContent().stream().map(Asset::getId).toList();
        Map<UUID, AssetPlacementResponse> current = ids.isEmpty() ? Map.of() :
                placements.effectiveForAssets(ids, hostId, now()).stream()
                        .collect(Collectors.toMap(p -> p.getAsset().getId(), AssetPlacementResponse::from));
        return PageResponse.from(page.map(a -> AssetResponse.from(a, current.get(a.getId()))));
    }

    private Asset lockAsset(UUID assetId, UUID hostId) {
        return assets.lockByIdAndHostId(assetId, hostId)
                .orElseThrow(() -> new AssetFailure(HttpStatus.NOT_FOUND, NOT_FOUND));
    }

    private Host currentHost() {
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()
                || !(authentication.getPrincipal() instanceof SessionIdentity identity)
                || identity.sessionId() == null || identity.principal() == null || identity.principal().accountId() == null)
            throw new AssetFailure(HttpStatus.UNAUTHORIZED, SESSION_INVALID);
        var principal = identity.principal();
        if (principal.role() != AccountRole.HOST || principal.hostId() == null)
            throw new AssetFailure(HttpStatus.FORBIDDEN, FORBIDDEN);
        var account = accounts.findById(principal.accountId())
                .orElseThrow(() -> new AssetFailure(HttpStatus.UNAUTHORIZED, SESSION_INVALID));
        if (!account.canLogin()) throw new AssetFailure(HttpStatus.UNAUTHORIZED, SESSION_INVALID);
        if (account.getRole() != AccountRole.HOST || account.getHostProfile() == null
                || !Objects.equals(account.getHostProfile().getId(), principal.hostId()))
            throw new AssetFailure(HttpStatus.FORBIDDEN, FORBIDDEN);
        return account.getHostProfile();
    }

    private static String pattern(String q) {
        return "%" + q.toLowerCase(Locale.ROOT).replace("!", "!!").replace("%", "!%")
                .replace("_", "!_") + "%";
    }
}
