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
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.UpdateActiveRentalContractRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.AmendmentResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.ExpiringRentalContractResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.RentalContractResponse;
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
                roomTenancyRepository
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
}
