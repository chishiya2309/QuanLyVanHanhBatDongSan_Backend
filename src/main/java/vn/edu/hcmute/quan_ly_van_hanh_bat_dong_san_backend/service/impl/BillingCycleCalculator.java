package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl;

import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.BillingScheduleResponses.CycleSegmentResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.RoomTenancy;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

/**
 * Shared pure-logic billing cycle calculator for UC54 and UC55.
 */
public final class BillingCycleCalculator {

    private BillingCycleCalculator() {}

    public record CycleSegment(
            UUID tenancyId,
            UUID roomId,
            String roomName,
            LocalDate fromDate,
            LocalDate toDate,
            long actualDays
    ) {}

    public record DueCycle(
            LocalDate cycleStart,
            LocalDate cycleEnd,
            List<CycleSegment> segments
    ) {}

    public static LocalDate computeNextAnchorDate(LocalDate fromDate, int cycleMonths, int anchorDay) {
        YearMonth targetMonth = YearMonth.from(fromDate).plusMonths(cycleMonths);
        int clampedDay = Math.min(anchorDay, targetMonth.lengthOfMonth());
        return targetMonth.atDay(clampedDay);
    }

    public static List<CycleSegmentResponse> buildCycleSegments(
            List<RoomTenancy> tenancies,
            LocalDate cycleStart,
            LocalDate cycleEnd
    ) {
        return buildSegments(tenancies, cycleStart, cycleEnd).stream()
                .map(s -> new CycleSegmentResponse(s.roomId(), s.roomName(), s.fromDate(), s.toDate(), s.actualDays()))
                .toList();
    }

    public static List<CycleSegment> buildSegments(
            List<RoomTenancy> tenancies,
            LocalDate cycleStart,
            LocalDate cycleEnd
    ) {
        if (tenancies == null || tenancies.isEmpty()) {
            return Collections.emptyList();
        }
        List<CycleSegment> segments = new ArrayList<>();
        for (RoomTenancy tenancy : tenancies) {
            LocalDate tStart = tenancy.getFromDate();
            LocalDate tEnd = tenancy.getToDate() != null ? tenancy.getToDate() : cycleEnd;
            if (tStart == null || !tEnd.isAfter(cycleStart) || !tStart.isBefore(cycleEnd)) {
                continue;
            }
            LocalDate segStart = tStart.isAfter(cycleStart) ? tStart : cycleStart;
            LocalDate segEnd = tEnd.isBefore(cycleEnd) ? tEnd : cycleEnd;
            if (segEnd.isAfter(segStart)) {
                long days = ChronoUnit.DAYS.between(segStart, segEnd);
                UUID rId = tenancy.getRoom() != null ? tenancy.getRoom().getId() : null;
                String rName = tenancy.getRoom() != null ? tenancy.getRoom().getName() : null;
                segments.add(new CycleSegment(tenancy.getId(), rId, rName, segStart, segEnd, days));
            }
        }
        return segments;
    }

    public record CyclePlanResult(
            List<DueCycle> dueCycles,
            boolean expiredReached,
            boolean invalidContractData
    ) {}

    /**
     * Plans all due/overdue billing cycles up to runDate (inclusive catch-up) starting after lastBilledCycleEnd.
     */
    public static CyclePlanResult planDueCycles(
            LocalDate startDate,
            LocalDate endDate,
            Integer cycleMonths,
            Integer billingAnchor,
            LocalDate lastBilledCycleEnd,
            List<RoomTenancy> tenancies,
            LocalDate runDate
    ) {
        if (startDate == null || cycleMonths == null || cycleMonths <= 0
                || (endDate != null && endDate.isBefore(startDate))) {
            return new CyclePlanResult(List.of(), false, true);
        }

        int effectiveAnchor = (billingAnchor != null && billingAnchor >= 1 && billingAnchor <= 31)
                ? billingAnchor : startDate.getDayOfMonth();

        LocalDate cursorStart = lastBilledCycleEnd != null ? lastBilledCycleEnd : startDate;
        List<DueCycle> cycles = new ArrayList<>();
        boolean expiredReached = false;

        // Guard against infinite loops on malformed dates
        int safetyLimit = 120;
        while (safetyLimit-- > 0) {
            if (endDate != null && !cursorStart.isBefore(endDate)) {
                expiredReached = true;
                break;
            }
            LocalDate cursorEnd = computeNextAnchorDate(cursorStart, cycleMonths, effectiveAnchor);
            if (!cursorEnd.isAfter(cursorStart)) {
                break;
            }
            if (endDate != null && cursorEnd.isAfter(endDate)) {
                cursorEnd = endDate;
            }
            // Contract is due when runDate >= expectedClosingDate (cursorEnd)
            if (runDate.isBefore(cursorEnd)) {
                break;
            }
            List<CycleSegment> segments = buildSegments(tenancies, cursorStart, cursorEnd);
            cycles.add(new DueCycle(cursorStart, cursorEnd, segments));
            cursorStart = cursorEnd;
        }

        return new CyclePlanResult(cycles, expiredReached, false);
    }
}
