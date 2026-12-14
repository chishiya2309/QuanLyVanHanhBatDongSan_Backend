package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AccountRole;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.PropertyMessages;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.CreateFloorRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.CreateRoomRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.UpdateFloorRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.ResourceNotFoundException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.Area;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.Building;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.Host;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.Principal;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.SessionIdentity;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.BuildingRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.FloorRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.HostRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.RoomRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.RoomStateRecordRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.PackageLimitService;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.RoomOccupancyChecker;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.RoomServiceApplicationService;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class RoomAndFloorInactiveBuildingTest {

    @Mock private RoomRepository roomRepository;
    @Mock private RoomStateRecordRepository roomStateRecordRepository;
    @Mock private FloorRepository floorRepository;
    @Mock private BuildingRepository buildingRepository;
    @Mock private HostRepository hostRepository;
    @Mock private PackageLimitService packageLimitService;
    @Mock private RoomOccupancyChecker roomOccupancyChecker;
    @Mock private RoomServiceApplicationService serviceApplications;

    private RoomServiceImpl roomService;
    private FloorServiceImpl floorService;
    private UUID hostId;
    private UUID buildingId;

    @BeforeEach
    void setUp() {
        roomService = new RoomServiceImpl(
                roomRepository,
                roomStateRecordRepository,
                floorRepository,
                buildingRepository,
                hostRepository,
                packageLimitService,
                roomOccupancyChecker,
                serviceApplications
        );
        floorService = new FloorServiceImpl(floorRepository, buildingRepository, hostRepository);
        hostId = UUID.randomUUID();
        buildingId = UUID.randomUUID();

        var principal = new Principal(UUID.randomUUID(), AccountRole.HOST, hostId, null);
        var identity = new SessionIdentity(UUID.randomUUID(), principal, "host@test.local");
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(identity, null, List.of())
        );
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void createRoomRejectsInactiveBuildingAndCreatesNoOrphans() {
        Host host = mock(Host.class);
        Building inactiveBuilding = Building.builder().id(buildingId).name("Tòa nhà C").active(false).build();
        when(hostRepository.findByIdForUpdate(hostId)).thenReturn(Optional.of(host));
        when(buildingRepository.findByIdAndArea_Host_Id(buildingId, hostId)).thenReturn(Optional.of(inactiveBuilding));

        CreateRoomRequest request = new CreateRoomRequest();
        request.setFloorId(UUID.randomUUID());
        request.setCode("P101");
        request.setName("Phòng 101");
        request.setArea(BigDecimal.valueOf(20));
        request.setDefaultRent(BigDecimal.valueOf(3_000_000));
        request.setDefaultDeposit(BigDecimal.valueOf(3_000_000));

        ResourceNotFoundException ex = assertThrows(
                ResourceNotFoundException.class,
                () -> roomService.createRoom(buildingId, request)
        );

        assertEquals(PropertyMessages.BUILDING_NOT_FOUND_OR_FORBIDDEN, ex.getMessage());
        verify(roomRepository, never()).saveAndFlush(any());
        verify(roomStateRecordRepository, never()).save(any());
    }

    @Test
    void createRoomRejectsBuildingInInactiveArea() {
        Host host = mock(Host.class);
        Area inactiveArea = Area.builder().id(UUID.randomUUID()).name("Khu vực cũ").active(false).build();
        Building building = Building.builder().id(buildingId).name("Tòa nhà C").active(true).area(inactiveArea).build();
        when(hostRepository.findByIdForUpdate(hostId)).thenReturn(Optional.of(host));
        when(buildingRepository.findByIdAndArea_Host_Id(buildingId, hostId)).thenReturn(Optional.of(building));

        CreateRoomRequest request = new CreateRoomRequest();
        request.setFloorId(UUID.randomUUID());
        request.setCode("P101");
        request.setName("Phòng 101");
        request.setArea(BigDecimal.valueOf(20));
        request.setDefaultRent(BigDecimal.valueOf(3_000_000));
        request.setDefaultDeposit(BigDecimal.valueOf(3_000_000));

        ResourceNotFoundException ex = assertThrows(
                ResourceNotFoundException.class,
                () -> roomService.createRoom(buildingId, request)
        );

        assertEquals(PropertyMessages.BUILDING_NOT_FOUND_OR_FORBIDDEN, ex.getMessage());
        verify(roomRepository, never()).saveAndFlush(any());
    }

    @Test
    void createFloorRejectsInactiveBuilding() {
        when(hostRepository.findByIdForUpdate(hostId)).thenReturn(Optional.of(mock(Host.class)));
        Building inactiveBuilding = Building.builder().id(buildingId).name("Tòa nhà C").active(false).build();
        when(buildingRepository.findByIdAndArea_Host_Id(buildingId, hostId)).thenReturn(Optional.of(inactiveBuilding));

        CreateFloorRequest request = new CreateFloorRequest();
        request.setName("Tầng 1");
        request.setLevel(1);

        ResourceNotFoundException ex = assertThrows(
                ResourceNotFoundException.class,
                () -> floorService.createFloor(buildingId, request)
        );

        assertEquals(PropertyMessages.BUILDING_NOT_FOUND_OR_FORBIDDEN, ex.getMessage());
        verify(floorRepository, never()).save(any());
    }

    @Test
    void updateFloorRejectsInactiveBuilding() {
        when(hostRepository.findByIdForUpdate(hostId)).thenReturn(Optional.of(mock(Host.class)));
        Building inactiveBuilding = Building.builder().id(buildingId).name("Tòa nhà C").active(false).build();
        when(buildingRepository.findByIdAndArea_Host_Id(buildingId, hostId)).thenReturn(Optional.of(inactiveBuilding));

        UpdateFloorRequest request = new UpdateFloorRequest();
        request.setName("Tầng 1 mới");
        request.setLevel(1);

        ResourceNotFoundException ex = assertThrows(
                ResourceNotFoundException.class,
                () -> floorService.updateFloor(buildingId, UUID.randomUUID(), request)
        );

        assertEquals(PropertyMessages.BUILDING_NOT_FOUND_OR_FORBIDDEN, ex.getMessage());
        verify(floorRepository, never()).save(any());
    }

    @Test
    void readOperationsStillWorkForInactiveBuilding() {
        Building inactiveBuilding = Building.builder().id(buildingId).name("Tòa nhà C").active(false).build();
        when(buildingRepository.findByIdAndArea_Host_Id(buildingId, hostId)).thenReturn(Optional.of(inactiveBuilding));
        when(roomRepository.findAllByFloor_Building_IdOrderByFloor_LevelAscCodeAsc(buildingId)).thenReturn(List.of());
        when(floorRepository.findAllByBuildingIdOrderByLevelAsc(buildingId)).thenReturn(List.of());

        assertTrue(roomService.getRoomsByBuilding(buildingId).isEmpty());
        assertTrue(floorService.getFloorsByBuilding(buildingId).isEmpty());
    }
}
