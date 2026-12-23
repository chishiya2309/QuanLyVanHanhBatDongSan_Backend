package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AccountRole;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.DepositContractMessages;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.RentalContractMessages;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.ConvertDepositToRentalRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.CreateRentalContractRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.ExtendRentalContractRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.RentalContractFilterRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.TerminateRentalContractRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.TransferRoomRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.UpdateActiveRentalContractRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.AmendmentResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.ExpiringRentalContractResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.RentalContractResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.TerminationRecordResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.AuthFailure;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.BadRequestException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.ConflictException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.ResourceNotFoundException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.Principal;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.SessionIdentity;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl.RentalContractServiceImpl;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class RentalContractServiceTest {

        private RentalContractRepository rentalContractRepository;
        private DepositContractRepository depositContractRepository;
        private RoomRepository roomRepository;
        private ContractRepository contractRepository;
        private AccountRepository accountRepository;
        private RoomStateSyncService roomStateSyncService;
        private HostRepository hostRepository;
        private CustomerRepository customerRepository;
        private RoomOccupancyChecker roomOccupancyChecker;
        private AmendmentRepository amendmentRepository;
        private RoomTenancyRepository roomTenancyRepository;
        private TerminationRecordRepository terminationRecordRepository;
        private SettlementFinanceSyncService settlementFinanceSyncService;

        private RentalContractServiceImpl service;

        private UUID hostId;
        private UUID accountId;
        private Host host;
        private Customer customer;
        private Room room;
        private DepositContract depositContract;
        private Account actorAccount;

    @BeforeEach
    void setUp() {
        rentalContractRepository = mock(RentalContractRepository.class);
        depositContractRepository = mock(DepositContractRepository.class);
        roomRepository = mock(RoomRepository.class);
        contractRepository = mock(ContractRepository.class);
        accountRepository = mock(AccountRepository.class);
        roomStateSyncService = mock(RoomStateSyncService.class);
        hostRepository = mock(HostRepository.class);
        customerRepository = mock(CustomerRepository.class);
        roomOccupancyChecker = mock(RoomOccupancyChecker.class);
        amendmentRepository = mock(AmendmentRepository.class);
        roomTenancyRepository = mock(RoomTenancyRepository.class);
        terminationRecordRepository = mock(TerminationRecordRepository.class);
        settlementFinanceSyncService = mock(SettlementFinanceSyncService.class);

        service = new RentalContractServiceImpl(
                rentalContractRepository,
                depositContractRepository,
                roomRepository,
                contractRepository,
                accountRepository,
                roomStateSyncService,
                hostRepository,
                customerRepository,
                roomOccupancyChecker,
                amendmentRepository,
                roomTenancyRepository,
                terminationRecordRepository,
                settlementFinanceSyncService
        );

        hostId = UUID.randomUUID();
        accountId = UUID.randomUUID();

        host = mock(Host.class);
        when(host.getId()).thenReturn(hostId);
        when(host.getBusinessName()).thenReturn("Host Test Business");
        when(host.getOfficeAddress()).thenReturn("123 Street, District 1");

        customer = mock(Customer.class);
        when(customer.getId()).thenReturn(UUID.randomUUID());
        when(customer.getFullName()).thenReturn("Nguyen Van Khach");
        when(customer.getIdentityNo()).thenReturn("079201001234");
        when(customer.getPhone()).thenReturn("0987654321");
        when(customer.getHost()).thenReturn(host);

        Floor floor = mock(Floor.class);
        when(floor.getId()).thenReturn(UUID.randomUUID());
        when(floor.getLevel()).thenReturn(1);
        Building building = mock(Building.class);
        when(building.getId()).thenReturn(UUID.randomUUID());
        when(building.getName()).thenReturn("Building Landmark");
        when(floor.getBuilding()).thenReturn(building);

        room = mock(Room.class);
        when(room.getId()).thenReturn(UUID.randomUUID());
        when(room.getCode()).thenReturn("P101");
        when(room.getName()).thenReturn("Phòng 101");
        when(room.getFloor()).thenReturn(floor);
        when(room.getMaintenance()).thenReturn(false);

        depositContract = new DepositContract();
        depositContract.setId(UUID.randomUUID());
        depositContract.setHost(host);
        depositContract.setCustomer(customer);
        depositContract.setRoom(room);
        depositContract.setContractNumber("HDC-20261112-0001");
        depositContract.setAmountRequired(new BigDecimal("4500000"));
        depositContract.setStatus(DepositStatus.RESERVED);

        actorAccount = mock(Account.class);
        when(actorAccount.getId()).thenReturn(accountId);

        Principal principal = new Principal(accountId, AccountRole.HOST, hostId, null);
        SessionIdentity identity = new SessionIdentity(UUID.randomUUID(), principal, null);
        var auth = UsernamePasswordAuthenticationToken.authenticated(identity, null, List.of());
        SecurityContextHolder.getContext().setAuthentication(auth);

        when(accountRepository.findById(accountId)).thenReturn(Optional.of(actorAccount));
        when(hostRepository.findById(hostId)).thenReturn(Optional.of(host));
    }

        @AfterEach
        void tearDown() {
                SecurityContextHolder.clearContext();
        }

        // =========================================================================
        // UC26: TEST CASES
        // =========================================================================

    @Test

        @DisplayName("TC-UC26-01: Chuyển đổi cọc sang HĐ thuê thành công (Luồng chính)")
        void testConvertFromDeposit_Success() {
                when(depositContractRepository.findByIdAndHost_IdForUpdate(depositContract.getId(), hostId))
                                .thenReturn(Optional.of(depositContract));
                when(roomRepository.findByIdAndHostIdForUpdate(room.getId(), hostId))
                                .thenReturn(Optional.of(room));
                when(contractRepository.existsByHost_IdAndContractNumber(eq(hostId), anyString()))
                                .thenReturn(false);
                when(rentalContractRepository.save(any(RentalContract.class)))
                                .thenAnswer(invocation -> {
                                        RentalContract rc = invocation.getArgument(0);
                                        rc.setId(UUID.randomUUID());
                                        return rc;
                                });

                ConvertDepositToRentalRequest req = ConvertDepositToRentalRequest.builder()
                                .startDate(LocalDate.of(2026, 11, 20))
                                .endDate(LocalDate.of(2027, 11, 20))
                                .rent(new BigDecimal("4500000"))
                                .depositRequired(new BigDecimal("4500000"))
                                .cycleMonths(1)
                                .billingAnchor(1)
                                .build();


        RentalContractResponse res = service.convertFromDeposit(depositContract.getId(), req);

                assertNotNull(res);
                assertTrue(res.getContractNumber().startsWith("HDT-"));
                assertEquals(RentalStatus.ACTIVE, res.getStatus());
                assertEquals(depositContract.getId(), res.getConvertedFromDepositId());
                assertEquals("HDC-20261112-0001", res.getConvertedFromDepositNumber());
                assertEquals(1, res.getTenancies().size());
                assertEquals(room.getId(), res.getTenancies().get(0).getRoomId());
                assertEquals(DepositStatus.CONVERTED, depositContract.getStatus());

                verify(roomStateSyncService).syncRoomState(
                                eq(room),
                                eq(RoomStatus.RESERVED),
                                eq(RoomStatus.OCCUPIED),
                                anyString(),
                                eq(actorAccount));
        }

    @Test
        @DisplayName("TC-UC26-04: Ngoại lệ 2a - Ngày kết thúc <= ngày bắt đầu trả về 400 Bad Request")
        void testConvertFromDeposit_EndDateBeforeStartDate() {
                ConvertDepositToRentalRequest req = ConvertDepositToRentalRequest.builder()
                                .startDate(LocalDate.of(2026, 11, 20))
                                .endDate(LocalDate.of(2026, 11, 19))
                                .rent(new BigDecimal("4500000"))
                                .build();

                BadRequestException ex = assertThrows(BadRequestException.class,
                                () -> service.convertFromDeposit(depositContract.getId(), req));
                assertEquals(RentalContractMessages.END_DATE_MUST_BE_AFTER_START_DATE, ex.getMessage());
        }

        @Test
        @DisplayName("TC-UC26-05: Ngoại lệ 2b - Giá thuê <= 0 trả về 400 Bad Request")
        void testConvertFromDeposit_InvalidRent() {
                ConvertDepositToRentalRequest req = ConvertDepositToRentalRequest.builder()
                                .startDate(LocalDate.of(2026, 11, 20))
                                .endDate(LocalDate.of(2027, 11, 20))
                                .rent(BigDecimal.ZERO)
                                .build();

                BadRequestException ex = assertThrows(BadRequestException.class,
                                () -> service.convertFromDeposit(depositContract.getId(), req));
                assertEquals(RentalContractMessages.RENT_REQUIRED, ex.getMessage());
        }

    @Test

        @DisplayName("TC-UC26-08: Ngoại lệ 4a - Không tìm thấy hợp đồng cọc trả về 404 Not Found")
        void testConvertFromDeposit_DepositNotFound() {
                UUID randomId = UUID.randomUUID();
                when(depositContractRepository.findByIdAndHost_IdForUpdate(randomId, hostId))
                                .thenReturn(Optional.empty());

                ConvertDepositToRentalRequest req = ConvertDepositToRentalRequest.builder()
                                .startDate(LocalDate.of(2026, 11, 20))
                                .endDate(LocalDate.of(2027, 11, 20))
                                .rent(new BigDecimal("4500000"))
                                .build();

                ResourceNotFoundException ex = assertThrows(ResourceNotFoundException.class,
                                () -> service.convertFromDeposit(randomId, req));
                assertEquals(RentalContractMessages.DEPOSIT_NOT_FOUND, ex.getMessage());
        }


        @Test
        @DisplayName("TC-UC26-09: Ngoại lệ 4b - Cọc đã chuyển đổi trước đó trả về 409 Conflict")
        void testConvertFromDeposit_AlreadyConverted() {
                depositContract.setStatus(DepositStatus.CONVERTED);
                when(depositContractRepository.findByIdAndHost_IdForUpdate(depositContract.getId(), hostId))
                                .thenReturn(Optional.of(depositContract));

                ConvertDepositToRentalRequest req = ConvertDepositToRentalRequest.builder()
                                .startDate(LocalDate.of(2026, 11, 20))
                                .endDate(LocalDate.of(2027, 11, 20))
                                .rent(new BigDecimal("4500000"))
                                .build();

                ConflictException ex = assertThrows(ConflictException.class,
                                () -> service.convertFromDeposit(depositContract.getId(), req));
                assertEquals(RentalContractMessages.CONTRACT_ALREADY_CONVERTED, ex.getMessage());
        }

    @Test

    @DisplayName("TC-UC26-10: Ngoại lệ 4b - Cọc đã bị hủy trả về 409 Conflict")
    void testConvertFromDeposit_AlreadyCancelled() {
        depositContract.setStatus(DepositStatus.CANCELLED);
        when(depositContractRepository.findByIdAndHost_IdForUpdate(depositContract.getId(), hostId))
                .thenReturn(Optional.of(depositContract));

        ConvertDepositToRentalRequest req = ConvertDepositToRentalRequest.builder()
                .startDate(LocalDate.of(2026, 11, 20))
                .endDate(LocalDate.of(2027, 11, 20))
                .rent(new BigDecimal("4500000"))
                .build();

        ConflictException ex = assertThrows(ConflictException.class,
                () -> service.convertFromDeposit(depositContract.getId(), req));
        assertEquals(RentalContractMessages.CONTRACT_ALREADY_CANCELLED, ex.getMessage());
    }

        // =========================================================================
        // UC27: TEST CASES
        // =========================================================================

    @Test
    @DisplayName("TC-UC27-08: Lập hợp đồng thuê trực tiếp thành công (Luồng chính)")
    void testCreateRentalContract_Success() {
        when(customerRepository.findByIdAndHost_Id(customer.getId(), hostId)).thenReturn(Optional.of(customer));
        when(roomRepository.findByIdAndHostIdForUpdate(room.getId(), hostId)).thenReturn(Optional.of(room));
        when(depositContractRepository.existsByRoom_IdAndStatus(room.getId(), DepositStatus.RESERVED)).thenReturn(false);
        when(roomOccupancyChecker.hasActiveTenancy(room.getId())).thenReturn(false);
        when(contractRepository.existsByHost_IdAndContractNumber(eq(hostId), anyString())).thenReturn(false);
        when(rentalContractRepository.save(any(RentalContract.class))).thenAnswer(inv -> {
            RentalContract rc = inv.getArgument(0);
            rc.setId(UUID.randomUUID());
            return rc;
        });

        CreateRentalContractRequest req = CreateRentalContractRequest.builder()
                .customerId(customer.getId())
                .roomId(room.getId())
                .startDate(LocalDate.of(2026, 12, 1))
                .endDate(LocalDate.of(2027, 12, 1))
                .rent(new BigDecimal("5000000"))
                .depositRequired(new BigDecimal("5000000"))
                .cycleMonths(1)
                .billingAnchor(1)
                .build();

        RentalContractResponse res = service.createRentalContract(req);

        assertNotNull(res);
        assertTrue(res.getContractNumber().startsWith("HDT-"));
        assertEquals(RentalStatus.ACTIVE, res.getStatus());
        assertEquals(1, res.getTenancies().size());
        assertEquals(room.getId(), res.getTenancies().get(0).getRoomId());
        assertEquals(new BigDecimal("5000000"), res.getTenancies().get(0).getRent());

        verify(roomStateSyncService).syncRoomState(
                eq(room),
                eq(RoomStatus.VACANT),
                eq(RoomStatus.OCCUPIED),
                anyString(),
                eq(actorAccount)
        );
    }

    @Test

    @DisplayName("TC-UC27-03: Ngoại lệ 5a - Thiếu customerId hoặc roomId trả về 400 Bad Request")
    void testCreateRentalContract_MissingCustomerOrRoom() {
        CreateRentalContractRequest req = CreateRentalContractRequest.builder()
                .customerId(null)
                .roomId(room.getId())
                .startDate(LocalDate.of(2026, 12, 1))
                .endDate(LocalDate.of(2027, 12, 1))
                .rent(new BigDecimal("5000000"))
                .depositRequired(new BigDecimal("5000000"))
                .build();

        BadRequestException ex = assertThrows(BadRequestException.class, () -> service.createRentalContract(req));
        assertEquals(RentalContractMessages.CUSTOMER_ROOM_REQUIRED, ex.getMessage());
    }

        @Test
        @DisplayName("TC-UC27-04: Ngoại lệ 7a - rent <= 0 trả về 400 Bad Request")
        void testCreateRentalContract_InvalidRent() {
                CreateRentalContractRequest req = CreateRentalContractRequest.builder()
                                .customerId(customer.getId())
                                .roomId(room.getId())
                                .startDate(LocalDate.of(2026, 12, 1))
                                .endDate(LocalDate.of(2027, 12, 1))
                                .rent(BigDecimal.ZERO)
                                .depositRequired(new BigDecimal("5000000"))
                                .build();

                BadRequestException ex = assertThrows(BadRequestException.class,
                                () -> service.createRentalContract(req));
                assertEquals(RentalContractMessages.RENT_REQUIRED, ex.getMessage());
        }

    @Test

        @DisplayName("TC-UC27-05: Ngoại lệ 7b - endDate <= startDate trả về 400 Bad Request")
        void testCreateRentalContract_EndDateBeforeStartDate() {
                CreateRentalContractRequest req = CreateRentalContractRequest.builder()
                                .customerId(customer.getId())
                                .roomId(room.getId())
                                .startDate(LocalDate.of(2026, 12, 1))
                                .endDate(LocalDate.of(2026, 11, 30))
                                .rent(new BigDecimal("5000000"))
                                .depositRequired(new BigDecimal("5000000"))
                                .build();

                BadRequestException ex = assertThrows(BadRequestException.class,
                                () -> service.createRentalContract(req));
                assertEquals(RentalContractMessages.END_DATE_MUST_BE_AFTER_START_DATE, ex.getMessage());
        }

    @Test

    @DisplayName("TC-UC27-06: Ngoại lệ 9d - Phòng đã bị cọc hoặc có người thuê trả về 409 Conflict")
    void testCreateRentalContract_RoomNotVacant() {
        when(customerRepository.findByIdAndHost_Id(customer.getId(), hostId)).thenReturn(Optional.of(customer));
        when(roomRepository.findByIdAndHostIdForUpdate(room.getId(), hostId)).thenReturn(Optional.of(room));
        // Phòng đang có cọc giữ chỗ
        when(depositContractRepository.existsByRoom_IdAndStatus(room.getId(), DepositStatus.RESERVED)).thenReturn(true);

        CreateRentalContractRequest req = CreateRentalContractRequest.builder()
                .customerId(customer.getId())
                .roomId(room.getId())
                .startDate(LocalDate.of(2026, 12, 1))
                .endDate(LocalDate.of(2027, 12, 1))
                .rent(new BigDecimal("5000000"))
                .depositRequired(new BigDecimal("5000000"))
                .build();

        ConflictException ex = assertThrows(ConflictException.class, () -> service.createRentalContract(req));
        assertEquals(RentalContractMessages.ROOM_NOT_VACANT, ex.getMessage());
    }

    @Test

    @DisplayName("TC-UC27-07: Multi-tenancy - Khách hoặc phòng không thuộc Host trả về 404 Not Found")
    void testCreateRentalContract_CustomerNotFound() {
        when(customerRepository.findByIdAndHost_Id(customer.getId(), hostId)).thenReturn(Optional.empty());

        CreateRentalContractRequest req = CreateRentalContractRequest.builder()
                .customerId(customer.getId())
                .roomId(room.getId())
                .startDate(LocalDate.of(2026, 12, 1))
                .endDate(LocalDate.of(2027, 12, 1))
                .rent(new BigDecimal("5000000"))
                .depositRequired(new BigDecimal("5000000"))
                .build();

        ResourceNotFoundException ex = assertThrows(ResourceNotFoundException.class, () -> service.createRentalContract(req));
        assertEquals(DepositContractMessages.CUSTOMER_NOT_FOUND, ex.getMessage());
    }

    @Test

        @DisplayName("TC-UC27-10: Cập nhật thông tin hợp đồng đang ACTIVE thành công (Luồng thay thế 2)")
        void testUpdateActiveRentalContract_Success() {
                UUID rentalId = UUID.randomUUID();
                RentalContract rc = new RentalContract();
                rc.setId(rentalId);
                rc.setContractNumber("HDT-20261112-0001");
                rc.setHost(host);
                rc.setCustomer(customer);
                rc.setStartDate(LocalDate.of(2026, 12, 1));
                rc.setEndDate(LocalDate.of(2027, 12, 1));
                rc.setDepositRequired(new BigDecimal("5000000"));
                rc.setCycleMonths(1);
                rc.setBillingAnchor(1);
                rc.setStatus(RentalStatus.ACTIVE);

                when(rentalContractRepository.findByIdAndHost_IdForUpdate(rentalId, hostId))
                                .thenReturn(Optional.of(rc));
                when(rentalContractRepository.save(any(RentalContract.class))).thenAnswer(inv -> inv.getArgument(0));

                UpdateActiveRentalContractRequest req = UpdateActiveRentalContractRequest.builder()
                                .depositRequired(new BigDecimal("6000000"))
                                .cycleMonths(3)
                                .billingAnchor(15)
                                .build();

                RentalContractResponse res = service.updateActiveRentalContract(rentalId, req);

                assertNotNull(res);
                assertEquals(new BigDecimal("6000000"), rc.getDepositRequired());
                assertEquals(3, rc.getCycleMonths());
                assertEquals(15, rc.getBillingAnchor());
        }

        @Test
        @DisplayName("TC-UC27-11: Ngoại lệ 2e - Cập nhật hợp đồng đã thanh lý TERMINATED trả về 409 Conflict")
        void testUpdateActiveRentalContract_TerminatedConflict() {
                UUID rentalId = UUID.randomUUID();
                RentalContract rc = new RentalContract();
                rc.setId(rentalId);
                rc.setHost(host);
                rc.setStatus(RentalStatus.TERMINATED);

                when(rentalContractRepository.findByIdAndHost_IdForUpdate(rentalId, hostId))
                                .thenReturn(Optional.of(rc));

                UpdateActiveRentalContractRequest req = UpdateActiveRentalContractRequest.builder()
                                .cycleMonths(3)
                                .build();

                ConflictException ex = assertThrows(ConflictException.class,
                                () -> service.updateActiveRentalContract(rentalId, req));
                assertEquals(RentalContractMessages.CONTRACT_TERMINATED, ex.getMessage());
        }

        @Test
        @DisplayName("TC-UC27-13: Lỗi đồng bộ UC16 throw RuntimeException để rollback")
        void testCreateRentalContract_SyncRoomStateError() {
                when(customerRepository.findByIdAndHost_Id(customer.getId(), hostId)).thenReturn(Optional.of(customer));
                when(roomRepository.findByIdAndHostIdForUpdate(room.getId(), hostId)).thenReturn(Optional.of(room));
                when(depositContractRepository.existsByRoom_IdAndStatus(room.getId(), DepositStatus.RESERVED))
                                .thenReturn(false);
                when(roomOccupancyChecker.hasActiveTenancy(room.getId())).thenReturn(false);
                when(rentalContractRepository.save(any(RentalContract.class))).thenAnswer(inv -> {
                        RentalContract rc = inv.getArgument(0);
                        rc.setId(UUID.randomUUID());
                        return rc;
                });

                doThrow(new RuntimeException("Sync DB error")).when(roomStateSyncService).syncRoomState(
                                any(), any(), any(), any(), any());

                CreateRentalContractRequest req = CreateRentalContractRequest.builder()
                                .customerId(customer.getId())
                                .roomId(room.getId())
                                .startDate(LocalDate.of(2026, 12, 1))
                                .endDate(LocalDate.of(2027, 12, 1))
                                .rent(new BigDecimal("5000000"))
                                .depositRequired(new BigDecimal("5000000"))
                                .build();

                RuntimeException ex = assertThrows(RuntimeException.class, () -> service.createRentalContract(req));
                assertTrue(ex.getMessage().contains(RentalContractMessages.SYNC_ROOM_STATE_ERROR));
        }

        // =========================================================================
        // UC28: TEST CASES (Tra cứu và theo dõi hợp đồng thuê)
        // =========================================================================

        @Test
        @DisplayName("TC-UC28-06: Ngoại lệ 3g - startDateFrom > startDateTo ném BadRequestException")
        void testSearchRentalContracts_InvalidDateRange() {
                RentalContractFilterRequest filter = RentalContractFilterRequest.builder()
                                .startDateFrom(LocalDate.of(2027, 1, 1))
                                .startDateTo(LocalDate.of(2026, 1, 1))
                                .build();

                BadRequestException ex = assertThrows(BadRequestException.class,
                                () -> service.searchRentalContracts(filter, PageRequest.of(0, 10)));
                assertEquals(RentalContractMessages.DATE_RANGE_INVALID, ex.getMessage());
        }

        @Test
        @DisplayName("TC-UC28-03: Host tìm kiếm hợp đồng thành công trả về Page<RentalContractResponse>")
        @SuppressWarnings("unchecked")
        void testSearchRentalContracts_Success() {
                RentalContract rc = new RentalContract();
                rc.setId(UUID.randomUUID());
                rc.setContractNumber("HDT-20261113-0001");
                rc.setStatus(RentalStatus.ACTIVE);
                rc.setHost(host);
                rc.setCustomer(customer);
                rc.setStartDate(LocalDate.of(2026, 11, 1));
                rc.setEndDate(LocalDate.of(2027, 11, 1));

                Page<RentalContract> page = new PageImpl<>(List.of(rc), PageRequest.of(0, 10), 1);
                when(rentalContractRepository.findAll(any(Specification.class), any(Pageable.class)))
                                .thenReturn(page);

                RentalContractFilterRequest filter = RentalContractFilterRequest.builder()
                                .keyword("Nguyen")
                                .status(RentalStatus.ACTIVE)
                                .build();

                Page<RentalContractResponse> result = service.searchRentalContracts(filter, PageRequest.of(0, 10));

                assertNotNull(result);
                assertEquals(1, result.getTotalElements());
                assertEquals("HDT-20261113-0001", result.getContent().get(0).getContractNumber());
        }

        @Test
        @DisplayName("TC-UC28-08 & 09: Theo dõi hợp đồng sắp hết hạn trả về urgencyLevel chính xác")
        void testGetExpiringRentalContracts_Success() {
                LocalDate today = LocalDate.now();

                // Hợp đồng 1: còn 5 ngày -> CRITICAL
                RentalContract rc1 = new RentalContract();
                rc1.setId(UUID.randomUUID());
                rc1.setContractNumber("HDT-EXP-01");
                rc1.setStatus(RentalStatus.ACTIVE);
                rc1.setHost(host);
                rc1.setCustomer(customer);
                rc1.setEndDate(today.plusDays(5));

                // Hợp đồng 2: còn 12 ngày -> WARNING
                RentalContract rc2 = new RentalContract();
                rc2.setId(UUID.randomUUID());
                rc2.setContractNumber("HDT-EXP-02");
                rc2.setStatus(RentalStatus.ACTIVE);
                rc2.setHost(host);
                rc2.setCustomer(customer);
                rc2.setEndDate(today.plusDays(12));

                Page<RentalContract> page = new PageImpl<>(List.of(rc1, rc2), PageRequest.of(0, 10), 2);
                when(rentalContractRepository.findExpiringContracts(eq(hostId), eq(RentalStatus.ACTIVE), eq(today), any(LocalDate.class), any(Pageable.class)))
                                .thenReturn(page);

                Page<ExpiringRentalContractResponse> result = service.getExpiringRentalContracts(30, PageRequest.of(0, 10));

                assertNotNull(result);
                assertEquals(2, result.getTotalElements());

                ExpiringRentalContractResponse exp1 = result.getContent().get(0);
                assertEquals(5, exp1.getDaysRemaining());
                assertEquals("CRITICAL", exp1.getUrgencyLevel());

                ExpiringRentalContractResponse exp2 = result.getContent().get(1);
                assertEquals(12, exp2.getDaysRemaining());
                assertEquals("WARNING", exp2.getUrgencyLevel());
        }

        @Test
        @DisplayName("TC-UC28-08-COUNT: Đếm số lượng hợp đồng sắp hết hạn")
        void testCountExpiringRentalContracts_Success() {
                when(rentalContractRepository.countExpiringContracts(eq(hostId), eq(RentalStatus.ACTIVE), any(LocalDate.class), any(LocalDate.class)))
                                .thenReturn(3L);

                long count = service.countExpiringRentalContracts(30);
                assertEquals(3L, count);
        }

        @Test
        @DisplayName("TC-UC28-10: Cổng Customer getMyRentalContracts chỉ lấy hợp đồng của chính mình")
        void testGetMyRentalContracts_CustomerRole() {
                UUID customerId = UUID.randomUUID();
                Principal principal = new Principal(accountId, AccountRole.CUSTOMER, null, customerId);
                SessionIdentity identity = new SessionIdentity(UUID.randomUUID(), principal, null);
                var auth = UsernamePasswordAuthenticationToken.authenticated(identity, null, List.of());
                SecurityContextHolder.getContext().setAuthentication(auth);

                RentalContract rc = new RentalContract();
                rc.setId(UUID.randomUUID());
                rc.setContractNumber("HDT-CUST-001");
                rc.setStatus(RentalStatus.ACTIVE);
                rc.setHost(host);
                rc.setCustomer(customer);

                Page<RentalContract> page = new PageImpl<>(List.of(rc), PageRequest.of(0, 10), 1);
                when(rentalContractRepository.findAllByCustomer_Id(eq(customerId), any(Pageable.class)))
                                .thenReturn(page);

                Page<RentalContractResponse> result = service.getMyRentalContracts(PageRequest.of(0, 10));

                assertNotNull(result);
                assertEquals(1, result.getTotalElements());
                assertEquals("HDT-CUST-001", result.getContent().get(0).getContractNumber());
        }

        @Test
        @DisplayName("TC-UC28-12: Multi-tenancy - Host A xem hợp đồng Host B trả về 404 CONTRACT_NOT_FOUND")
        void testGetRentalContractDetail_HostIsolationNotFound() {
                UUID otherContractId = UUID.randomUUID();
                when(rentalContractRepository.findByIdAndHost_Id(otherContractId, hostId))
                                .thenReturn(Optional.empty());

                ResourceNotFoundException ex = assertThrows(ResourceNotFoundException.class,
                                () -> service.getRentalContractDetail(otherContractId));
                assertEquals(RentalContractMessages.CONTRACT_NOT_FOUND, ex.getMessage());
        }

        // =========================================================================
        // UC29: TEST CASES (Gia hạn hợp đồng thuê)
        // =========================================================================

        @Test
        @DisplayName("TC-UC29-04: Ngoại lệ 6b - Lý do gia hạn để trống ném BadRequestException")
        void testExtendRentalContract_BlankReason() {
                UUID contractId = UUID.randomUUID();
                ExtendRentalContractRequest req = ExtendRentalContractRequest.builder()
                                .newEndDate(LocalDate.of(2027, 12, 1))
                                .reason("   ")
                                .build();

                BadRequestException ex = assertThrows(BadRequestException.class,
                                () -> service.extendRentalContract(contractId, req));
                assertEquals(RentalContractMessages.EXTEND_REASON_REQUIRED, ex.getMessage());
        }

        @Test
        @DisplayName("TC-UC29-03: Ngoại lệ 3f - Hợp đồng không tồn tại hoặc của Host khác ném ResourceNotFoundException")
        void testExtendRentalContract_NotFound() {
                UUID contractId = UUID.randomUUID();
                when(rentalContractRepository.findByIdAndHost_IdForUpdate(contractId, hostId))
                                .thenReturn(Optional.empty());

                ExtendRentalContractRequest req = ExtendRentalContractRequest.builder()
                                .newEndDate(LocalDate.of(2027, 12, 1))
                                .reason("Gia hạn 1 năm")
                                .build();

                ResourceNotFoundException ex = assertThrows(ResourceNotFoundException.class,
                                () -> service.extendRentalContract(contractId, req));
                assertEquals(RentalContractMessages.CONTRACT_NOT_FOUND, ex.getMessage());
        }

        @Test
        @DisplayName("TC-UC29-06: Ngoại lệ 4d - Hợp đồng đã thanh lý TERMINATED ném ConflictException")
        void testExtendRentalContract_TerminatedConflict() {
                UUID contractId = UUID.randomUUID();
                RentalContract rc = new RentalContract();
                rc.setId(contractId);
                rc.setHost(host);
                rc.setStatus(RentalStatus.TERMINATED);

                when(rentalContractRepository.findByIdAndHost_IdForUpdate(contractId, hostId))
                                .thenReturn(Optional.of(rc));

                ExtendRentalContractRequest req = ExtendRentalContractRequest.builder()
                                .newEndDate(LocalDate.of(2027, 12, 1))
                                .reason("Khách muốn thuê tiếp")
                                .build();

                ConflictException ex = assertThrows(ConflictException.class,
                                () -> service.extendRentalContract(contractId, req));
                assertEquals(RentalContractMessages.EXTEND_TERMINATED_CONTRACT, ex.getMessage());
        }

        @Test
        @DisplayName("TC-UC29-05: Ngoại lệ 6a - newEndDate <= oldEndDate ném BadRequestException")
        void testExtendRentalContract_EndDateNotAfterOldEndDate() {
                UUID contractId = UUID.randomUUID();
                RentalContract rc = new RentalContract();
                rc.setId(contractId);
                rc.setHost(host);
                rc.setStatus(RentalStatus.ACTIVE);
                rc.setEndDate(LocalDate.of(2027, 1, 1));

                when(rentalContractRepository.findByIdAndHost_IdForUpdate(contractId, hostId))
                                .thenReturn(Optional.of(rc));

                ExtendRentalContractRequest req = ExtendRentalContractRequest.builder()
                                .newEndDate(LocalDate.of(2027, 1, 1))
                                .reason("Gia hạn cùng ngày")
                                .build();

                BadRequestException ex = assertThrows(BadRequestException.class,
                                () -> service.extendRentalContract(contractId, req));
                assertEquals(RentalContractMessages.EXTEND_END_DATE_INVALID, ex.getMessage());
        }

        @Test
        @DisplayName("TC-UC29-07: Ngoại lệ 8c - Phòng có lịch cọc giữ chỗ trong khoảng gia hạn mới ném ConflictException")
        void testExtendRentalContract_DepositConflict() {
                UUID contractId = UUID.randomUUID();
                LocalDate oldEnd = LocalDate.of(2027, 1, 1);
                LocalDate newEnd = LocalDate.of(2027, 7, 1);

                RentalContract rc = new RentalContract();
                rc.setId(contractId);
                rc.setHost(host);
                rc.setStatus(RentalStatus.ACTIVE);
                rc.setEndDate(oldEnd);

                RoomTenancy tenancy = new RoomTenancy();
                tenancy.setId(UUID.randomUUID());
                tenancy.setRoom(room);
                tenancy.setToDate(oldEnd);
                rc.addTenancy(tenancy);

                when(rentalContractRepository.findByIdAndHost_IdForUpdate(contractId, hostId))
                                .thenReturn(Optional.of(rc));
                when(roomRepository.findByIdAndHostIdForUpdate(room.getId(), hostId))
                                .thenReturn(Optional.of(room));
                when(depositContractRepository.existsConflictingDepositReservation(room.getId(), oldEnd, newEnd))
                                .thenReturn(true);

                ExtendRentalContractRequest req = ExtendRentalContractRequest.builder()
                                .newEndDate(newEnd)
                                .reason("Gia hạn 6 tháng")
                                .build();

                ConflictException ex = assertThrows(ConflictException.class,
                                () -> service.extendRentalContract(contractId, req));
                assertEquals(RentalContractMessages.ROOM_CONFLICT_IN_EXTENSION, ex.getMessage());
        }

        @Test
        @DisplayName("TC-UC29-08: Luồng chính - Gia hạn thành công tạo Amendment, cập nhật endDate và RoomTenancy")
        void testExtendRentalContract_Success() {
                UUID contractId = UUID.randomUUID();
                LocalDate oldEnd = LocalDate.of(2027, 1, 1);
                LocalDate newEnd = LocalDate.of(2027, 7, 1);

                RentalContract rc = new RentalContract();
                rc.setId(contractId);
                rc.setContractNumber("HDT-20261113-0099");
                rc.setHost(host);
                rc.setCustomer(customer);
                rc.setStatus(RentalStatus.ACTIVE);
                rc.setStartDate(LocalDate.of(2026, 1, 1));
                rc.setEndDate(oldEnd);

                RoomTenancy tenancy = new RoomTenancy();
                tenancy.setId(UUID.randomUUID());
                tenancy.setRoom(room);
                tenancy.setFromDate(LocalDate.of(2026, 1, 1));
                tenancy.setToDate(oldEnd);
                tenancy.setRent(new BigDecimal("5000000"));
                rc.addTenancy(tenancy);

                when(rentalContractRepository.findByIdAndHost_IdForUpdate(contractId, hostId))
                                .thenReturn(Optional.of(rc));
                when(roomRepository.findByIdAndHostIdForUpdate(room.getId(), hostId))
                                .thenReturn(Optional.of(room));
                when(depositContractRepository.existsConflictingDepositReservation(room.getId(), oldEnd, newEnd))
                                .thenReturn(false);
                when(roomTenancyRepository.existsConflictingTenancy(room.getId(), contractId, oldEnd, newEnd))
                                .thenReturn(false);
                when(rentalContractRepository.save(any(RentalContract.class))).thenAnswer(inv -> inv.getArgument(0));

                ExtendRentalContractRequest req = ExtendRentalContractRequest.builder()
                                .newEndDate(newEnd)
                                .reason("Khách tiếp tục ở thêm 6 tháng")
                                .build();

                RentalContractResponse response = service.extendRentalContract(contractId, req);

                assertNotNull(response);
                assertEquals(newEnd, rc.getEndDate());
                assertEquals(newEnd, tenancy.getToDate());
                assertEquals(RentalStatus.ACTIVE, rc.getStatus());
                assertEquals(1, rc.getAmendments().size());

                Amendment amendment = rc.getAmendments().get(0);
                assertEquals(oldEnd, amendment.getOldEndDate());
                assertEquals(newEnd, amendment.getNewEndDate());
                assertEquals("Khách tiếp tục ở thêm 6 tháng", amendment.getReason());
                assertEquals(actorAccount, amendment.getCreatedBy());
        }

        @Test
        @DisplayName("TC-UC29-11: getContractAmendments trả về danh sách phụ lục của hợp đồng")
        void testGetContractAmendments_Success() {
                UUID contractId = UUID.randomUUID();
                RentalContract rc = new RentalContract();
                rc.setId(contractId);
                rc.setHost(host);

                when(rentalContractRepository.findByIdAndHost_Id(contractId, hostId))
                                .thenReturn(Optional.of(rc));

                Amendment a1 = Amendment.builder()
                                .id(UUID.randomUUID())
                                .rentalContract(rc)
                                .oldEndDate(LocalDate.of(2027, 1, 1))
                                .newEndDate(LocalDate.of(2027, 7, 1))
                                .reason("Gia hạn lần 1")
                                .createdBy(actorAccount)
                                .build();

                when(amendmentRepository.findAllByRentalContract_IdOrderByRecordedAtDesc(contractId))
                                .thenReturn(List.of(a1));

                List<AmendmentResponse> result = service.getContractAmendments(contractId);

                assertNotNull(result);
                assertEquals(1, result.size());
                assertEquals(a1.getId(), result.get(0).getId());
                assertEquals("Gia hạn lần 1", result.get(0).getReason());
        }

        // =========================================================================
        // UC30: CHUYỂN PHÒNG THUÊ TESTS
        // =========================================================================

        @Test
        @DisplayName("TC-UC30-01: Chuyển phòng thiếu newRoomId ném BadRequestException")
        void testTransferRoom_MissingRoomId_ThrowsBadRequest() {
                UUID contractId = UUID.randomUUID();
                TransferRoomRequest req = TransferRoomRequest.builder()
                                .newRoomId(null)
                                .transferDate(LocalDate.now())
                                .newRent(new BigDecimal("4500000"))
                                .build();

                BadRequestException ex = assertThrows(BadRequestException.class,
                                () -> service.transferRoom(contractId, req));
                assertEquals(RentalContractMessages.TRANSFER_ROOM_REQUIRED, ex.getMessage());
        }

        @Test
        @DisplayName("TC-UC30-02: Chuyển phòng thiếu transferDate ném BadRequestException")
        void testTransferRoom_MissingTransferDate_ThrowsBadRequest() {
                UUID contractId = UUID.randomUUID();
                TransferRoomRequest req = TransferRoomRequest.builder()
                                .newRoomId(UUID.randomUUID())
                                .transferDate(null)
                                .newRent(new BigDecimal("4500000"))
                                .build();

                BadRequestException ex = assertThrows(BadRequestException.class,
                                () -> service.transferRoom(contractId, req));
                assertEquals(RentalContractMessages.TRANSFER_DATE_REQUIRED, ex.getMessage());
        }

        @Test
        @DisplayName("TC-UC30-03: Chuyển phòng với newRent <= 0 ném BadRequestException")
        void testTransferRoom_InvalidNewRent_ThrowsBadRequest() {
                UUID contractId = UUID.randomUUID();
                TransferRoomRequest req = TransferRoomRequest.builder()
                                .newRoomId(UUID.randomUUID())
                                .transferDate(LocalDate.now())
                                .newRent(BigDecimal.ZERO)
                                .build();

                BadRequestException ex = assertThrows(BadRequestException.class,
                                () -> service.transferRoom(contractId, req));
                assertEquals(RentalContractMessages.RENT_INVALID, ex.getMessage());
        }

        @Test
        @DisplayName("TC-UC30-04: Hợp đồng không tồn tại hoặc thuộc Host khác ném ResourceNotFoundException")
        void testTransferRoom_ContractNotFound_ThrowsResourceNotFound() {
                UUID contractId = UUID.randomUUID();
                when(rentalContractRepository.findByIdAndHost_IdForUpdate(contractId, hostId))
                                .thenReturn(Optional.empty());

                TransferRoomRequest req = TransferRoomRequest.builder()
                                .newRoomId(UUID.randomUUID())
                                .transferDate(LocalDate.now())
                                .newRent(new BigDecimal("4500000"))
                                .build();

                ResourceNotFoundException ex = assertThrows(ResourceNotFoundException.class,
                                () -> service.transferRoom(contractId, req));
                assertEquals(RentalContractMessages.CONTRACT_NOT_FOUND, ex.getMessage());
        }

        @Test
        @DisplayName("TC-UC30-05: Hợp đồng đã thanh lý TERMINATED ném ConflictException")
        void testTransferRoom_ContractTerminated_ThrowsConflict() {
                UUID contractId = UUID.randomUUID();
                RentalContract rc = new RentalContract();
                rc.setId(contractId);
                rc.setHost(host);
                rc.setStatus(RentalStatus.TERMINATED);

                when(rentalContractRepository.findByIdAndHost_IdForUpdate(contractId, hostId))
                                .thenReturn(Optional.of(rc));

                TransferRoomRequest req = TransferRoomRequest.builder()
                                .newRoomId(UUID.randomUUID())
                                .transferDate(LocalDate.now())
                                .newRent(new BigDecimal("4500000"))
                                .build();

                ConflictException ex = assertThrows(ConflictException.class,
                                () -> service.transferRoom(contractId, req));
                assertEquals(RentalContractMessages.TRANSFER_TERMINATED_CONTRACT, ex.getMessage());
        }

        @Test
        @DisplayName("TC-UC30-06: Chọn trùng phòng hiện tại đang thuê ném BadRequestException")
        void testTransferRoom_SameRoom_ThrowsBadRequest() {
                UUID contractId = UUID.randomUUID();
                RentalContract rc = new RentalContract();
                rc.setId(contractId);
                rc.setHost(host);
                rc.setStatus(RentalStatus.ACTIVE);
                rc.setStartDate(LocalDate.of(2026, 1, 1));
                rc.setEndDate(LocalDate.of(2027, 1, 1));

                RoomTenancy currentTenancy = new RoomTenancy();
                currentTenancy.setId(UUID.randomUUID());
                currentTenancy.setRoom(room);
                currentTenancy.setFromDate(LocalDate.of(2026, 1, 1));
                currentTenancy.setToDate(LocalDate.of(2027, 1, 1));
                currentTenancy.setRent(new BigDecimal("5000000"));
                rc.addTenancy(currentTenancy);

                when(rentalContractRepository.findByIdAndHost_IdForUpdate(contractId, hostId))
                                .thenReturn(Optional.of(rc));

                TransferRoomRequest req = TransferRoomRequest.builder()
                                .newRoomId(room.getId()) // Trùng phòng hiện tại
                                .transferDate(LocalDate.of(2026, 6, 1))
                                .newRent(new BigDecimal("5000000"))
                                .build();

                BadRequestException ex = assertThrows(BadRequestException.class,
                                () -> service.transferRoom(contractId, req));
                assertEquals(RentalContractMessages.TRANSFER_SAME_ROOM, ex.getMessage());
        }

        @Test
        @DisplayName("TC-UC30-07: Ngày chuyển ngoài thời hạn hợp đồng ném BadRequestException")
        void testTransferRoom_TransferDateOutOfRange_ThrowsBadRequest() {
                UUID contractId = UUID.randomUUID();
                RentalContract rc = new RentalContract();
                rc.setId(contractId);
                rc.setHost(host);
                rc.setStatus(RentalStatus.ACTIVE);
                rc.setStartDate(LocalDate.of(2026, 1, 1));
                rc.setEndDate(LocalDate.of(2027, 1, 1));

                RoomTenancy currentTenancy = new RoomTenancy();
                currentTenancy.setId(UUID.randomUUID());
                currentTenancy.setRoom(room);
                currentTenancy.setFromDate(LocalDate.of(2026, 1, 1));
                currentTenancy.setToDate(LocalDate.of(2027, 1, 1));
                rc.addTenancy(currentTenancy);

                when(rentalContractRepository.findByIdAndHost_IdForUpdate(contractId, hostId))
                                .thenReturn(Optional.of(rc));

                // Ngày chuyển sau ngày kết thúc hợp đồng
                TransferRoomRequest req = TransferRoomRequest.builder()
                                .newRoomId(UUID.randomUUID())
                                .transferDate(LocalDate.of(2027, 6, 1))
                                .newRent(new BigDecimal("5000000"))
                                .build();

                BadRequestException ex = assertThrows(BadRequestException.class,
                                () -> service.transferRoom(contractId, req));
                assertEquals(RentalContractMessages.TRANSFER_DATE_OUT_OF_RANGE, ex.getMessage());
        }

        @Test
        @DisplayName("TC-UC30-08: Phòng mới không còn trống VACANT ném ConflictException")
        void testTransferRoom_NewRoomNotVacant_ThrowsConflict() {
                UUID contractId = UUID.randomUUID();
                RentalContract rc = new RentalContract();
                rc.setId(contractId);
                rc.setHost(host);
                rc.setStatus(RentalStatus.ACTIVE);
                rc.setStartDate(LocalDate.of(2026, 1, 1));
                rc.setEndDate(LocalDate.of(2027, 1, 1));

                RoomTenancy currentTenancy = new RoomTenancy();
                currentTenancy.setId(UUID.randomUUID());
                currentTenancy.setRoom(room);
                currentTenancy.setFromDate(LocalDate.of(2026, 1, 1));
                currentTenancy.setToDate(LocalDate.of(2027, 1, 1));
                rc.addTenancy(currentTenancy);

                UUID newRoomId = UUID.randomUUID();
                Room newRoom = new Room();
                newRoom.setId(newRoomId);
                newRoom.setCode("P202");
                newRoom.setName("Phòng 202");
                newRoom.setMaintenance(true); // Đang bảo trì -> không VACANT

                when(rentalContractRepository.findByIdAndHost_IdForUpdate(contractId, hostId))
                                .thenReturn(Optional.of(rc));

                UUID oldRoomId = room.getId();
                UUID firstId = oldRoomId.compareTo(newRoomId) < 0 ? oldRoomId : newRoomId;
                UUID secondId = oldRoomId.compareTo(newRoomId) < 0 ? newRoomId : oldRoomId;
                Room r1 = firstId.equals(oldRoomId) ? room : newRoom;
                Room r2 = secondId.equals(oldRoomId) ? room : newRoom;

                when(roomRepository.findByIdAndHostIdForUpdate(firstId, hostId)).thenReturn(Optional.of(r1));
                when(roomRepository.findByIdAndHostIdForUpdate(secondId, hostId)).thenReturn(Optional.of(r2));

                TransferRoomRequest req = TransferRoomRequest.builder()
                                .newRoomId(newRoomId)
                                .transferDate(LocalDate.of(2026, 6, 1))
                                .newRent(new BigDecimal("5500000"))
                                .build();

                ConflictException ex = assertThrows(ConflictException.class,
                                () -> service.transferRoom(contractId, req));
                assertEquals(RentalContractMessages.ROOM_NOT_VACANT, ex.getMessage());
        }

        @Test
        @DisplayName("TC-UC30-09: Phòng mới có lịch cọc giữ chỗ RESERVED trong tương lai ném ConflictException")
        void testTransferRoom_NewRoomConflictDeposit_ThrowsConflict() {
                UUID contractId = UUID.randomUUID();
                LocalDate transferDate = LocalDate.of(2026, 6, 1);
                LocalDate endDate = LocalDate.of(2027, 1, 1);

                RentalContract rc = new RentalContract();
                rc.setId(contractId);
                rc.setHost(host);
                rc.setStatus(RentalStatus.ACTIVE);
                rc.setStartDate(LocalDate.of(2026, 1, 1));
                rc.setEndDate(endDate);

                RoomTenancy currentTenancy = new RoomTenancy();
                currentTenancy.setId(UUID.randomUUID());
                currentTenancy.setRoom(room);
                currentTenancy.setFromDate(LocalDate.of(2026, 1, 1));
                currentTenancy.setToDate(endDate);
                rc.addTenancy(currentTenancy);

                UUID newRoomId = UUID.randomUUID();
                Room newRoom = new Room();
                newRoom.setId(newRoomId);
                newRoom.setCode("P202");
                newRoom.setName("Phòng 202");
                newRoom.setMaintenance(false);

                when(rentalContractRepository.findByIdAndHost_IdForUpdate(contractId, hostId))
                                .thenReturn(Optional.of(rc));

                UUID oldRoomId = room.getId();
                UUID firstId = oldRoomId.compareTo(newRoomId) < 0 ? oldRoomId : newRoomId;
                UUID secondId = oldRoomId.compareTo(newRoomId) < 0 ? newRoomId : oldRoomId;
                Room r1 = firstId.equals(oldRoomId) ? room : newRoom;
                Room r2 = secondId.equals(oldRoomId) ? room : newRoom;

                when(roomRepository.findByIdAndHostIdForUpdate(firstId, hostId)).thenReturn(Optional.of(r1));
                when(roomRepository.findByIdAndHostIdForUpdate(secondId, hostId)).thenReturn(Optional.of(r2));

                when(depositContractRepository.existsConflictingDepositReservationInPeriod(newRoomId, transferDate, endDate))
                                .thenReturn(true);

                TransferRoomRequest req = TransferRoomRequest.builder()
                                .newRoomId(newRoomId)
                                .transferDate(transferDate)
                                .newRent(new BigDecimal("5500000"))
                                .build();

                ConflictException ex = assertThrows(ConflictException.class,
                                () -> service.transferRoom(contractId, req));
                assertEquals(RentalContractMessages.ROOM_CONFLICT_IN_TRANSFER, ex.getMessage());
        }

        @Test
        @DisplayName("TC-UC30-10: Luồng chính - Chuyển phòng thành công, đóng lượt ở cũ, tạo lượt ở mới, đồng bộ trạng thái 2 phòng")
        void testTransferRoom_Success() {
                UUID contractId = UUID.randomUUID();
                LocalDate startDate = LocalDate.of(2026, 1, 1);
                LocalDate endDate = LocalDate.of(2027, 1, 1);
                LocalDate transferDate = LocalDate.of(2026, 6, 1);
                BigDecimal newRent = new BigDecimal("6000000");

                RentalContract rc = new RentalContract();
                rc.setId(contractId);
                rc.setContractNumber("HDT-20260101-001");
                rc.setHost(host);
                rc.setCustomer(customer);
                rc.setStatus(RentalStatus.ACTIVE);
                rc.setStartDate(startDate);
                rc.setEndDate(endDate);

                RoomTenancy oldTenancy = new RoomTenancy();
                oldTenancy.setId(UUID.randomUUID());
                oldTenancy.setRoom(room);
                oldTenancy.setFromDate(startDate);
                oldTenancy.setToDate(endDate);
                oldTenancy.setRent(new BigDecimal("5000000"));
                rc.addTenancy(oldTenancy);

                UUID newRoomId = UUID.randomUUID();
                Room newRoom = new Room();
                newRoom.setId(newRoomId);
                newRoom.setCode("P202");
                newRoom.setName("Phòng 202");
                newRoom.setMaintenance(false);

                when(rentalContractRepository.findByIdAndHost_IdForUpdate(contractId, hostId))
                                .thenReturn(Optional.of(rc));

                UUID oldRoomId = room.getId();
                UUID firstId = oldRoomId.compareTo(newRoomId) < 0 ? oldRoomId : newRoomId;
                UUID secondId = oldRoomId.compareTo(newRoomId) < 0 ? newRoomId : oldRoomId;
                Room r1 = firstId.equals(oldRoomId) ? room : newRoom;
                Room r2 = secondId.equals(oldRoomId) ? room : newRoom;

                when(roomRepository.findByIdAndHostIdForUpdate(firstId, hostId)).thenReturn(Optional.of(r1));
                when(roomRepository.findByIdAndHostIdForUpdate(secondId, hostId)).thenReturn(Optional.of(r2));

                when(depositContractRepository.existsConflictingDepositReservationInPeriod(newRoomId, transferDate, endDate))
                                .thenReturn(false);
                when(roomTenancyRepository.existsOverlappingTenancy(newRoomId, contractId, transferDate, endDate))
                                .thenReturn(false);
                when(rentalContractRepository.save(any(RentalContract.class))).thenAnswer(inv -> inv.getArgument(0));

                TransferRoomRequest req = TransferRoomRequest.builder()
                                .newRoomId(newRoomId)
                                .transferDate(transferDate)
                                .newRent(newRent)
                                .handoverNote("Khách muốn chuyển sang phòng rộng hơn")
                                .oldRoomElectricityIndex(new BigDecimal("1250.0"))
                                .oldRoomWaterIndex(new BigDecimal("45.0"))
                                .newRoomElectricityIndex(new BigDecimal("320.0"))
                                .newRoomWaterIndex(new BigDecimal("12.0"))
                                .build();

                RentalContractResponse response = service.transferRoom(contractId, req);

                assertNotNull(response);
                assertEquals(RentalStatus.ACTIVE, rc.getStatus());
                assertEquals(2, rc.getTenancies().size());

                // Kiểm tra lượt ở cũ
                assertEquals(transferDate, oldTenancy.getToDate());
                assertEquals(new BigDecimal("1250.0"), oldTenancy.getEndElectricityIndex());
                assertEquals(new BigDecimal("45.0"), oldTenancy.getEndWaterIndex());
                assertEquals("Khách muốn chuyển sang phòng rộng hơn", oldTenancy.getHandoverNote());

                // Kiểm tra lượt ở mới
                RoomTenancy newTenancy = rc.getTenancies().get(1);
                assertEquals(newRoom, newTenancy.getRoom());
                assertEquals(transferDate, newTenancy.getFromDate());
                assertEquals(endDate, newTenancy.getToDate());
                assertEquals(newRent, newTenancy.getRent());
                assertEquals(new BigDecimal("320.0"), newTenancy.getStartElectricityIndex());
                assertEquals(new BigDecimal("12.0"), newTenancy.getStartWaterIndex());

                // Kiểm tra gọi đồng bộ trạng thái phòng UC16 cho cả 2 phòng
                verify(roomStateSyncService).syncRoomState(
                                eq(room), eq(RoomStatus.OCCUPIED), eq(RoomStatus.VACANT),
                                contains("Chuyển phòng: Khách chuyển sang phòng P202"), eq(actorAccount));
                verify(roomStateSyncService).syncRoomState(
                                eq(newRoom), eq(RoomStatus.VACANT), eq(RoomStatus.OCCUPIED),
                                contains("Chuyển phòng: Tiếp nhận khách từ phòng P101"), eq(actorAccount));
        }

        @Test
        @DisplayName("TC-UC30-11: getAvailableRoomsForTransfer loại trừ phòng hiện tại")
        void testGetAvailableRoomsForTransfer_Success() {
                UUID contractId = UUID.randomUUID();
                RentalContract rc = new RentalContract();
                rc.setId(contractId);
                rc.setHost(host);
                rc.setEndDate(LocalDate.of(2027, 1, 1));

                RoomTenancy currentTenancy = new RoomTenancy();
                currentTenancy.setId(UUID.randomUUID());
                currentTenancy.setRoom(room);
                currentTenancy.setToDate(LocalDate.of(2027, 1, 1));
                rc.addTenancy(currentTenancy);

                UUID room2Id = UUID.randomUUID();
                Room room2 = new Room();
                room2.setId(room2Id);
                room2.setCode("P202");
                room2.setName("Phòng 202");
                room2.setMaintenance(false);

                when(rentalContractRepository.findByIdAndHost_Id(contractId, hostId))
                                .thenReturn(Optional.of(rc));
                when(roomRepository.searchRooms(hostId, null, null, null, null))
                                .thenReturn(List.of(room, room2));

                var result = service.getAvailableRoomsForTransfer(contractId);

                assertNotNull(result);
                assertEquals(1, result.size());
                assertEquals(room2Id, result.get(0).getId());
                assertEquals("P202", result.get(0).getCode());
        }

        // =========================================================================
        // UC31: THANH LÝ HỢP ĐỒNG THUÊ (FC-06-12 & FC-09-21)
        // =========================================================================

        @Test
        @DisplayName("TC-UC31-01: Thanh lý hợp đồng thành công khi hoàn lại tiền cọc (refundDue > 0)")
        void testTerminateRentalContract_Success_RefundPositive() {
                UUID contractId = UUID.randomUUID();
                RentalContract rc = new RentalContract();
                rc.setId(contractId);
                rc.setContractNumber("HDT-20261115-0001");
                rc.setHost(host);
                rc.setStatus(RentalStatus.ACTIVE);
                rc.setStartDate(LocalDate.now().minusMonths(6));
                rc.setEndDate(LocalDate.now().plusMonths(6));
                rc.setDepositRequired(new BigDecimal("5000000"));

                RoomTenancy currentTenancy = new RoomTenancy();
                currentTenancy.setId(UUID.randomUUID());
                currentTenancy.setRoom(room);
                currentTenancy.setFromDate(LocalDate.now().minusMonths(6));
                currentTenancy.setToDate(rc.getEndDate());
                rc.addTenancy(currentTenancy);

                TerminateRentalContractRequest req = new TerminateRentalContractRequest();
                req.setEndedAt(LocalDate.now());
                req.setReason("Khách trả phòng đúng hạn");
                req.setDebtRemaining(new BigDecimal("1000000"));
                req.setDeductionAmount(new BigDecimal("500000"));
                req.setDeductionReason("Hỏng bóng đèn");

                when(rentalContractRepository.findByIdAndHost_IdForUpdate(contractId, hostId))
                                .thenReturn(Optional.of(rc));
                when(roomRepository.findByIdAndHostIdForUpdate(room.getId(), hostId))
                                .thenReturn(Optional.of(room));
                when(terminationRecordRepository.save(any(TerminationRecord.class)))
                                .thenAnswer(invocation -> invocation.getArgument(0));

                TerminationRecordResponse response = service.terminateRentalContract(contractId, req);

                assertNotNull(response);
                assertEquals(new BigDecimal("5000000"), response.getDepositHeld());
                assertEquals(new BigDecimal("1000000"), response.getDebtRemaining());
                assertEquals(new BigDecimal("500000"), response.getDeductionAmount());
                assertEquals(new BigDecimal("3500000"), response.getRefundDue()); // 5000000 - 1000000 - 500000 = 3500000
                assertEquals("Khách trả phòng đúng hạn", response.getReason());
                assertEquals(SettlementStatus.CONFIRMED, response.getStatus());

                // Kiểm tra trạng thái HĐ được chuyển sang TERMINATED
                assertEquals(RentalStatus.TERMINATED, rc.getStatus());
                assertEquals(LocalDate.now(), currentTenancy.getToDate());

                // Kiểm tra giải phóng phòng về VACANT
                verify(roomStateSyncService).syncRoomState(
                                eq(room),
                                eq(RoomStatus.OCCUPIED),
                                eq(RoomStatus.VACANT),
                                anyString(),
                                any()
                );

                // Kiểm tra đồng bộ phân hệ tài chính
                verify(settlementFinanceSyncService).syncSettlementFinance(any(TerminationRecord.class));
        }

        @Test
        @DisplayName("TC-UC31-02: Thanh lý hợp đồng thành công khi khách phải nộp bù (refundDue < 0)")
        void testTerminateRentalContract_Success_RefundNegative() {
                UUID contractId = UUID.randomUUID();
                RentalContract rc = new RentalContract();
                rc.setId(contractId);
                rc.setContractNumber("HDT-20261115-0002");
                rc.setHost(host);
                rc.setStatus(RentalStatus.ACTIVE);
                rc.setStartDate(LocalDate.now().minusMonths(6));
                rc.setEndDate(LocalDate.now().plusMonths(6));
                rc.setDepositRequired(new BigDecimal("2000000"));

                RoomTenancy currentTenancy = new RoomTenancy();
                currentTenancy.setId(UUID.randomUUID());
                currentTenancy.setRoom(room);
                currentTenancy.setFromDate(LocalDate.now().minusMonths(6));
                currentTenancy.setToDate(rc.getEndDate());
                rc.addTenancy(currentTenancy);

                TerminateRentalContractRequest req = new TerminateRentalContractRequest();
                req.setEndedAt(LocalDate.now());
                req.setReason("Khách trả phòng sớm nợ tiền nhà");
                req.setDebtRemaining(new BigDecimal("3000000"));
                req.setDeductionAmount(new BigDecimal("500000"));
                req.setDeductionReason("Vỡ cửa kính");

                when(rentalContractRepository.findByIdAndHost_IdForUpdate(contractId, hostId))
                                .thenReturn(Optional.of(rc));
                when(roomRepository.findByIdAndHostIdForUpdate(room.getId(), hostId))
                                .thenReturn(Optional.of(room));
                when(terminationRecordRepository.save(any(TerminationRecord.class)))
                                .thenAnswer(invocation -> invocation.getArgument(0));

                TerminationRecordResponse response = service.terminateRentalContract(contractId, req);

                assertNotNull(response);
                assertEquals(new BigDecimal("-1500000"), response.getRefundDue()); // 2tr - 3tr - 0.5tr = -1.5tr
                assertEquals(RentalStatus.TERMINATED, rc.getStatus());
        }

        @Test
        @DisplayName("TC-UC31-03: Lỗi khi bỏ trống ngày kết thúc thực tế endedAt")
        void testTerminateRentalContract_MissingEndedAt() {
                UUID contractId = UUID.randomUUID();
                TerminateRentalContractRequest req = new TerminateRentalContractRequest();
                req.setReason("Lý do");

                BadRequestException ex = assertThrows(BadRequestException.class,
                                () -> service.terminateRentalContract(contractId, req));
                assertEquals(RentalContractMessages.TERMINATE_ENDED_AT_REQUIRED, ex.getMessage());
        }

        @Test
        @DisplayName("TC-UC31-04: Lỗi khi bỏ trống lý do thanh lý")
        void testTerminateRentalContract_MissingReason() {
                UUID contractId = UUID.randomUUID();
                TerminateRentalContractRequest req = new TerminateRentalContractRequest();
                req.setEndedAt(LocalDate.now());
                req.setReason("   ");

                BadRequestException ex = assertThrows(BadRequestException.class,
                                () -> service.terminateRentalContract(contractId, req));
                assertEquals(RentalContractMessages.TERMINATE_REASON_REQUIRED, ex.getMessage());
        }

        @Test
        @DisplayName("TC-UC31-05: Lỗi khi tiền nợ hoặc tiền khấu trừ âm")
        void testTerminateRentalContract_NegativeAmounts() {
                UUID contractId = UUID.randomUUID();
                TerminateRentalContractRequest req = new TerminateRentalContractRequest();
                req.setEndedAt(LocalDate.now());
                req.setReason("Lý do");
                req.setDebtRemaining(new BigDecimal("-500000"));

                BadRequestException ex = assertThrows(BadRequestException.class,
                                () -> service.terminateRentalContract(contractId, req));
                assertEquals(RentalContractMessages.DEDUCTION_AMOUNT_INVALID, ex.getMessage());
        }

        @Test
        @DisplayName("TC-UC31-05b: Lỗi khi công nợ hoặc khấu trừ vượt giới hạn 999.999.999.999 VNĐ")
        void testTerminateRentalContract_ExceedsMaxMoneyAmount() {
                UUID contractId = UUID.randomUUID();
                TerminateRentalContractRequest debtReq = new TerminateRentalContractRequest();
                debtReq.setEndedAt(LocalDate.now());
                debtReq.setReason("Lý do");
                debtReq.setDebtRemaining(new BigDecimal("1000000000000"));

                BadRequestException debtEx = assertThrows(BadRequestException.class,
                                () -> service.terminateRentalContract(contractId, debtReq));
                assertEquals(RentalContractMessages.DEBT_MAX_EXCEEDED, debtEx.getMessage());

                TerminateRentalContractRequest deductionReq = new TerminateRentalContractRequest();
                deductionReq.setEndedAt(LocalDate.now());
                deductionReq.setReason("Lý do");
                deductionReq.setDeductionAmount(new BigDecimal("1000000000000"));
                deductionReq.setDeductionReason("Hư hại lớn");

                BadRequestException deductionEx = assertThrows(BadRequestException.class,
                                () -> service.terminateRentalContract(contractId, deductionReq));
                assertEquals(RentalContractMessages.DEDUCTION_MAX_EXCEEDED, deductionEx.getMessage());
        }

        @Test
        @DisplayName("UC31_FUNC_005: getRentalContractDetail và terminateRentalContract trích xuất đúng tổng công nợ 3.150.000 VNĐ")
        void testTerminateRentalContract_UC31_FUNC_005_AutoExtractDebtFromInvoices() {
                DashboardDebtRepository debtRepo = mock(DashboardDebtRepository.class);
                RentalContractServiceImpl svcWithDebt = new RentalContractServiceImpl(
                                rentalContractRepository,
                                depositContractRepository,
                                roomRepository,
                                contractRepository,
                                accountRepository,
                                roomStateSyncService,
                                hostRepository,
                                customerRepository,
                                roomOccupancyChecker,
                                amendmentRepository,
                                roomTenancyRepository,
                                terminationRecordRepository,
                                settlementFinanceSyncService,
                                null,
                                debtRepo);

                UUID contractId = UUID.randomUUID();
                RentalContract rc = new RentalContract();
                rc.setId(contractId);
                rc.setContractNumber("HDT-2026-005");
                rc.setHost(host);
                rc.setStatus(RentalStatus.ACTIVE);
                rc.setStartDate(LocalDate.now().minusMonths(4));
                rc.setEndDate(LocalDate.now().plusMonths(8));
                rc.setDepositRequired(new BigDecimal("4500000"));

                RoomTenancy currentTenancy = new RoomTenancy();
                currentTenancy.setId(UUID.randomUUID());
                currentTenancy.setRoom(room);
                currentTenancy.setFromDate(LocalDate.now().minusMonths(4));
                currentTenancy.setToDate(rc.getEndDate());
                rc.addTenancy(currentTenancy);

                var unpaidList = List.of(
                                vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.UnpaidInvoiceSummaryResponse.builder()
                                                .invoiceId(UUID.randomUUID())
                                                .invoiceNumber("INV-002")
                                                .totalAmount(new BigDecimal("4500000"))
                                                .paidAmount(new BigDecimal("2000000"))
                                                .remainingAmount(new BigDecimal("2500000"))
                                                .paymentStatus("PARTIALLY_PAID")
                                                .build(),
                                vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.UnpaidInvoiceSummaryResponse.builder()
                                                .invoiceId(UUID.randomUUID())
                                                .invoiceNumber("INV-003")
                                                .totalAmount(new BigDecimal("650000"))
                                                .paidAmount(BigDecimal.ZERO)
                                                .remainingAmount(new BigDecimal("650000"))
                                                .paymentStatus("UNPAID")
                                                .build());
                when(debtRepo.summarizeContractDebt(hostId, contractId))
                                .thenReturn(new DashboardDebtRepository.ContractDebtSummary(
                                                new BigDecimal("3150000"), unpaidList));
                when(debtRepo.calculateActualDepositHeld(hostId, contractId, null))
                                .thenReturn(new BigDecimal("4500000"));

                when(rentalContractRepository.findByIdAndHost_Id(contractId, hostId))
                                .thenReturn(Optional.of(rc));
                var detail = svcWithDebt.getRentalContractDetail(contractId);
                assertEquals(new BigDecimal("3150000"), detail.getOutstandingDebt());
                assertEquals(2, detail.getUnpaidInvoices().size());
                assertEquals(new BigDecimal("4500000"), detail.getDepositHeld());

                when(rentalContractRepository.findByIdAndHost_IdForUpdate(contractId, hostId))
                                .thenReturn(Optional.of(rc));
                when(roomRepository.findByIdAndHostIdForUpdate(room.getId(), hostId))
                                .thenReturn(Optional.of(room));
                when(terminationRecordRepository.save(any(TerminationRecord.class)))
                                .thenAnswer(invocation -> invocation.getArgument(0));

                TerminateRentalContractRequest req = new TerminateRentalContractRequest();
                req.setEndedAt(LocalDate.now());
                req.setReason("Thanh lý quyết toán theo công nợ hóa đơn");
                req.setDebtRemaining(null);
                req.setDeductionAmount(BigDecimal.ZERO);

                TerminationRecordResponse response = svcWithDebt.terminateRentalContract(contractId, req);
                assertEquals(new BigDecimal("3150000"), response.getDebtRemaining());
                assertEquals(new BigDecimal("1350000"), response.getRefundDue());
        }

        @Test
        @DisplayName("UC31_FUNC_006: Tiền cọc đang giữ (depositHeld) lấy đúng số tiền ĐÃ THU thực tế (2tr thay vì 5tr cam kết)")
        void testTerminateRentalContract_UC31_FUNC_006_ActualDepositHeld() {
                DashboardDebtRepository debtRepo = mock(DashboardDebtRepository.class);
                RentalContractServiceImpl svcWithDebt = new RentalContractServiceImpl(
                                rentalContractRepository, depositContractRepository, roomRepository, contractRepository,
                                accountRepository, roomStateSyncService, hostRepository, customerRepository,
                                roomOccupancyChecker, amendmentRepository, roomTenancyRepository,
                                terminationRecordRepository, settlementFinanceSyncService, null, debtRepo);

                UUID contractId = UUID.randomUUID();
                RentalContract rc = new RentalContract();
                rc.setId(contractId);
                rc.setContractNumber("HDT-2026-006");
                rc.setHost(host);
                rc.setStatus(RentalStatus.ACTIVE);
                rc.setStartDate(LocalDate.now().minusMonths(3));
                rc.setEndDate(LocalDate.now().plusMonths(9));
                rc.setDepositRequired(new BigDecimal("5000000"));

                RoomTenancy currentTenancy = new RoomTenancy();
                currentTenancy.setId(UUID.randomUUID());
                currentTenancy.setRoom(room);
                currentTenancy.setFromDate(LocalDate.now().minusMonths(3));
                currentTenancy.setToDate(rc.getEndDate());
                rc.addTenancy(currentTenancy);

                when(debtRepo.summarizeContractDebt(hostId, contractId))
                                .thenReturn(DashboardDebtRepository.ContractDebtSummary.empty());
                when(debtRepo.calculateActualDepositHeld(hostId, contractId, null))
                                .thenReturn(new BigDecimal("2000000"));
                when(rentalContractRepository.findByIdAndHost_Id(contractId, hostId))
                                .thenReturn(Optional.of(rc));
                when(rentalContractRepository.findByIdAndHost_IdForUpdate(contractId, hostId))
                                .thenReturn(Optional.of(rc));
                when(roomRepository.findByIdAndHostIdForUpdate(room.getId(), hostId))
                                .thenReturn(Optional.of(room));
                when(terminationRecordRepository.save(any(TerminationRecord.class)))
                                .thenAnswer(invocation -> invocation.getArgument(0));

                var detail = svcWithDebt.getRentalContractDetail(contractId);
                assertEquals(new BigDecimal("2000000"), detail.getDepositHeld());

                TerminateRentalContractRequest req = new TerminateRentalContractRequest();
                req.setEndedAt(LocalDate.now());
                req.setReason("Thanh lý hoàn đúng cọc thực thu");
                req.setDebtRemaining(BigDecimal.ZERO);
                req.setDeductionAmount(BigDecimal.ZERO);

                TerminationRecordResponse response = svcWithDebt.terminateRentalContract(contractId, req);
                assertEquals(new BigDecimal("2000000"), response.getDepositHeld());
                assertEquals(new BigDecimal("2000000"), response.getRefundDue());
        }

        @Test
        @DisplayName("UC31_FUNC_007 & 008 & 009: Cho phép endedAt lùi quá khứ hoặc vượt endDate dự kiến và ghi đúng lý do RoomStateRecord")
        void testTerminateRentalContract_UC31_FUNC_007_008_009() {
                UUID contractId = UUID.randomUUID();
                LocalDate today = LocalDate.now(java.time.ZoneId.of("Asia/Ho_Chi_Minh"));
                RentalContract rc = new RentalContract();
                rc.setId(contractId);
                rc.setContractNumber("HD-2026-888");
                rc.setHost(host);
                rc.setStatus(RentalStatus.ACTIVE);
                rc.setStartDate(today.minusMonths(12));
                rc.setEndDate(today.minusDays(19)); // đã quá endDate dự kiến (UC31_FUNC_008)
                rc.setDepositRequired(new BigDecimal("3000000"));

                RoomTenancy currentTenancy = new RoomTenancy();
                currentTenancy.setId(UUID.randomUUID());
                currentTenancy.setRoom(room);
                currentTenancy.setFromDate(today.minusMonths(12));
                currentTenancy.setToDate(rc.getEndDate());
                rc.addTenancy(currentTenancy);

                when(rentalContractRepository.findByIdAndHost_IdForUpdate(contractId, hostId))
                                .thenReturn(Optional.of(rc));
                when(roomRepository.findByIdAndHostIdForUpdate(room.getId(), hostId))
                                .thenReturn(Optional.of(room));
                when(terminationRecordRepository.save(any(TerminationRecord.class)))
                                .thenAnswer(invocation -> invocation.getArgument(0));

                LocalDate endedAt = today.minusDays(3); // lùi về 3 ngày trước (UC31_FUNC_007) nhưng vẫn > endDate (UC31_FUNC_008)
                TerminateRentalContractRequest req = new TerminateRentalContractRequest();
                req.setEndedAt(endedAt);
                req.setReason("Khách bàn giao phòng");
                req.setDebtRemaining(BigDecimal.ZERO);
                req.setDeductionAmount(BigDecimal.ZERO);

                TerminationRecordResponse response = service.terminateRentalContract(contractId, req);
                assertEquals(endedAt, response.getEndedAt());
                assertEquals(endedAt, currentTenancy.getToDate());
                verify(roomStateSyncService).syncRoomState(
                                eq(room),
                                eq(RoomStatus.OCCUPIED),
                                eq(RoomStatus.VACANT),
                                org.mockito.ArgumentMatchers.startsWith("Thanh lý hợp đồng thuê HD-2026-888"),
                                any());
        }

        @Test
        @DisplayName("TC-UC31-06: Lỗi khi có tiền khấu trừ nhưng không nhập lý do khấu trừ")
        void testTerminateRentalContract_DeductionWithoutReason() {
                UUID contractId = UUID.randomUUID();
                TerminateRentalContractRequest req = new TerminateRentalContractRequest();
                req.setEndedAt(LocalDate.now());
                req.setReason("Lý do");
                req.setDeductionAmount(new BigDecimal("500000"));
                req.setDeductionReason("   ");

                BadRequestException ex = assertThrows(BadRequestException.class,
                                () -> service.terminateRentalContract(contractId, req));
                assertEquals(RentalContractMessages.DEDUCTION_REASON_REQUIRED, ex.getMessage());
        }

        @Test
        @DisplayName("TC-UC31-07: Lỗi khi endedAt nằm ngoài khoảng hợp lệ (trước fromDate hoặc ở tương lai)")
        void testTerminateRentalContract_EndedAtOutOfRange() {
                UUID contractId = UUID.randomUUID();
                RentalContract rc = new RentalContract();
                rc.setId(contractId);
                rc.setHost(host);
                rc.setStatus(RentalStatus.ACTIVE);
                rc.setStartDate(LocalDate.now().minusDays(5));
                rc.setEndDate(LocalDate.now().plusMonths(6));

                RoomTenancy currentTenancy = new RoomTenancy();
                currentTenancy.setId(UUID.randomUUID());
                currentTenancy.setRoom(room);
                currentTenancy.setFromDate(LocalDate.now().minusDays(5));
                currentTenancy.setToDate(rc.getEndDate());
                rc.addTenancy(currentTenancy);

                // Case 1: endedAt trước fromDate
                TerminateRentalContractRequest reqBefore = new TerminateRentalContractRequest();
                reqBefore.setEndedAt(LocalDate.now().minusDays(10));
                reqBefore.setReason("Lý do");

                when(rentalContractRepository.findByIdAndHost_IdForUpdate(contractId, hostId))
                                .thenReturn(Optional.of(rc));

                BadRequestException ex1 = assertThrows(BadRequestException.class,
                                () -> service.terminateRentalContract(contractId, reqBefore));
                assertEquals(RentalContractMessages.TERMINATE_ENDED_AT_INVALID, ex1.getMessage());

                // Case 2: endedAt ở tương lai
                TerminateRentalContractRequest reqFuture = new TerminateRentalContractRequest();
                reqFuture.setEndedAt(LocalDate.now().plusDays(2));
                reqFuture.setReason("Lý do");

                BadRequestException ex2 = assertThrows(BadRequestException.class,
                                () -> service.terminateRentalContract(contractId, reqFuture));
                assertEquals(RentalContractMessages.TERMINATE_ENDED_AT_INVALID, ex2.getMessage());
        }

        @Test
        @DisplayName("TC-UC31-08: Lỗi khi hợp đồng đã thanh lý trước đó")
        void testTerminateRentalContract_AlreadyTerminated() {
                UUID contractId = UUID.randomUUID();
                RentalContract rc = new RentalContract();
                rc.setId(contractId);
                rc.setHost(host);
                rc.setStatus(RentalStatus.TERMINATED);

                when(rentalContractRepository.findByIdAndHost_IdForUpdate(contractId, hostId))
                                .thenReturn(Optional.of(rc));

                TerminateRentalContractRequest req = new TerminateRentalContractRequest();
                req.setEndedAt(LocalDate.now());
                req.setReason("Lý do");

                ConflictException ex = assertThrows(ConflictException.class,
                                () -> service.terminateRentalContract(contractId, req));
                assertEquals(RentalContractMessages.TERMINATE_ALREADY_TERMINATED, ex.getMessage());
        }

        @Test
        @DisplayName("TC-UC31-09: Lấy biên bản thanh lý thành công")
        void testGetTerminationRecord_Success() {
                UUID contractId = UUID.randomUUID();
                RentalContract rc = new RentalContract();
                rc.setId(contractId);
                rc.setHost(host);
                rc.setStatus(RentalStatus.TERMINATED);

                TerminationRecord record = TerminationRecord.builder()
                                .id(UUID.randomUUID())
                                .rentalContract(rc)
                                .depositHeld(new BigDecimal("5000000"))
                                .debtRemaining(BigDecimal.ZERO)
                                .deductionAmount(BigDecimal.ZERO)
                                .refundDue(new BigDecimal("5000000"))
                                .reason("Thanh lý đúng hạn")
                                .status(SettlementStatus.CONFIRMED)
                                .recordedAt(java.time.Instant.now())
                                .createdBy(actorAccount)
                                .build();

                when(rentalContractRepository.findByIdAndHost_Id(contractId, hostId))
                                .thenReturn(Optional.of(rc));
                when(terminationRecordRepository.findByRentalContract_Id(contractId))
                                .thenReturn(Optional.of(record));

                TerminationRecordResponse response = service.getTerminationRecord(contractId);

                assertNotNull(response);
                assertEquals(new BigDecimal("5000000"), response.getRefundDue());
                assertEquals("Thanh lý đúng hạn", response.getReason());
        }

        @Test
        @DisplayName("TC-UC31-10: Lấy biên bản thanh lý không tìm thấy (404)")
        void testGetTerminationRecord_NotFound() {
                UUID contractId = UUID.randomUUID();
                RentalContract rc = new RentalContract();
                rc.setId(contractId);
                rc.setHost(host);

                when(rentalContractRepository.findByIdAndHost_Id(contractId, hostId))
                                .thenReturn(Optional.of(rc));
                when(terminationRecordRepository.findByRentalContract_Id(contractId))
                                .thenReturn(Optional.empty());

                ResourceNotFoundException ex = assertThrows(ResourceNotFoundException.class,
                                () -> service.getTerminationRecord(contractId));
                assertEquals(RentalContractMessages.TERMINATION_RECORD_NOT_FOUND, ex.getMessage());
        }

        @Test
        @DisplayName("TC-UC31-11: Customer xem biên bản thanh lý hợp đồng của chính mình")
        void testGetTerminationRecord_CustomerSuccess() {
                UUID customerId = customer.getId();
                Principal customerPrincipal = new Principal(UUID.randomUUID(), AccountRole.CUSTOMER, null, customerId);
                SessionIdentity customerIdentity = new SessionIdentity(UUID.randomUUID(), customerPrincipal, "sess-cust");
                SecurityContextHolder.getContext().setAuthentication(
                                new UsernamePasswordAuthenticationToken(customerIdentity, null, List.of()));

                UUID contractId = UUID.randomUUID();
                RentalContract rc = new RentalContract();
                rc.setId(contractId);
                rc.setHost(host);
                rc.setCustomer(customer);
                rc.setContractNumber("HDT-20261220-2736");
                rc.setStatus(RentalStatus.TERMINATED);

                TerminationRecord record = TerminationRecord.builder()
                                .id(UUID.randomUUID())
                                .rentalContract(rc)
                                .endedAt(LocalDate.now())
                                .depositHeld(new BigDecimal("3000000"))
                                .debtRemaining(new BigDecimal("500000"))
                                .deductionAmount(BigDecimal.ZERO)
                                .refundDue(new BigDecimal("2500000"))
                                .reason("Hết hạn hợp đồng")
                                .status(SettlementStatus.CONFIRMED)
                                .recordedAt(java.time.Instant.now())
                                .createdBy(null)
                                .build();

                when(rentalContractRepository.findByIdAndCustomer_Id(contractId, customerId))
                                .thenReturn(Optional.of(rc));
                when(terminationRecordRepository.findByRentalContract_Id(contractId))
                                .thenReturn(Optional.of(record));

                TerminationRecordResponse response = service.getTerminationRecord(contractId);

                assertNotNull(response);
                assertEquals("HDT-20261220-2736", response.getContractNumber());
                assertEquals(new BigDecimal("2500000"), response.getRefundDue());
                assertNull(response.getCreatedByName());
        }

        @Test
        @DisplayName("TC-UC31-12: Customer không thể xem biên bản thanh lý của hợp đồng khác")
        void testGetTerminationRecord_CustomerForbiddenOtherContract() {
                UUID otherCustomerId = UUID.randomUUID();
                Principal customerPrincipal = new Principal(UUID.randomUUID(), AccountRole.CUSTOMER, null, otherCustomerId);
                SessionIdentity customerIdentity = new SessionIdentity(UUID.randomUUID(), customerPrincipal, "sess-cust2");
                SecurityContextHolder.getContext().setAuthentication(
                                new UsernamePasswordAuthenticationToken(customerIdentity, null, List.of()));

                UUID contractId = UUID.randomUUID();
                when(rentalContractRepository.findByIdAndCustomer_Id(contractId, otherCustomerId))
                                .thenReturn(Optional.empty());

                ResourceNotFoundException ex = assertThrows(ResourceNotFoundException.class,
                                () -> service.getTerminationRecord(contractId));
                assertEquals(RentalContractMessages.CONTRACT_NOT_FOUND, ex.getMessage());
        }

        @Test
        @DisplayName("TC-UC31-13: getTerminationRecord phải có @Transactional(readOnly = true) để tránh LazyInitializationException")
        void testGetTerminationRecord_HasReadOnlyTransactional() throws NoSuchMethodException {
                var method = RentalContractServiceImpl.class.getMethod("getTerminationRecord", UUID.class);
                var tx = method.getAnnotation(org.springframework.transaction.annotation.Transactional.class);
                assertNotNull(tx, "getTerminationRecord must be annotated with @Transactional");
                assertTrue(tx.readOnly(), "getTerminationRecord should use readOnly = true");
        }
}
