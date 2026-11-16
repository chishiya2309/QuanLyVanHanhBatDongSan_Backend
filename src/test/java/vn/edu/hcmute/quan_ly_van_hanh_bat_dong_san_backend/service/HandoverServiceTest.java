package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.AssetConditionInput;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.CreateHandoverReportRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.MeterSnapshotInput;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.HandoverReportResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.HandoverTemplateResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.AuthFailure;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.BadRequestException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.ConflictException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.ResourceNotFoundException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.Money;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.Principal;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.SessionIdentity;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl.HandoverServiceImpl;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class HandoverServiceTest {

    private RentalContractRepository rentalContractRepository;
    private RoomTenancyRepository roomTenancyRepository;
    private HandoverReportRepository handoverReportRepository;
    private HandoverAssetConditionRepository handoverAssetConditionRepository;
    private HandoverMeterSnapshotRepository handoverMeterSnapshotRepository;
    private AssetPlacementRepository assetPlacementRepository;
    private AssetRepository assetRepository;
    private AssetConditionRecordRepository assetConditionRecordRepository;
    private CatalogServiceRepository catalogServiceRepository;
    private AccountRepository accountRepository;

    private HandoverServiceImpl handoverService;

    private UUID hostId;
    private UUID accountId;
    private UUID contractId;
    private UUID tenancyId;
    private UUID roomId;
    private UUID assetId;
    private UUID elecId;
    private UUID waterId;

    private Host host;
    private Customer customer;
    private Room room;
    private RentalContract contract;
    private RoomTenancy tenancy;
    private Account actorAccount;

    private Asset asset1;
    private AssetPlacement placement1;
    private CatalogService electricityService;
    private CatalogService waterService;

    @BeforeEach
    void setUp() {
        rentalContractRepository = mock(RentalContractRepository.class);
        roomTenancyRepository = mock(RoomTenancyRepository.class);
        handoverReportRepository = mock(HandoverReportRepository.class);
        handoverAssetConditionRepository = mock(HandoverAssetConditionRepository.class);
        handoverMeterSnapshotRepository = mock(HandoverMeterSnapshotRepository.class);
        assetPlacementRepository = mock(AssetPlacementRepository.class);
        assetRepository = mock(AssetRepository.class);
        assetConditionRecordRepository = mock(AssetConditionRecordRepository.class);
        catalogServiceRepository = mock(CatalogServiceRepository.class);
        accountRepository = mock(AccountRepository.class);

        handoverService = new HandoverServiceImpl(
                rentalContractRepository,
                roomTenancyRepository,
                handoverReportRepository,
                handoverAssetConditionRepository,
                handoverMeterSnapshotRepository,
                assetPlacementRepository,
                assetRepository,
                assetConditionRecordRepository,
                catalogServiceRepository,
                accountRepository
        );

        hostId = UUID.randomUUID();
        accountId = UUID.randomUUID();
        contractId = UUID.randomUUID();
        tenancyId = UUID.randomUUID();
        roomId = UUID.randomUUID();
        assetId = UUID.randomUUID();
        elecId = UUID.randomUUID();
        waterId = UUID.randomUUID();

        host = mock(Host.class);
        when(host.getId()).thenReturn(hostId);
        when(host.getBusinessName()).thenReturn("Host Test");

        customer = mock(Customer.class);
        when(customer.getId()).thenReturn(UUID.randomUUID());
        when(customer.getFullName()).thenReturn("Le Van Khach");
        when(customer.getPhone()).thenReturn("0912345678");

        room = mock(Room.class);
        when(room.getId()).thenReturn(roomId);
        when(room.getCode()).thenReturn("P201");
        when(room.getName()).thenReturn("Phòng 201");

        contract = new RentalContract();
        contract.setId(contractId);
        contract.setContractNumber("HDT-20261112-9999");
        contract.setHost(host);
        contract.setCustomer(customer);
        contract.setStartDate(LocalDate.of(2026, 11, 1));
        contract.setEndDate(LocalDate.of(2027, 10, 31));
        contract.setStatus(RentalStatus.ACTIVE);

        tenancy = new RoomTenancy();
        tenancy.setId(tenancyId);
        tenancy.setRentalContract(contract);
        tenancy.setRoom(room);
        tenancy.setFromDate(LocalDate.of(2026, 11, 1));
        tenancy.setToDate(LocalDate.of(2027, 10, 31));
        contract.getTenancies().add(tenancy);

        actorAccount = mock(Account.class);
        when(actorAccount.getId()).thenReturn(accountId);

        Principal principal = new Principal(accountId, AccountRole.HOST, hostId, null);
        SessionIdentity identity = new SessionIdentity(UUID.randomUUID(), principal, null);
        var auth = UsernamePasswordAuthenticationToken.authenticated(identity, null, List.of());
        SecurityContextHolder.getContext().setAuthentication(auth);

        when(accountRepository.findById(accountId)).thenReturn(Optional.of(actorAccount));

        // Setup asset
        asset1 = mock(Asset.class);
        when(asset1.getId()).thenReturn(assetId);
        when(asset1.getName()).thenReturn("Điều hòa Daikin");
        when(asset1.getCondition()).thenReturn(AssetState.GOOD);
        when(asset1.getNote()).thenReturn("Hoạt động tốt");
        when(asset1.recordCondition(any(), any(), any(), any(), any())).thenReturn(mock(AssetConditionRecord.class));

        placement1 = mock(AssetPlacement.class);
        when(placement1.getAsset()).thenReturn(asset1);

        // Setup services
        electricityService = mock(CatalogService.class);
        when(electricityService.getId()).thenReturn(elecId);
        when(electricityService.getName()).thenReturn("Điện sinh hoạt");
        when(electricityService.getUnit()).thenReturn("kWh");
        when(electricityService.getSystemCode()).thenReturn(CatalogSystemCode.ELECTRICITY);
        when(electricityService.getMethod()).thenReturn(ChargeMethod.METERED);

        waterService = mock(CatalogService.class);
        when(waterService.getId()).thenReturn(waterId);
        when(waterService.getName()).thenReturn("Nước sinh hoạt");
        when(waterService.getUnit()).thenReturn("m3");
        when(waterService.getSystemCode()).thenReturn(CatalogSystemCode.WATER);
        when(waterService.getMethod()).thenReturn(ChargeMethod.METERED);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("TC-UC32-01: Chưa đăng nhập hoặc phiên hết hạn ném ngoại lệ 401 SESSION_INVALID")
    void testCreateHandover_SessionInvalid_ThrowsAuthFailure() {
        SecurityContextHolder.clearContext();

        CreateHandoverReportRequest req = CreateHandoverReportRequest.builder()
                .type(HandoverType.MOVE_IN)
                .occurredAt(Instant.now())
                .confirmed(false)
                .build();

        AuthFailure ex = assertThrows(AuthFailure.class, () -> handoverService.createHandoverReport(contractId, req));
        assertEquals(RentalContractMessages.SESSION_INVALID, ex.getMessage());
    }

    @Test
    @DisplayName("TC-UC32-02: Tài khoản không có hostId ném ngoại lệ 403 FORBIDDEN")
    void testCreateHandover_Forbidden_ThrowsAuthFailure() {
        Principal principal = new Principal(accountId, AccountRole.CUSTOMER, null, UUID.randomUUID());
        SessionIdentity identity = new SessionIdentity(UUID.randomUUID(), principal, null);
        var auth = UsernamePasswordAuthenticationToken.authenticated(identity, null, List.of());
        SecurityContextHolder.getContext().setAuthentication(auth);

        CreateHandoverReportRequest req = CreateHandoverReportRequest.builder()
                .type(HandoverType.MOVE_IN)
                .occurredAt(Instant.now())
                .confirmed(false)
                .build();

        AuthFailure ex = assertThrows(AuthFailure.class, () -> handoverService.createHandoverReport(contractId, req));
        assertEquals(RentalContractMessages.FORBIDDEN, ex.getMessage());
    }

    @Test
    @DisplayName("TC-UC32-03: Contract ID không tồn tại hoặc khác Host ném ngoại lệ 404 CONTRACT_NOT_FOUND")
    void testCreateHandover_ContractNotFound_ThrowsResourceNotFound() {
        when(rentalContractRepository.findByIdAndHost_IdForUpdate(contractId, hostId)).thenReturn(Optional.empty());

        CreateHandoverReportRequest req = CreateHandoverReportRequest.builder()
                .type(HandoverType.MOVE_IN)
                .occurredAt(Instant.now())
                .confirmed(false)
                .build();

        ResourceNotFoundException ex = assertThrows(ResourceNotFoundException.class, () -> handoverService.createHandoverReport(contractId, req));
        assertEquals(RentalContractMessages.CONTRACT_NOT_FOUND, ex.getMessage());
    }

    @Test
    @DisplayName("TC-UC32-04: Hợp đồng không ở trạng thái ACTIVE ném ngoại lệ 409 CONTRACT_CANNOT_EDIT")
    void testCreateHandover_ContractNotActive_ThrowsConflict() {
        contract.setStatus(RentalStatus.TERMINATED);
        when(rentalContractRepository.findByIdAndHost_IdForUpdate(contractId, hostId)).thenReturn(Optional.of(contract));

        CreateHandoverReportRequest req = CreateHandoverReportRequest.builder()
                .type(HandoverType.MOVE_IN)
                .occurredAt(Instant.now())
                .confirmed(false)
                .build();

        ConflictException ex = assertThrows(ConflictException.class, () -> handoverService.createHandoverReport(contractId, req));
        assertEquals(RentalContractMessages.CONTRACT_CANNOT_EDIT, ex.getMessage());
    }

    @Test
    @DisplayName("TC-UC32-05: Lượt ở đã có biên bản MOVE_IN xác nhận ném ngoại lệ 409 HANDOVER_ALREADY_CONFIRMED")
    void testCreateHandover_AlreadyConfirmed_ThrowsConflict() {
        when(rentalContractRepository.findByIdAndHost_IdForUpdate(contractId, hostId)).thenReturn(Optional.of(contract));
        when(roomTenancyRepository.findByIdForUpdate(tenancyId)).thenReturn(Optional.of(tenancy));
        when(handoverReportRepository.existsByRoomTenancy_IdAndTypeAndConfirmedTrue(tenancyId, HandoverType.MOVE_IN)).thenReturn(true);

        CreateHandoverReportRequest req = CreateHandoverReportRequest.builder()
                .type(HandoverType.MOVE_IN)
                .occurredAt(Instant.now())
                .confirmed(false)
                .build();

        ConflictException ex = assertThrows(ConflictException.class, () -> handoverService.createHandoverReport(contractId, req));
        assertEquals(RentalContractMessages.HANDOVER_ALREADY_CONFIRMED, ex.getMessage());
    }

    @Test
    @DisplayName("TC-UC32-06: Sửa hoặc xác nhận biên bản đã khóa ném ngoại lệ 409 HANDOVER_LOCKED_CANNOT_EDIT")
    void testUpdateDraft_LockedCannotEdit_ThrowsConflict() {
        when(rentalContractRepository.findByIdAndHost_IdForUpdate(contractId, hostId)).thenReturn(Optional.of(contract));

        HandoverReport lockedReport = HandoverReport.builder()
                .id(UUID.randomUUID())
                .roomTenancy(tenancy)
                .type(HandoverType.MOVE_IN)
                .confirmed(true)
                .occurredAt(Instant.now())
                .build();

        when(handoverReportRepository.findById(lockedReport.getId())).thenReturn(Optional.of(lockedReport));

        CreateHandoverReportRequest req = CreateHandoverReportRequest.builder()
                .type(HandoverType.MOVE_IN)
                .occurredAt(Instant.now())
                .confirmed(false)
                .build();

        ConflictException ex = assertThrows(ConflictException.class,
                () -> handoverService.updateDraftHandoverReport(contractId, lockedReport.getId(), req));
        assertEquals(RentalContractMessages.HANDOVER_LOCKED_CANNOT_EDIT, ex.getMessage());
    }

    @Test
    @DisplayName("TC-UC32-07: confirmed = true nhưng để trống roomCondition ném ngoại lệ 400 HANDOVER_ROOM_CONDITION_REQUIRED")
    void testCreateHandover_Confirmed_RoomConditionBlank_ThrowsBadRequest() {
        when(rentalContractRepository.findByIdAndHost_IdForUpdate(contractId, hostId)).thenReturn(Optional.of(contract));
        when(roomTenancyRepository.findByIdForUpdate(tenancyId)).thenReturn(Optional.of(tenancy));
        when(handoverReportRepository.existsByRoomTenancy_IdAndTypeAndConfirmedTrue(tenancyId, HandoverType.MOVE_IN)).thenReturn(false);

        CreateHandoverReportRequest req = CreateHandoverReportRequest.builder()
                .type(HandoverType.MOVE_IN)
                .occurredAt(Instant.now())
                .roomCondition("   ") // blank
                .confirmed(true)
                .build();

        BadRequestException ex = assertThrows(BadRequestException.class, () -> handoverService.createHandoverReport(contractId, req));
        assertEquals(RentalContractMessages.HANDOVER_ROOM_CONDITION_REQUIRED, ex.getMessage());
    }

    @Test
    @DisplayName("TC-UC32-08: confirmed = true nhưng chưa đánh giá đủ tài sản phòng ném ngoại lệ 400 HANDOVER_ASSETS_INCOMPLETE")
    void testCreateHandover_Confirmed_IncompleteAssets_ThrowsBadRequest() {
        when(rentalContractRepository.findByIdAndHost_IdForUpdate(contractId, hostId)).thenReturn(Optional.of(contract));
        when(roomTenancyRepository.findByIdForUpdate(tenancyId)).thenReturn(Optional.of(tenancy));
        when(handoverReportRepository.existsByRoomTenancy_IdAndTypeAndConfirmedTrue(tenancyId, HandoverType.MOVE_IN)).thenReturn(false);
        when(assetPlacementRepository.effectiveForRoom(eq(roomId), eq(hostId), any(Instant.class)))
                .thenReturn(List.of(placement1));

        // Request has empty assetItems
        CreateHandoverReportRequest req = CreateHandoverReportRequest.builder()
                .type(HandoverType.MOVE_IN)
                .occurredAt(Instant.now())
                .roomCondition("Phòng sạch đẹp")
                .confirmed(true)
                .assetItems(List.of())
                .build();

        BadRequestException ex = assertThrows(BadRequestException.class, () -> handoverService.createHandoverReport(contractId, req));
        assertEquals(RentalContractMessages.HANDOVER_ASSETS_INCOMPLETE, ex.getMessage());
    }

    @Test
    @DisplayName("TC-UC32-09: Nhập chỉ số công tơ dịch vụ âm (< 0) ném ngoại lệ 400 HANDOVER_METER_INDEX_INVALID")
    void testCreateHandover_NegativeMeterIndex_ThrowsBadRequest() {
        when(rentalContractRepository.findByIdAndHost_IdForUpdate(contractId, hostId)).thenReturn(Optional.of(contract));
        when(roomTenancyRepository.findByIdForUpdate(tenancyId)).thenReturn(Optional.of(tenancy));
        when(handoverReportRepository.existsByRoomTenancy_IdAndTypeAndConfirmedTrue(tenancyId, HandoverType.MOVE_IN)).thenReturn(false);

        CreateHandoverReportRequest req = CreateHandoverReportRequest.builder()
                .type(HandoverType.MOVE_IN)
                .occurredAt(Instant.now())
                .roomCondition("Phòng sạch đẹp")
                .confirmed(false)
                .meterItems(List.of(MeterSnapshotInput.builder()
                        .serviceId(UUID.randomUUID())
                        .indexValue(new BigDecimal("-10.5"))
                        .build()))
                .build();

        BadRequestException ex = assertThrows(BadRequestException.class, () -> handoverService.createHandoverReport(contractId, req));
        assertEquals(RentalContractMessages.HANDOVER_METER_INDEX_INVALID, ex.getMessage());
    }

    @Test
    @DisplayName("TC-UC32-10: Lưu nháp biên bản nhận phòng (confirmed = false) thành công, cho phép chỉnh sửa")
    void testCreateHandover_Draft_Success() {
        when(rentalContractRepository.findByIdAndHost_IdForUpdate(contractId, hostId)).thenReturn(Optional.of(contract));
        when(roomTenancyRepository.findByIdForUpdate(tenancyId)).thenReturn(Optional.of(tenancy));
        when(handoverReportRepository.existsByRoomTenancy_IdAndTypeAndConfirmedTrue(tenancyId, HandoverType.MOVE_IN)).thenReturn(false);
        when(assetPlacementRepository.effectiveForRoom(eq(roomId), eq(hostId), any(Instant.class))).thenReturn(List.of());
        when(handoverReportRepository.save(any(HandoverReport.class))).thenAnswer(inv -> {
            HandoverReport r = inv.getArgument(0);
            r.setId(UUID.randomUUID());
            return r;
        });

        CreateHandoverReportRequest req = CreateHandoverReportRequest.builder()
                .type(HandoverType.MOVE_IN)
                .occurredAt(Instant.now())
                .roomCondition("Đang kiểm tra sơ bộ")
                .confirmed(false)
                .build();

        HandoverReportResponse res = handoverService.createHandoverReport(contractId, req);

        assertNotNull(res);
        assertNotNull(res.getId());
        assertFalse(res.isConfirmed());
        assertEquals("Đang kiểm tra sơ bộ", res.getRoomCondition());
        verify(handoverReportRepository, times(1)).save(any(HandoverReport.class));
        verify(roomTenancyRepository, never()).save(any(RoomTenancy.class));
    }

    @Test
    @DisplayName("TC-UC32-11: Luồng chính - Xác nhận biên bản nhận phòng (confirmed = true) thành công, đồng bộ chỉ số điện nước sang lượt ở")
    void testCreateHandover_Confirmed_Success() {
        when(rentalContractRepository.findByIdAndHost_IdForUpdate(contractId, hostId)).thenReturn(Optional.of(contract));
        when(roomTenancyRepository.findByIdForUpdate(tenancyId)).thenReturn(Optional.of(tenancy));
        when(handoverReportRepository.existsByRoomTenancy_IdAndTypeAndConfirmedTrue(tenancyId, HandoverType.MOVE_IN)).thenReturn(false);
        when(assetPlacementRepository.effectiveForRoom(eq(roomId), eq(hostId), any(Instant.class)))
                .thenReturn(List.of(placement1));

        when(assetRepository.findByIdAndHostId(assetId, hostId)).thenReturn(Optional.of(asset1));
        when(catalogServiceRepository.findByIdAndHostId(elecId, hostId)).thenReturn(Optional.of(electricityService));
        when(catalogServiceRepository.findByIdAndHostId(waterId, hostId)).thenReturn(Optional.of(waterService));

        when(handoverReportRepository.save(any(HandoverReport.class))).thenAnswer(inv -> {
            HandoverReport r = inv.getArgument(0);
            r.setId(UUID.randomUUID());
            return r;
        });

        CreateHandoverReportRequest req = CreateHandoverReportRequest.builder()
                .type(HandoverType.MOVE_IN)
                .occurredAt(Instant.now())
                .roomCondition("Phòng mới sơn, sàn gạch men sạch sẽ, cửa sổ đóng mở tốt")
                .confirmed(true)
                .assetItems(List.of(AssetConditionInput.builder()
                        .assetId(assetId)
                        .condition(AssetState.GOOD)
                        .note("Máy lạnh mát nhanh")
                        .build()))
                .meterItems(List.of(
                        MeterSnapshotInput.builder().serviceId(elecId).indexValue(new BigDecimal("150.0")).build(),
                        MeterSnapshotInput.builder().serviceId(waterId).indexValue(new BigDecimal("25.5")).build()
                ))
                .build();

        HandoverReportResponse res = handoverService.createHandoverReport(contractId, req);

        assertNotNull(res);
        assertTrue(res.isConfirmed());
        assertEquals("Phòng mới sơn, sàn gạch men sạch sẽ, cửa sổ đóng mở tốt", res.getRoomCondition());

        // Kiểm tra đồng bộ chỉ số điện nước ban đầu vào lượt ở
        assertEquals(new BigDecimal("150.0"), tenancy.getStartElectricityIndex());
        assertEquals(new BigDecimal("25.5"), tenancy.getStartWaterIndex());
        verify(roomTenancyRepository, times(1)).save(tenancy);
        verify(handoverReportRepository, times(1)).save(any(HandoverReport.class));
    }

    @Test
    @DisplayName("TC-UC32-12: Tải dữ liệu mẫu biên bản nhận phòng (Template) thành công")
    void testGetHandoverTemplate_Success() {
        when(rentalContractRepository.findByIdAndHost_Id(contractId, hostId)).thenReturn(Optional.of(contract));
        when(handoverReportRepository.existsByRoomTenancy_IdAndTypeAndConfirmedTrue(tenancyId, HandoverType.MOVE_IN)).thenReturn(false);
        when(handoverReportRepository.findFirstByRoomTenancy_IdAndTypeOrderByRecordedAtDesc(tenancyId, HandoverType.MOVE_IN)).thenReturn(Optional.empty());
        when(assetPlacementRepository.effectiveForRoom(eq(roomId), eq(hostId), any(Instant.class))).thenReturn(List.of(placement1));
        when(catalogServiceRepository.findAllByHostIdAndMethodOrderByNameAsc(hostId, ChargeMethod.METERED))
                .thenReturn(List.of(electricityService, waterService));

        HandoverTemplateResponse template = handoverService.getHandoverTemplate(contractId, HandoverType.MOVE_IN);

        assertNotNull(template);
        assertEquals(contractId, template.getContractId());
        assertEquals("HDT-20261112-9999", template.getContractNumber());
        assertEquals(roomId, template.getRoomId());
        assertFalse(template.isHasConfirmedMoveIn());
        assertNull(template.getDraftReport());
        assertEquals(1, template.getAvailableAssets().size());
        assertEquals(2, template.getAvailableServices().size());
    }

    @Test
    @DisplayName("TC-UC32-13: Cập nhật và xác nhận bản nháp đã có snapshot thành công, cập nhật in-place")
    void testUpdateDraft_Confirmed_Success() {
        UUID reportId = UUID.randomUUID();
        HandoverReport draftReport = HandoverReport.builder()
                .id(reportId)
                .roomTenancy(tenancy)
                .type(HandoverType.MOVE_IN)
                .occurredAt(Instant.now().minusSeconds(3600))
                .roomCondition("Khảo sát ban đầu")
                .confirmed(false)
                .build();

        // Gắn snapshot cũ
        HandoverAssetCondition oldCondition = HandoverAssetCondition.builder()
                .id(UUID.randomUUID())
                .asset(asset1)
                .condition(AssetState.GOOD)
                .note("Cũ")
                .build();
        draftReport.addAssetCondition(oldCondition);

        HandoverMeterSnapshot oldMeter = HandoverMeterSnapshot.builder()
                .id(UUID.randomUUID())
                .service(electricityService)
                .indexValue(new BigDecimal("100.0"))
                .build();
        draftReport.addMeterSnapshot(oldMeter);

        when(rentalContractRepository.findByIdAndHost_IdForUpdate(contractId, hostId)).thenReturn(Optional.of(contract));
        when(handoverReportRepository.findById(reportId)).thenReturn(Optional.of(draftReport));
        when(handoverReportRepository.existsByRoomTenancy_IdAndTypeAndConfirmedTrue(tenancyId, HandoverType.MOVE_IN)).thenReturn(false);
        when(assetPlacementRepository.effectiveForRoom(eq(roomId), eq(hostId), any(Instant.class))).thenReturn(List.of(placement1));

        when(assetRepository.findByIdAndHostId(assetId, hostId)).thenReturn(Optional.of(asset1));
        when(catalogServiceRepository.findByIdAndHostId(elecId, hostId)).thenReturn(Optional.of(electricityService));
        when(catalogServiceRepository.findByIdAndHostId(waterId, hostId)).thenReturn(Optional.of(waterService));
        when(handoverReportRepository.save(any(HandoverReport.class))).thenAnswer(inv -> inv.getArgument(0));

        CreateHandoverReportRequest req = CreateHandoverReportRequest.builder()
                .type(HandoverType.MOVE_IN)
                .occurredAt(Instant.now())
                .roomCondition("Phòng hoàn thiện đẹp")
                .confirmed(true)
                .assetItems(List.of(AssetConditionInput.builder()
                        .assetId(assetId)
                        .condition(AssetState.GOOD)
                        .note("Máy lạnh chạy êm")
                        .build()))
                .meterItems(List.of(
                        MeterSnapshotInput.builder().serviceId(elecId).indexValue(new BigDecimal("115.0")).build(),
                        MeterSnapshotInput.builder().serviceId(waterId).indexValue(new BigDecimal("20.0")).build()
                ))
                .build();

        HandoverReportResponse res = handoverService.updateDraftHandoverReport(contractId, reportId, req);

        assertNotNull(res);
        assertTrue(res.isConfirmed());
        assertEquals("Phòng hoàn thiện đẹp", res.getRoomCondition());
        assertEquals(new BigDecimal("115.0"), tenancy.getStartElectricityIndex());
        assertEquals(new BigDecimal("20.0"), tenancy.getStartWaterIndex());
        // Điện cũ được cập nhật in-place, không tạo thêm phần tử trùng serviceId
        assertEquals(2, draftReport.getMeterSnapshots().size());
        assertEquals(oldMeter.getId(), draftReport.getMeterSnapshots().stream()
                .filter(s -> s.getService().getId().equals(elecId)).findFirst().get().getId());
        verify(handoverReportRepository, times(1)).save(draftReport);
        verify(roomTenancyRepository, times(1)).save(tenancy);
    }
}
