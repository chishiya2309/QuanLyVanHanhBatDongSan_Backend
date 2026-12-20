package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl;

import org.junit.jupiter.api.Test;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.OccupancyReportRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.OccupancyReportRepository.RoomRow;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl.DashboardRoomSnapshotAggregator.TimeBucket;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class RoomSnapshotBoundaryTest {
    private final OccupancyReportRepository repository = mock(OccupancyReportRepository.class);
    private final DashboardRoomSnapshotAggregator aggregator = new DashboardRoomSnapshotAggregator(repository);
    private final UUID host = UUID.randomUUID();
    private final Instant now = Instant.parse("2026-10-15T08:00:00Z");
    private final LocalDate today = LocalDate.parse("2026-10-15");

    private RoomRow room(boolean active, boolean maintenance) {
        var row = mock(RoomRow.class);
        when(row.getRoomId()).thenReturn(UUID.randomUUID());
        when(row.getAreaId()).thenReturn(UUID.randomUUID());
        when(row.getBuildingId()).thenReturn(UUID.randomUUID());
        when(row.getCreatedAt()).thenReturn(Instant.EPOCH);
        when(row.getAreaActive()).thenReturn(active);
        when(row.getBuildingActive()).thenReturn(true);
        when(row.getMaintenance()).thenReturn(maintenance);
        return row;
    }

    private TimeBucket bucket(LocalDate date) {
        return new TimeBucket(date.toString(), date.toString(), date, date, false);
    }

    @Test
    void noRoomsProducesZeroInsteadOfAnUndefinedRate() {
        var status = aggregator.computeRoomStatusAt(host, null, null, today, today, now, 7);
        assertEquals(0, status.data().totalActiveRooms());
        var points = aggregator.computeOccupancySeries(host, null, null, List.of(bucket(today)), today, now);
        assertEquals(new BigDecimal("0.00"), points.data().getFirst().occupancyRate());
    }

    @Test
    void inactiveAreasExcludedAndMaintenancePrecedesReservation() {
        var vacant = room(true, false);
        var reserved = room(true, false);
        var maintenance = room(true, true);
        var inactive = room(false, false);
        when(repository.rooms(host, null, null)).thenReturn(List.of(vacant, reserved, maintenance, inactive));
        var reservedIds = List.of(reserved.getRoomId(), maintenance.getRoomId());
        when(repository.reservedRooms(anyCollection(), eq(host)))
                .thenReturn(reservedIds);
        var status = aggregator.computeRoomStatusAt(host, null, null, today, today, now, 7).data();
        assertEquals(3, status.totalActiveRooms());
        assertEquals(1, status.maintenanceRooms());
        assertEquals(1, status.reservedRooms());
        assertEquals(1, status.vacantRooms());
        var series = aggregator.computeOccupancySeries(host, null, null, List.of(bucket(today)), today, now);
        assertEquals(3, series.data().getFirst().activeRooms());
    }

    @Test
    void missingHistoricalEventsMustNotBeReportedAsVacant() {
        var existing = room(true, false);
        when(repository.rooms(host, null, null)).thenReturn(List.of(existing));
        var yesterday = today.minusDays(1);
        assertNull(aggregator.computeRoomStatusAt(host, null, null, yesterday, today, now, 7).data());
        assertNull(aggregator.computeOccupancySeries(host, null, null, List.of(bucket(yesterday)), today, now).data());
        when(existing.getCreatedAt()).thenReturn(now);
        assertEquals(0, aggregator.computeRoomStatusAt(host, null, null, yesterday, today, now, 7)
                .data().totalActiveRooms());
    }
}
