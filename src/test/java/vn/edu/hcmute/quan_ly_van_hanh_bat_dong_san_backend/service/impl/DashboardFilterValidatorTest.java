package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.DashboardMessages;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.DashboardFilterRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.BadRequestException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.ResourceNotFoundException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.Area;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.Building;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.AreaRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.BuildingRepository;

import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DashboardFilterValidatorTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 5, 15);
    private static final UUID HOST_ID = UUID.randomUUID();

    @Mock private AreaRepository areaRepository;
    @Mock private BuildingRepository buildingRepository;

    private DashboardFilterValidator validator;

    @BeforeEach
    void setUp() {
        validator = new DashboardFilterValidator(areaRepository, buildingRepository);
    }

    @Test
    void defaultsToFirstDayOfMonthThroughToday() {
        var resolved = validator.validateAndResolve(HOST_ID, null, TODAY);
        assertEquals(LocalDate.of(2026, 5, 1), resolved.fromDate());
        assertEquals(TODAY, resolved.toDate());
        assertTrue(resolved.appliedFilter().defaultFilter());
        assertEquals("THIS_MONTH", resolved.appliedFilter().preset());
    }

    @Test
    void resolvesAllSixQuickPresets() {
        assertRange("THIS_MONTH", LocalDate.of(2026, 5, 1), TODAY);
        assertRange("LAST_MONTH", LocalDate.of(2026, 4, 1), LocalDate.of(2026, 4, 30));
        assertRange("LAST_7_DAYS", LocalDate.of(2026, 5, 9), TODAY);
        assertRange("LAST_30_DAYS", LocalDate.of(2026, 4, 16), TODAY);
        assertRange("THIS_QUARTER", LocalDate.of(2026, 4, 1), TODAY);
        assertRange("THIS_YEAR", LocalDate.of(2026, 1, 1), TODAY);
    }

    @Test
    void rejectsMissingFromOrToDate() {
        var exFrom = assertThrows(BadRequestException.class, () ->
                validator.validateAndResolve(HOST_ID, new DashboardFilterRequest(null, "", "2026-05-10", null, null), TODAY));
        assertEquals(DashboardMessages.MISSING_FROM_DATE, exFrom.getMessage());

        var exTo = assertThrows(BadRequestException.class, () ->
                validator.validateAndResolve(HOST_ID, new DashboardFilterRequest(null, "2026-05-01", "", null, null), TODAY));
        assertEquals(DashboardMessages.MISSING_TO_DATE, exTo.getMessage());
    }

    @Test
    void rejectsFromAfterToAndFutureToDateAndRangeOver24Months() {
        var exOrder = assertThrows(BadRequestException.class, () ->
                validator.validateAndResolve(HOST_ID, new DashboardFilterRequest(null, "2026-05-12", "2026-05-10", null, null), TODAY));
        assertEquals(DashboardMessages.INVALID_DATE_ORDER, exOrder.getMessage());

        var exFuture = assertThrows(BadRequestException.class, () ->
                validator.validateAndResolve(HOST_ID, new DashboardFilterRequest(null, "2026-05-01", "2026-05-16", null, null), TODAY));
        assertEquals(DashboardMessages.TO_DATE_IN_FUTURE, exFuture.getMessage());

        var exLong = assertThrows(BadRequestException.class, () ->
                validator.validateAndResolve(HOST_ID, new DashboardFilterRequest(null, "2024-05-14", "2026-05-15", null, null), TODAY));
        assertEquals(DashboardMessages.RANGE_TOO_LONG, exLong.getMessage());

        // Exactly 24 months is allowed
        var exact24 = validator.validateAndResolve(HOST_ID,
                new DashboardFilterRequest(null, "2024-05-15", "2026-05-15", null, null), TODAY);
        assertEquals(LocalDate.of(2024, 5, 15), exact24.fromDate());
    }

    @Test
    void rejectsForeignScopeAndMismatchedAreaBuilding() {
        UUID foreignArea = UUID.randomUUID();
        when(areaRepository.findByIdAndHostId(foreignArea, HOST_ID)).thenReturn(Optional.empty());

        var exScope = assertThrows(ResourceNotFoundException.class, () ->
                validator.validateAndResolve(HOST_ID, new DashboardFilterRequest(null, null, null, foreignArea, null), TODAY));
        assertEquals(DashboardMessages.INVALID_SCOPE, exScope.getMessage());

        UUID area1Id = UUID.randomUUID();
        UUID area2Id = UUID.randomUUID();
        UUID buildingId = UUID.randomUUID();
        Area area1 = new Area();
        area1.setId(area1Id);
        area1.setName("Khu A");
        Area area2 = new Area();
        area2.setId(area2Id);
        area2.setName("Khu B");
        Building building = new Building();
        building.setId(buildingId);
        building.setName("Tòa B1");
        building.setArea(area2);

        when(areaRepository.findByIdAndHostId(area1Id, HOST_ID)).thenReturn(Optional.of(area1));
        when(buildingRepository.findByIdAndArea_Host_Id(buildingId, HOST_ID)).thenReturn(Optional.of(building));

        var exMismatch = assertThrows(BadRequestException.class, () ->
                validator.validateAndResolve(HOST_ID, new DashboardFilterRequest(null, null, null, area1Id, buildingId), TODAY));
        assertEquals(DashboardMessages.BUILDING_NOT_IN_AREA, exMismatch.getMessage());
    }

    private void assertRange(String preset, LocalDate expectedFrom, LocalDate expectedTo) {
        var resolved = validator.validateAndResolve(HOST_ID,
                new DashboardFilterRequest(preset, null, null, null, null), TODAY);
        assertEquals(expectedFrom, resolved.fromDate());
        assertEquals(expectedTo, resolved.toDate());
    }
}
