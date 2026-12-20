package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl;

import org.junit.jupiter.api.*;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.Principal;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.SessionIdentity;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.PackageLimitService;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.RoomOccupancyChecker;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.AdditionalAnswers.returnsFirstArg;

class PropertyHostServicesTest {
    private final UUID hostId = UUID.randomUUID();
    private final Host host = mock(Host.class);
    private final Area area = Area.builder().id(UUID.randomUUID()).host(host).name("West").build();
    private final Building building = Building.builder().id(UUID.randomUUID()).area(area).name("B").build();
    private final Floor floor = Floor.builder().id(UUID.randomUUID()).level(1).building(building).build();
    private final Room room = Room.builder().id(UUID.randomUUID()).floor(floor).code("101").build();

    private final AreaRepository areas = mock(AreaRepository.class);
    private final BuildingRepository buildings = mock(BuildingRepository.class);
    private final HostRepository hosts = mock(HostRepository.class);
    private final AccountRepository accounts = mock(AccountRepository.class);
    private final PackageLimitService limits = mock(PackageLimitService.class);
    private final RoomRepository rooms = mock(RoomRepository.class);
    private final FloorRepository floors = mock(FloorRepository.class);
    private final RoomOccupancyChecker occupancy = mock(RoomOccupancyChecker.class);
    private final AreaServiceImpl areaService = new AreaServiceImpl(areas, hosts, accounts);
    private final BuildingServiceImpl buildingService = new BuildingServiceImpl(buildings, areas, hosts, accounts, limits);
    private final RoomQueryServiceImpl query = new RoomQueryServiceImpl(rooms, floors, buildings, areas,
            mock(RoomStateRecordRepository.class), occupancy);

    @BeforeEach
    void setUp() {
        signIn(hostId);
        when(hosts.findById(hostId)).thenReturn(Optional.of(host));
        when(hosts.findByIdForUpdate(hostId)).thenReturn(Optional.of(host));
        when(areas.findByIdAndHostId(area.getId(), hostId)).thenReturn(Optional.of(area));
        when(buildings.findByIdAndArea_Host_Id(building.getId(), hostId)).thenReturn(Optional.of(building));
        when(floors.findByIdAndBuilding_Area_Host_Id(floor.getId(), hostId)).thenReturn(Optional.of(floor));
        when(areas.save(any(Area.class))).thenAnswer(returnsFirstArg());
        when(buildings.save(any(Building.class))).thenAnswer(returnsFirstArg());
    }

    private void signIn(UUID id) {
        var principal = new Principal(UUID.randomUUID(), null, id, null);
        var identity = new SessionIdentity(UUID.randomUUID(), principal, "host");
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(identity, null));
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void hostScopeRequiredEvenForReads() {
        clear();
        assertDenied();
        signIn(null);
        assertDenied();
        verifyNoInteractions(areas, buildings, rooms);
    }

    private void assertDenied() {
        assertThrows(AuthFailure.class, areaService::getAreasByCurrentHost);
        assertThrows(AuthFailure.class, buildingService::getBuildingsByCurrentHost);
        assertThrows(AuthFailure.class, () -> query.searchRooms(null));
    }

    @Test
    void areaNormalizesOptionalTextAndRecordsOnlyRealTransitions() {
        var create = mock(CreateAreaRequest.class);
        when(create.getName()).thenReturn(" North ");
        when(create.getDescription()).thenReturn("  ");
        var result = areaService.createArea(create);
        assertEquals("North", result.getName());
        assertNull(result.getDescription());

        var edit = mock(UpdateAreaRequest.class);
        when(edit.getName()).thenReturn(" East ");
        when(edit.getDescription()).thenReturn(" New ");
        assertEquals("New", areaService.updateArea(area.getId(), edit).getDescription());
        when(areas.findAllByHostIdOrderByCreatedAtDesc(hostId)).thenReturn(List.of(area));
        assertEquals("East", areaService.getAreasByCurrentHost().getFirst().getName());

        areaService.deactivateArea(area.getId());
        assertFalse(area.getActive());
        assertThrows(ConflictException.class, () -> areaService.deactivateArea(area.getId()));
        areaService.reactivateArea(area.getId());
        assertTrue(area.getActive());
        assertThrows(ConflictException.class, () -> areaService.reactivateArea(area.getId()));
        assertEquals(2, area.getActivityRecords().size());
    }

    @Test
    void buildingMustUseActiveAreaAndCheckHostLimit() {
        when(areas.findAllByHostIdAndActiveTrueOrderByCreatedAtDesc(hostId)).thenReturn(List.of(area));
        assertEquals(area.getId(), buildingService.getActiveAreasForBuildingCreation().getFirst().getId());
        var create = mock(CreateBuildingRequest.class);
        when(create.getAreaId()).thenReturn(area.getId());
        when(create.getName()).thenReturn(" A ");
        when(create.getAddress()).thenReturn(" Road ");
        when(buildings.countByArea_Host_Id(hostId)).thenReturn(3L);
        assertEquals("A", buildingService.createBuilding(create).getName());
        verify(limits).validateCanCreateBuilding(host, 3L);
        area.deactivate();
        assertThrows(ConflictException.class, () -> buildingService.createBuilding(create));
        verify(buildings).save(any(Building.class));
    }

