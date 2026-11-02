package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl;

import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AccountRole;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AssetState;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.AssetFailure;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.Asset;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.Host;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.AssetSearchQuery;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.SessionIdentity;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.AssetService;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.validation.AssetInputValidator;
import java.time.Clock;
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
            List<AssetResponse> content = pageable.getOffset() >= total ? List.of()
                    : assets.largeOffsetWindow(host.getId(), pattern, query.size(), pageable.getOffset()).stream()
                            .map(AssetResponse::from).toList();
            return PageResponse.from(new PageImpl<>(content, pageable, total));
        }
        var page = query.q() == null ? assets.findAllByHostId(host.getId(), pageable)
                : assets.search(host.getId(), pattern(query.q()), pageable);
        return PageResponse.from(page.map(AssetResponse::from));
    }

    @Override public AssetResponse getAsset(UUID assetId) {
        UUID hostId = currentHost().getId();
        return AssetResponse.from(assets.findByIdAndHostId(assetId, hostId)
                .orElseThrow(() -> new AssetFailure(HttpStatus.NOT_FOUND, NOT_FOUND)));
    }

    @Override @Transactional(rollbackFor = Exception.class)
    public AssetResponse createAsset(CreateAssetRequest request) {
        Host host = currentHost();
        var input = AssetInputValidator.info(request.name(), request.purchaseValue(), null);
        var now = clock.instant();
        var asset = assets.save(new Asset(host, input.name(), input.value(), now));
        records.save(asset.recordCondition(AssetState.GOOD, null, host.getAccount(), now));
        return AssetResponse.from(asset);
    }

    @Override @Transactional(rollbackFor = Exception.class)
    public AssetResponse updateAsset(UUID assetId, UpdateAssetRequest request) {
        Asset asset = lockAsset(assetId, currentHost().getId());
        var input = AssetInputValidator.info(request.name(), request.purchaseValue(), request.note());
        asset.update(input.name(), input.value(), input.note(), clock.instant());
        return AssetResponse.from(asset);
    }

    @Override @Transactional(rollbackFor = Exception.class)
    public AssetConditionRecordResponse recordCondition(UUID assetId, RecordAssetConditionRequest request) {
        Host host = currentHost();
        Asset asset = lockAsset(assetId, host.getId());
        String note = AssetInputValidator.inspection(request.condition(), request.note());
        var record = records.save(asset.recordCondition(request.condition(), note, host.getAccount(), clock.instant()));
        return AssetConditionRecordResponse.from(record);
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
