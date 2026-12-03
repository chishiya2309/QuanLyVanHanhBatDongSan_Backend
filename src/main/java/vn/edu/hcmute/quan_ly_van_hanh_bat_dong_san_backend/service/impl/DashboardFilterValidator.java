package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.DashboardMessages;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.DashboardFilterRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.DashboardFilterRequest.Preset;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.DashboardAppliedFilter;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.BadRequestException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.ResourceNotFoundException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.Area;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.Building;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.AreaRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.BuildingRepository;

import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.Locale;
import java.util.UUID;

@Component
@RequiredArgsConstructor
class DashboardFilterValidator {

    static final ZoneId REPORT_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    private final AreaRepository areaRepository;
    private final BuildingRepository buildingRepository;

    record ResolvedFilter(
            LocalDate fromDate,
            LocalDate toDate,
            Instant startInstant,
            Instant endExclusiveInstant,
            UUID areaId,
            UUID buildingId,
            DashboardAppliedFilter appliedFilter
    ) {
        String cacheKey(UUID hostId, LocalDate today) {
            return hostId + ":" + today + ":" + fromDate + ":" + toDate + ":" + areaId + ":" + buildingId;
        }
    }

    ResolvedFilter validateAndResolve(UUID hostId, DashboardFilterRequest raw, LocalDate today) {
        DashboardFilterRequest req = raw == null
                ? new DashboardFilterRequest(null, null, null, null, null)
                : raw;

        DateRange range = resolveDateRange(req, today);
        ScopeResolution scope = resolveScope(hostId, req.areaId(), req.buildingId());

        boolean isDefault = range.defaultFilter() && scope.areaId() == null && scope.buildingId() == null;
        DashboardAppliedFilter applied = new DashboardAppliedFilter(
                range.fromDate(),
                range.toDate(),
                range.presetName(),
                scope.areaId(),
                scope.areaName(),
                scope.areaActive(),
                scope.buildingId(),
                scope.buildingName(),
                scope.buildingActive(),
                isDefault
        );

        return new ResolvedFilter(
                range.fromDate(),
                range.toDate(),
                range.fromDate().atStartOfDay(REPORT_ZONE).toInstant(),
                range.toDate().plusDays(1).atStartOfDay(REPORT_ZONE).toInstant(),
                scope.areaId(),
                scope.buildingId(),
                applied
        );
    }

    void validateOptionalArea(UUID hostId, UUID areaId) {
        if (areaId == null) {
            return;
        }
        areaRepository.findByIdAndHostId(areaId, hostId)
                .orElseThrow(() -> new ResourceNotFoundException(DashboardMessages.INVALID_SCOPE));
    }

    private DateRange resolveDateRange(DashboardFilterRequest req, LocalDate today) {
        boolean hasPreset = hasText(req.preset());
        boolean hasFrom = req.fromDate() != null;
        boolean hasTo = req.toDate() != null;
        boolean fromText = hasText(req.fromDate());
        boolean toText = hasText(req.toDate());

        if (!hasPreset && !hasFrom && !hasTo) {
            return new DateRange(today.withDayOfMonth(1), today, Preset.THIS_MONTH.name(), true);
        }

        if (hasPreset && !fromText && !toText) {
            Preset preset = parsePreset(req.preset());
            return switch (preset) {
                case THIS_MONTH -> new DateRange(today.withDayOfMonth(1), today, preset.name(), true);
                case LAST_MONTH -> {
                    YearMonth prev = YearMonth.from(today).minusMonths(1);
                    yield new DateRange(prev.atDay(1), prev.atEndOfMonth(), preset.name(), false);
                }
                case LAST_7_DAYS -> new DateRange(today.minusDays(6), today, preset.name(), false);
                case LAST_30_DAYS -> new DateRange(today.minusDays(29), today, preset.name(), false);
                case THIS_QUARTER -> {
                    int quarterStartMonth = ((today.getMonthValue() - 1) / 3) * 3 + 1;
                    yield new DateRange(LocalDate.of(today.getYear(), quarterStartMonth, 1), today, preset.name(), false);
                }
                case THIS_YEAR -> new DateRange(LocalDate.of(today.getYear(), 1, 1), today, preset.name(), false);
            };
        }

        if (!fromText) {
            throw new BadRequestException(DashboardMessages.MISSING_FROM_DATE);
        }
        if (!toText) {
            throw new BadRequestException(DashboardMessages.MISSING_TO_DATE);
        }

        LocalDate from = parseIsoDate(req.fromDate());
        LocalDate to = parseIsoDate(req.toDate());

        if (from.isAfter(to)) {
            throw new BadRequestException(DashboardMessages.INVALID_DATE_ORDER);
        }
        if (to.isAfter(today)) {
            throw new BadRequestException(DashboardMessages.TO_DATE_IN_FUTURE);
        }
        if (to.isAfter(from.plusMonths(24))) {
            throw new BadRequestException(DashboardMessages.RANGE_TOO_LONG);
        }
        return new DateRange(from, to, null, false);
    }

    private ScopeResolution resolveScope(UUID hostId, UUID areaId, UUID buildingId) {
        Area area = null;
        Building building = null;

        if (areaId != null) {
            area = areaRepository.findByIdAndHostId(areaId, hostId)
                    .orElseThrow(() -> new ResourceNotFoundException(DashboardMessages.INVALID_SCOPE));
        }
        if (buildingId != null) {
            building = buildingRepository.findByIdAndArea_Host_Id(buildingId, hostId)
                    .orElseThrow(() -> new ResourceNotFoundException(DashboardMessages.INVALID_SCOPE));
        }
        if (area != null && building != null && !building.getArea().getId().equals(area.getId())) {
            throw new BadRequestException(DashboardMessages.BUILDING_NOT_IN_AREA);
        }

        UUID resolvedAreaId = area != null ? area.getId() : (building != null ? building.getArea().getId() : null);
        String areaName = area != null ? area.getName() : (building != null ? building.getArea().getName() : null);
        Boolean areaActive = area != null ? area.getActive() : (building != null ? building.getArea().getActive() : null);

        return new ScopeResolution(
                resolvedAreaId,
                areaName,
                areaActive,
                building != null ? building.getId() : null,
                building != null ? building.getName() : null,
                building != null ? building.getActive() : null
        );
    }

    private static Preset parsePreset(String raw) {
        try {
            return Preset.valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new BadRequestException(DashboardMessages.INVALID_PRESET);
        }
    }

    private static LocalDate parseIsoDate(String value) {
        String trimmed = value.trim();
        if (!trimmed.matches("[0-9]{4}-[0-9]{2}-[0-9]{2}")) {
            throw new BadRequestException(DashboardMessages.INVALID_DATE_FORMAT);
        }
        try {
            return LocalDate.parse(trimmed);
        } catch (DateTimeParseException ex) {
            throw new BadRequestException(DashboardMessages.INVALID_DATE_FORMAT);
        }
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }

    private record DateRange(LocalDate fromDate, LocalDate toDate, String presetName, boolean defaultFilter) {}

    private record ScopeResolution(
            UUID areaId,
            String areaName,
            Boolean areaActive,
            UUID buildingId,
            String buildingName,
            Boolean buildingActive
    ) {}
}