    @Test
    void buildingUpdateAndMoveRespectOwnershipAndActiveState() {
        UUID id = building.getId();
        var edit = mock(UpdateBuildingRequest.class);
        when(edit.getName()).thenReturn(" Block ");
        when(edit.getAddress()).thenReturn(" Street ");
        assertEquals("Street", buildingService.updateBuildingInfo(id, edit).getAddress());
        assertEquals("Block", buildingService.getBuildingDetail(id).getName());
        when(buildings.findAllByArea_Host_IdOrderByCreatedAtDesc(hostId)).thenReturn(List.of(building));
        assertEquals(id, buildingService.getBuildingsByCurrentHost().getFirst().getId());

        var move = mock(ChangeBuildingAreaRequest.class);
        var target = Area.builder().id(UUID.randomUUID()).active(false).host(host).build();
        when(move.getTargetAreaId()).thenReturn(target.getId());
        assertThrows(ResourceNotFoundException.class, () -> buildingService.changeBuildingArea(id, move));
        when(areas.findByIdAndHostId(target.getId(), hostId)).thenReturn(Optional.of(target));
        assertThrows(ConflictException.class, () -> buildingService.changeBuildingArea(id, move));
        target.activate();
        assertEquals(target.getId(), buildingService.changeBuildingArea(id, move).getAreaId());
        assertThrows(ConflictException.class, () -> buildingService.changeBuildingArea(id, move));
    }

    @Test
    void repeatedBuildingTransitionsAreRejected() {
        UUID id = building.getId();
        assertFalse(buildingService.deactivateBuilding(id).getActive());
        assertThrows(ConflictException.class, () -> buildingService.deactivateBuilding(id));
        assertTrue(buildingService.reactivateBuilding(id).getActive());
        assertThrows(ConflictException.class, () -> buildingService.reactivateBuilding(id));
        assertEquals(2, building.getActivityRecords().size());
    }

    @Test
    void searchesNormalizeAndApplyDynamicStatus() {
        var filter = mock(RoomFilterRequest.class);
        when(filter.getAreaId()).thenReturn(area.getId());
        when(filter.getBuildingId()).thenReturn(building.getId());
        when(filter.getFloorId()).thenReturn(floor.getId());
        when(filter.getKeyword()).thenReturn(" 101 ");
        when(rooms.searchRooms(hostId, area.getId(), building.getId(), floor.getId(), "101")).thenReturn(List.of(room));
        assertEquals(RoomStatus.VACANT, query.searchRooms(filter).getFirst().getStatus());
        when(filter.getStatus()).thenReturn(" reserved ");
        assertTrue(query.searchRooms(filter).isEmpty());
        when(occupancy.hasActiveReservation(room.getId())).thenReturn(true);
        assertEquals(RoomStatus.RESERVED, query.searchRooms(filter).getFirst().getStatus());
        when(filter.getStatus()).thenReturn("unknown");
        assertThrows(BadRequestException.class, () -> query.searchRooms(filter));
    }

    @Test
    void incompatibleFiltersFailBeforeSearch() {
        var filter = mock(RoomFilterRequest.class);
        var other = Area.builder().id(UUID.randomUUID()).build();
        when(filter.getAreaId()).thenReturn(other.getId());
        when(filter.getBuildingId()).thenReturn(building.getId());
        assertThrows(BadRequestException.class, () -> query.searchRooms(filter));
        when(areas.findByIdAndHostId(other.getId(), hostId)).thenReturn(Optional.of(other));
        assertThrows(BadRequestException.class, () -> query.searchRooms(filter));
        when(filter.getBuildingId()).thenReturn(null);
        when(filter.getFloorId()).thenReturn(floor.getId());
        assertThrows(BadRequestException.class, () -> query.searchRooms(filter));
        verifyNoInteractions(rooms);
    }

    @Test
    void overviewAndHistoryAreScopedToHost() {
        UUID id = building.getId();
        when(floors.findAllByBuildingIdOrderByLevelAsc(id)).thenReturn(List.of(floor));
        when(rooms.findAllByFloor_Building_IdOrderByFloor_LevelAscCodeAsc(id)).thenReturn(List.of(room));
        assertEquals(1, query.getBuildingOverview(id).getFloors().size());
        when(rooms.findByIdAndHostIdWithHierarchy(room.getId(), hostId)).thenReturn(Optional.of(room));
        when(occupancy.hasActiveTenancy(room.getId())).thenReturn(true);
        assertEquals(RoomStatus.OCCUPIED, query.getRoomDetail(room.getId()).getStatus());
        when(rooms.findByIdAndHostId(room.getId(), hostId)).thenReturn(Optional.of(room));
        assertEquals("101", query.getRoomHistory(room.getId()).getRoomCode());
        signIn(UUID.randomUUID());
        assertThrows(ResourceNotFoundException.class, () -> query.getRoomDetail(room.getId()));
        assertThrows(ResourceNotFoundException.class, () -> query.getRoomHistory(room.getId()));
        assertThrows(ResourceNotFoundException.class, () -> query.getBuildingOverview(id));
    }
}
