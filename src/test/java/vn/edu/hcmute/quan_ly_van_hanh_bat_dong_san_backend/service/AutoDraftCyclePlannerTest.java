package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service;

import org.junit.jupiter.api.Test;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.Room;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.RoomTenancy;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl.BillingCycleCalculator;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl.BillingCycleCalculator.CyclePlanResult;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class AutoDraftCyclePlannerTest {

    private static RoomTenancy tenancy(UUID id, String roomName, LocalDate from, LocalDate to) {
        Room room = new Room();
        room.setId(UUID.randomUUID());
        room.setName(roomName);
        return RoomTenancy.builder()
                .id(id)
                .room(room)
                .fromDate(from)
                .toDate(to)
                .build();
    }

    @Test
    void shrinksMonthEndWithoutDriftingAnchorAndHandlesLeapYear() {
        LocalDate jan31 = LocalDate.of(2024, 1, 31);
        LocalDate febEnd = BillingCycleCalculator.computeNextAnchorDate(jan31, 1, 31);
        assertEquals(LocalDate.of(2024, 2, 29), febEnd);

        LocalDate marEnd = BillingCycleCalculator.computeNextAnchorDate(febEnd, 1, 31);
        assertEquals(LocalDate.of(2024, 3, 31), marEnd);

        LocalDate aprEnd = BillingCycleCalculator.computeNextAnchorDate(marEnd, 1, 31);
        assertEquals(LocalDate.of(2024, 4, 30), aprEnd);
    }

    @Test
    void catchesUpMultipleOverdueCyclesInChronologicalOrderAndStopsAtEndDate() {
        RoomTenancy t = tenancy(UUID.randomUUID(), "P101", LocalDate.of(2026, 1, 1), LocalDate.of(2026, 3, 15));
        CyclePlanResult plan = BillingCycleCalculator.planDueCycles(
                LocalDate.of(2026, 1, 1),
                LocalDate.of(2026, 3, 15),
                1,
                1,
                null,
                List.of(t),
                LocalDate.of(2026, 4, 1)
        );

        assertFalse(plan.invalidContractData());
        assertTrue(plan.expiredReached());
        assertEquals(3, plan.dueCycles().size());
        assertEquals(LocalDate.of(2026, 1, 1), plan.dueCycles().get(0).cycleStart());
        assertEquals(LocalDate.of(2026, 2, 1), plan.dueCycles().get(0).cycleEnd());
        assertEquals(LocalDate.of(2026, 2, 1), plan.dueCycles().get(1).cycleStart());
        assertEquals(LocalDate.of(2026, 3, 1), plan.dueCycles().get(1).cycleEnd());
        assertEquals(LocalDate.of(2026, 3, 1), plan.dueCycles().get(2).cycleStart());
        assertEquals(LocalDate.of(2026, 3, 15), plan.dueCycles().get(2).cycleEnd());
    }

    @Test
    void splitsMidCycleRoomTransferIntoTwoSegmentsWithoutChangingCycleAnchor() {
        RoomTenancy oldRoom = tenancy(UUID.randomUUID(), "P101", LocalDate.of(2026, 1, 1), LocalDate.of(2026, 1, 16));
        RoomTenancy newRoom = tenancy(UUID.randomUUID(), "P202", LocalDate.of(2026, 1, 16), null);

        CyclePlanResult plan = BillingCycleCalculator.planDueCycles(
                LocalDate.of(2026, 1, 1),
                LocalDate.of(2026, 12, 31),
                1,
                1,
                null,
                List.of(oldRoom, newRoom),
                LocalDate.of(2026, 2, 1)
        );

        assertEquals(1, plan.dueCycles().size());
        var segments = plan.dueCycles().get(0).segments();
        assertEquals(2, segments.size());
        assertEquals("P101", segments.get(0).roomName());
        assertEquals(LocalDate.of(2026, 1, 1), segments.get(0).fromDate());
        assertEquals(LocalDate.of(2026, 1, 16), segments.get(0).toDate());
        assertEquals(15L, segments.get(0).actualDays());

        assertEquals("P202", segments.get(1).roomName());
        assertEquals(LocalDate.of(2026, 1, 16), segments.get(1).fromDate());
        assertEquals(LocalDate.of(2026, 2, 1), segments.get(1).toDate());
        assertEquals(16L, segments.get(1).actualDays());
    }

    @Test
    void marksInvalidContractDataWithoutThrowing() {
        CyclePlanResult plan = BillingCycleCalculator.planDueCycles(
                LocalDate.of(2026, 5, 1),
                LocalDate.of(2026, 4, 1),
                0,
                1,
                null,
                List.of(),
                LocalDate.of(2026, 6, 1)
        );

        assertTrue(plan.invalidContractData());
        assertTrue(plan.dueCycles().isEmpty());
    }
}
