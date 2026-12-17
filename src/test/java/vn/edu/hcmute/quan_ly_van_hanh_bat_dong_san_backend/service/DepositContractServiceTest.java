package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AccountRole;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.DepositContractMessages;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.CancelDepositContractRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.CreateDepositContractRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.DepositContractFilterRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.UpdateDepositContractRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.DepositContractResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.AuthFailure;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.BadRequestException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.ConflictException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.PropertyOperationException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.ResourceNotFoundException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.ContractParties;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl.ContractDocumentDataExtractor;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.Principal;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.SessionIdentity;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl.DepositContractServiceImpl;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class DepositContractServiceTest {

    private DepositContractRepository depositContractRepository;
    private ContractRepository contractRepository;
    private RoomRepository roomRepository;
    private CustomerRepository customerRepository;
    private HostRepository hostRepository;
    private AccountRepository accountRepository;
    private RoomStateSyncService roomStateSyncService;
    private RoomOccupancyChecker roomOccupancyChecker;

    private final SecurityAuditLogJpaRepository auditRepository = mock(SecurityAuditLogJpaRepository.class);
    private DepositContractServiceImpl service;

    private UUID hostId;
    private UUID accountId;
    private Host host;
    private Customer customer;
    private Room room1;
    private Room room2;
    private Account actorAccount;

    @BeforeEach
    void setUp() {
        depositContractRepository = mock(DepositContractRepository.class);
        contractRepository = mock(ContractRepository.class);
        roomRepository = mock(RoomRepository.class);
        customerRepository = mock(CustomerRepository.class);
        hostRepository = mock(HostRepository.class);
        accountRepository = mock(AccountRepository.class);
        roomStateSyncService = mock(RoomStateSyncService.class);
        roomOccupancyChecker = mock(RoomOccupancyChecker.class);

        service = new DepositContractServiceImpl(
                depositContractRepository,
                contractRepository,
                roomRepository,
                customerRepository,
                hostRepository,
                accountRepository,
                roomStateSyncService,
                roomOccupancyChecker, null, null, auditRepository
        );

        hostId = UUID.randomUUID();
        accountId = UUID.randomUUID();

        // Giả lập Host
        host = mock(Host.class);
        when(host.getId()).thenReturn(hostId);
        when(host.getBusinessName()).thenReturn("Nhà trọ Hòa Bình");
        when(host.getOfficeAddress()).thenReturn("123 Võ Văn Ngân, Thủ Đức");

        // Giả lập Customer
        customer = mock(Customer.class);
        when(customer.getId()).thenReturn(UUID.randomUUID());
        when(customer.getFullName()).thenReturn("Nguyễn Văn A");
        when(customer.getPhone()).thenReturn("0912345678");
        when(customer.getIdentityNo()).thenReturn("079201000123");

        // Giả lập Room 1
        Floor floor = mock(Floor.class);
        Building building = mock(Building.class);
        when(floor.getLevel()).thenReturn(1);
        when(floor.getBuilding()).thenReturn(building);
        when(building.getName()).thenReturn("Tòa A");

        room1 = mock(Room.class);
        when(room1.getId()).thenReturn(UUID.randomUUID());
        when(room1.getCode()).thenReturn("P101");
        when(room1.getName()).thenReturn("Phòng 101");
        when(room1.getFloor()).thenReturn(floor);
        when(room1.getArea()).thenReturn(new BigDecimal("25.00"));
        when(room1.getDefaultRent()).thenReturn(new BigDecimal("3500000.00"));
        when(room1.getDefaultDeposit()).thenReturn(new BigDecimal("3500000.00"));
        when(room1.getMaintenance()).thenReturn(false);

        // Giả lập Room 2
        room2 = mock(Room.class);
        when(room2.getId()).thenReturn(UUID.randomUUID());
        when(room2.getCode()).thenReturn("P102");
        when(room2.getName()).thenReturn("Phòng 102");
        when(room2.getFloor()).thenReturn(floor);
        when(room2.getArea()).thenReturn(new BigDecimal("30.00"));
        when(room2.getDefaultRent()).thenReturn(new BigDecimal("4000000.00"));
        when(room2.getDefaultDeposit()).thenReturn(new BigDecimal("4000000.00"));
        when(room2.getMaintenance()).thenReturn(false);

        // Giả lập Actor Account
        actorAccount = mock(Account.class);
        when(actorAccount.getId()).thenReturn(accountId);

        // Đăng nhập phiên Host mặc định
        setHostAuthentication(hostId, accountId);

        when(hostRepository.findById(hostId)).thenReturn(Optional.of(host));
        when(accountRepository.findById(accountId)).thenReturn(Optional.of(actorAccount));
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    private void setHostAuthentication(UUID hId, UUID aId) {
        var principal = new Principal(aId, AccountRole.HOST, hId, null);
        var identity = new SessionIdentity(UUID.randomUUID(), principal, "host_user");
        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(identity, null, List.of())
        );
    }

    @Test
    @DisplayName("TC01: Luồng chính - Lập hợp đồng đặt cọc thành công, kích hoạt UC16 đồng bộ trạng thái phòng")
    void tc01_createDepositContract_success() {
        CreateDepositContractRequest req = CreateDepositContractRequest.builder()
                .customerId(customer.getId())
                .roomId(room1.getId())
                .amountRequired(new BigDecimal("2000000"))
                .reservedFrom(LocalDate.now())
                .moveInDate(LocalDate.now().plusDays(7))
                .note("Cọc giữ chỗ 1 tuần")
                .build();

        when(customerRepository.findByIdAndHost_Id(customer.getId(), hostId)).thenReturn(Optional.of(customer));
        when(roomRepository.findByIdAndHostIdWithHierarchy(room1.getId(), hostId)).thenReturn(Optional.of(room1));
        when(depositContractRepository.existsByRoom_IdAndStatus(room1.getId(), DepositStatus.RESERVED)).thenReturn(false);
        when(roomOccupancyChecker.hasActiveTenancy(room1.getId())).thenReturn(false);
        when(contractRepository.existsByHost_IdAndContractNumber(eq(hostId), anyString())).thenReturn(false);

        when(depositContractRepository.save(any(DepositContract.class))).thenAnswer(invocation -> {
            DepositContract dc = invocation.getArgument(0);
            ReflectionTestUtils.setField(dc, "id", UUID.randomUUID());
            return dc;
        });

        DepositContractResponse res = service.createDepositContract(req);

        assertNotNull(res);
        assertNotNull(res.getId());
        assertTrue(res.getContractNumber().startsWith("HDC-"));
        assertEquals(DepositStatus.RESERVED, res.getStatus());
        assertEquals(customer.getId(), res.getCustomerId());
        assertEquals(room1.getId(), res.getRoomId());
        assertEquals(new BigDecimal("2000000"), res.getAmountRequired());

        // Kiểm tra UC16 được gọi chuyển phòng VACANT -> RESERVED
        verify(roomStateSyncService, times(1)).syncRoomState(
                eq(room1),
                eq(RoomStatus.VACANT),
                eq(RoomStatus.RESERVED),
                startsWith("Lập hợp đồng đặt cọc"),
                eq(actorAccount)
        );
    }

    @Test
    @DisplayName("TC02: Ngoại lệ 5a - Thiếu khách thuê hoặc phòng đặt cọc")
    void tc02_missingCustomerOrRoom_throwsBadRequest() {
        CreateDepositContractRequest reqNoCustomer = CreateDepositContractRequest.builder()
                .customerId(null)
                .roomId(room1.getId())
                .amountRequired(new BigDecimal("1000000"))
                .reservedFrom(LocalDate.now())
                .moveInDate(LocalDate.now().plusDays(5))
                .build();

        BadRequestException ex1 = assertThrows(BadRequestException.class, () -> service.createDepositContract(reqNoCustomer));
        assertEquals(DepositContractMessages.CUSTOMER_ROOM_REQUIRED, ex1.getMessage());

        CreateDepositContractRequest reqNoRoom = CreateDepositContractRequest.builder()
                .customerId(customer.getId())
                .roomId(null)
                .amountRequired(new BigDecimal("1000000"))
                .reservedFrom(LocalDate.now())
                .moveInDate(LocalDate.now().plusDays(5))
                .build();

        BadRequestException ex2 = assertThrows(BadRequestException.class, () -> service.createDepositContract(reqNoRoom));
        assertEquals(DepositContractMessages.CUSTOMER_ROOM_REQUIRED, ex2.getMessage());
    }

    @Test
    @DisplayName("TC03: Ngoại lệ 7a - Tiền cọc <= 0 hoặc để trống")
    void tc03_invalidAmount_throwsBadRequest() {
        CreateDepositContractRequest reqZero = CreateDepositContractRequest.builder()
                .customerId(customer.getId())
                .roomId(room1.getId())
                .amountRequired(BigDecimal.ZERO)
                .reservedFrom(LocalDate.now())
                .moveInDate(LocalDate.now().plusDays(5))
                .build();

        BadRequestException ex = assertThrows(BadRequestException.class, () -> service.createDepositContract(reqZero));
        assertEquals(DepositContractMessages.DEPOSIT_AMOUNT_INVALID, ex.getMessage());
    }

    @Test
    @DisplayName("TC04: Ngoại lệ 7b - Ngày nhận phòng trước ngày đặt cọc")
    void tc04_moveInBeforeReserved_throwsBadRequest() {
        CreateDepositContractRequest reqInvalidDate = CreateDepositContractRequest.builder()
                .customerId(customer.getId())
                .roomId(room1.getId())
                .amountRequired(new BigDecimal("1000000"))
                .reservedFrom(LocalDate.now().plusDays(5))
                .moveInDate(LocalDate.now().plusDays(3))
                .build();

        BadRequestException ex = assertThrows(BadRequestException.class, () -> service.createDepositContract(reqInvalidDate));
        assertEquals(DepositContractMessages.MOVE_IN_DATE_INVALID, ex.getMessage());
    }

    @Test
    @DisplayName("TC05: Ngoại lệ 9d - Phòng không còn trống (đã cọc / đang thuê / đang bảo trì)")
    void tc05_roomNotVacant_throwsConflict() {
        CreateDepositContractRequest req = CreateDepositContractRequest.builder()
                .customerId(customer.getId())
                .roomId(room1.getId())
                .amountRequired(new BigDecimal("1000000"))
                .reservedFrom(LocalDate.now())
                .moveInDate(LocalDate.now().plusDays(5))
                .build();

        when(customerRepository.findByIdAndHost_Id(customer.getId(), hostId)).thenReturn(Optional.of(customer));
        when(roomRepository.findByIdAndHostIdWithHierarchy(room1.getId(), hostId)).thenReturn(Optional.of(room1));

        // Trường hợp 1: Phòng đã được cọc trước đó
        when(depositContractRepository.existsByRoom_IdAndStatus(room1.getId(), DepositStatus.RESERVED)).thenReturn(true);
        ConflictException ex1 = assertThrows(ConflictException.class, () -> service.createDepositContract(req));
        assertEquals(DepositContractMessages.ROOM_NOT_VACANT, ex1.getMessage());

        // Trường hợp 2: Phòng đang được thuê
        when(depositContractRepository.existsByRoom_IdAndStatus(room1.getId(), DepositStatus.RESERVED)).thenReturn(false);
        when(roomOccupancyChecker.hasActiveTenancy(room1.getId())).thenReturn(true);
        ConflictException ex2 = assertThrows(ConflictException.class, () -> service.createDepositContract(req));
        assertEquals(DepositContractMessages.ROOM_NOT_VACANT, ex2.getMessage());

        // Trường hợp 3: Phòng đang bảo trì
        when(roomOccupancyChecker.hasActiveTenancy(room1.getId())).thenReturn(false);
        when(room1.getMaintenance()).thenReturn(true);
        ConflictException ex3 = assertThrows(ConflictException.class, () -> service.createDepositContract(req));
        assertEquals(DepositContractMessages.ROOM_NOT_VACANT, ex3.getMessage());
    }

    @Test
    @DisplayName("TC06: Multi-tenancy - Khách hoặc phòng không thuộc quyền quản lý của Host")
    void tc06_multiTenancy_customerOrRoomNotFound_throwsNotFound() {
        CreateDepositContractRequest req = CreateDepositContractRequest.builder()
                .customerId(UUID.randomUUID())
                .roomId(room1.getId())
                .amountRequired(new BigDecimal("1000000"))
                .reservedFrom(LocalDate.now())
                .moveInDate(LocalDate.now().plusDays(5))
                .build();

        // Khách thuộc Host khác
        when(customerRepository.findByIdAndHost_Id(any(UUID.class), eq(hostId))).thenReturn(Optional.empty());
        ResourceNotFoundException ex1 = assertThrows(ResourceNotFoundException.class, () -> service.createDepositContract(req));
        assertEquals(DepositContractMessages.CUSTOMER_NOT_FOUND, ex1.getMessage());

        // Phòng thuộc Host khác
        when(customerRepository.findByIdAndHost_Id(any(UUID.class), eq(hostId))).thenReturn(Optional.of(customer));
        when(roomRepository.findByIdAndHostIdWithHierarchy(any(UUID.class), eq(hostId))).thenReturn(Optional.empty());
        ResourceNotFoundException ex2 = assertThrows(ResourceNotFoundException.class, () -> service.createDepositContract(req));
        assertEquals(DepositContractMessages.ROOM_NOT_FOUND, ex2.getMessage());
    }

    @Test
    @DisplayName("TC07: Luồng thay thế 1 - Cập nhật hợp đồng đặt cọc giữ nguyên phòng")
    void tc07_updateDepositContract_sameRoom_success() {
        UUID contractId = UUID.randomUUID();
        DepositContract existingContract = new DepositContract();
        existingContract.setHost(host);
        existingContract.setPartySnapshot(ContractParties.builder()
                .customerName("Lê Hoàng Nam").phone("0911222333").build());
        when(customer.getPhone()).thenReturn("0999888777");
        existingContract.setCustomer(customer);
        existingContract.setRoom(room1);
        existingContract.setContractNumber("HDC-20261108-0001");
        existingContract.setStatus(DepositStatus.RESERVED);
        existingContract.setAmountRequired(new BigDecimal("1500000"));
        existingContract.setReservedFrom(LocalDate.now());
        existingContract.setMoveInDate(LocalDate.now().plusDays(5));

        when(depositContractRepository.findByIdAndHost_Id(contractId, hostId)).thenReturn(Optional.of(existingContract));
        when(customerRepository.findByIdAndHost_Id(customer.getId(), hostId)).thenReturn(Optional.of(customer));
        when(depositContractRepository.save(any(DepositContract.class))).thenAnswer(i -> i.getArgument(0));

        UpdateDepositContractRequest updateReq = UpdateDepositContractRequest.builder()
                .customerId(customer.getId())
                .roomId(room1.getId())
                .amountRequired(new BigDecimal("2500000"))
                .reservedFrom(LocalDate.now())
                .moveInDate(LocalDate.now().plusDays(10))
                .note("Đã tăng tiền cọc")
                .build();

        DepositContractResponse res = service.updateDepositContract(contractId, updateReq);

        assertNotNull(res);
        assertEquals("0911222333", res.getPartySnapshot().phone());
        assertEquals("0999888777", res.getCustomerPhone());
        assertNull(res.getPartySnapshot().identityNo());
        verifyNoInteractions(auditRepository);
        assertEquals(new BigDecimal("2500000"), res.getAmountRequired());
        assertEquals("HDC-20261108-0001", res.getContractNumber());
        assertEquals(room1.getId(), res.getRoomId());

        // Không đổi phòng nên UC16 không kích hoạt đổi trạng thái phòng
        verifyNoInteractions(roomStateSyncService);
    }

    @Test
    @DisplayName("TC08: Luồng thay thế 2 - Cập nhật hợp đồng đặt cọc đổi sang phòng trống khác, kích hoạt UC16 cho cả 2 phòng")
    void tc08_updateDepositContract_changeRoom_success() {
        UUID contractId = UUID.randomUUID();
        DepositContract existingContract = new DepositContract();
        existingContract.setHost(host);
        existingContract.setCustomer(customer);
        existingContract.setRoom(room1);
        existingContract.setContractNumber("HDC-20261108-0001");
        existingContract.setStatus(DepositStatus.RESERVED);
        existingContract.setAmountRequired(new BigDecimal("1500000"));
        existingContract.setReservedFrom(LocalDate.now());
        existingContract.setMoveInDate(LocalDate.now().plusDays(5));

        when(depositContractRepository.findByIdAndHost_Id(contractId, hostId)).thenReturn(Optional.of(existingContract));
        when(customerRepository.findByIdAndHost_Id(customer.getId(), hostId)).thenReturn(Optional.of(customer));
        when(roomRepository.findByIdAndHostIdWithHierarchy(room2.getId(), hostId)).thenReturn(Optional.of(room2));

        // Phòng 2 đang trống
        when(depositContractRepository.existsByRoom_IdAndStatus(room2.getId(), DepositStatus.RESERVED)).thenReturn(false);
        when(roomOccupancyChecker.hasActiveTenancy(room2.getId())).thenReturn(false);
        when(room2.getMaintenance()).thenReturn(false);

        when(depositContractRepository.save(any(DepositContract.class))).thenAnswer(i -> i.getArgument(0));

        UpdateDepositContractRequest updateReq = UpdateDepositContractRequest.builder()
                .customerId(customer.getId())
                .roomId(room2.getId()) // Đổi sang room2
                .amountRequired(new BigDecimal("2000000"))
                .reservedFrom(LocalDate.now())
                .moveInDate(LocalDate.now().plusDays(7))
                .note("Đổi sang phòng 102 rộng hơn")
                .build();

        DepositContractResponse res = service.updateDepositContract(contractId, updateReq);

        assertNotNull(res);
        assertEquals(room2.getId(), res.getRoomId());
        assertEquals(new BigDecimal("2000000"), res.getAmountRequired());

        // Kiểm tra UC16: Phòng cũ (room1) RESERVED -> VACANT
        verify(roomStateSyncService, times(1)).syncRoomState(
                eq(room1),
                eq(RoomStatus.RESERVED),
                eq(RoomStatus.VACANT),
                contains("Đổi phòng"),
                eq(actorAccount)
        );

        // Kiểm tra UC16: Phòng mới (room2) VACANT -> RESERVED
        verify(roomStateSyncService, times(1)).syncRoomState(
                eq(room2),
                eq(RoomStatus.VACANT),
                eq(RoomStatus.RESERVED),
                contains("Đổi sang phòng này"),
                eq(actorAccount)
        );
    }

    @Test
    @DisplayName("TC09: Ngoại lệ 4f - Cập nhật đổi sang phòng mới nhưng phòng mới không còn trống")
    void tc09_newRoomNotVacant_throwsConflict() {
        UUID contractId = UUID.randomUUID();
        DepositContract existingContract = new DepositContract();
        existingContract.setHost(host);
        existingContract.setCustomer(customer);
        existingContract.setRoom(room1);
        existingContract.setStatus(DepositStatus.RESERVED);

        when(depositContractRepository.findByIdAndHost_Id(contractId, hostId)).thenReturn(Optional.of(existingContract));
        when(customerRepository.findByIdAndHost_Id(customer.getId(), hostId)).thenReturn(Optional.of(customer));
        when(roomRepository.findByIdAndHostIdWithHierarchy(room2.getId(), hostId)).thenReturn(Optional.of(room2));

        // Phòng 2 bị người khác đặt cọc
        when(depositContractRepository.existsByRoom_IdAndStatus(room2.getId(), DepositStatus.RESERVED)).thenReturn(true);

        UpdateDepositContractRequest updateReq = UpdateDepositContractRequest.builder()
                .customerId(customer.getId())
                .roomId(room2.getId())
                .amountRequired(new BigDecimal("2000000"))
                .reservedFrom(LocalDate.now())
                .moveInDate(LocalDate.now().plusDays(7))
                .build();

        ConflictException ex = assertThrows(ConflictException.class, () -> service.updateDepositContract(contractId, updateReq));
        assertEquals(DepositContractMessages.NEW_ROOM_NOT_VACANT, ex.getMessage());
        verifyNoInteractions(roomStateSyncService);
    }

    @Test
    @DisplayName("TC10: Ngoại lệ 3e - Cập nhật hợp đồng đặt cọc đã CONVERTED hoặc CANCELLED")
    void tc10_cannotModifyFinishedContract_throwsConflict() {
        UUID contractId = UUID.randomUUID();
        DepositContract convertedContract = new DepositContract();
        convertedContract.setHost(host);
        convertedContract.setStatus(DepositStatus.CONVERTED);

        when(depositContractRepository.findByIdAndHost_Id(contractId, hostId)).thenReturn(Optional.of(convertedContract));

        UpdateDepositContractRequest updateReq = UpdateDepositContractRequest.builder()
                .customerId(customer.getId())
                .roomId(room1.getId())
                .amountRequired(new BigDecimal("2000000"))
                .reservedFrom(LocalDate.now())
                .moveInDate(LocalDate.now().plusDays(7))
                .build();

        ConflictException ex = assertThrows(ConflictException.class, () -> service.updateDepositContract(contractId, updateReq));
        assertEquals(DepositContractMessages.CONTRACT_CANNOT_EDIT, ex.getMessage());
    }

    @Test
    @DisplayName("TC11: Lấy danh sách phòng khả dụng - Chỉ trả về phòng VACANT (không cọc, không thuê, không bảo trì)")
    void tc11_getAvailableRooms_filtersVacantOnly() {
        when(roomRepository.searchRooms(hostId, null, null, null, null)).thenReturn(List.of(room1, room2));

        // room1: VACANT
        when(depositContractRepository.existsByRoom_IdAndStatus(room1.getId(), DepositStatus.RESERVED)).thenReturn(false);
        when(roomOccupancyChecker.hasActiveTenancy(room1.getId())).thenReturn(false);

        // room2: Đã bị đặt cọc
        when(depositContractRepository.existsByRoom_IdAndStatus(room2.getId(), DepositStatus.RESERVED)).thenReturn(true);

        var availableRooms = service.getAvailableRoomsForDeposit();
        assertEquals(1, availableRooms.size());
        assertEquals(room1.getId(), availableRooms.get(0).getId());
        assertEquals("P101", availableRooms.get(0).getCode());
    }

    @Test
    @DisplayName("TC12: Danh sách và chi tiết hợp đồng đặt cọc")
    void tc12_searchAndDetail_success() {
        UUID contractId = UUID.randomUUID();
        DepositContract contract = new DepositContract();
        ReflectionTestUtils.setField(contract, "id", contractId);
        contract.setHost(host);
        contract.setCustomer(customer);
        contract.setRoom(room1);
        contract.setContractNumber("HDC-20261108-9999");
        contract.setStatus(DepositStatus.RESERVED);

        when(depositContractRepository.findByIdAndHost_Id(contractId, hostId)).thenReturn(Optional.of(contract));
        when(depositContractRepository.findAll(any(org.springframework.data.jpa.domain.Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(contract), PageRequest.of(0, 20), 1));

        DepositContractResponse detail = service.getDepositContractDetail(contractId);
        assertEquals(contractId, detail.getId());
        assertEquals("HDC-20261108-9999", detail.getContractNumber());

        var page = service.searchDepositContracts(new DepositContractFilterRequest(), PageRequest.of(0, 20));
        assertEquals(1, page.getTotalElements());
        assertEquals("HDC-20261108-9999", page.getContent().get(0).getContractNumber());
    }

    @Test
    @DisplayName("TC13: Ngoại lệ 1a - Phiên đăng nhập không hợp lệ hoặc hết hạn")
    void tc13_unauthorized_throwsAuthFailure() {
        SecurityContextHolder.clearContext();

        CreateDepositContractRequest req = CreateDepositContractRequest.builder()
                .customerId(customer.getId())
                .roomId(room1.getId())
                .amountRequired(new BigDecimal("1000000"))
                .reservedFrom(LocalDate.now())
                .moveInDate(LocalDate.now().plusDays(5))
                .build();

        AuthFailure ex = assertThrows(AuthFailure.class, () -> service.createDepositContract(req));
        assertEquals(HttpStatus.UNAUTHORIZED, ex.getStatus());
        assertEquals(DepositContractMessages.SESSION_INVALID, ex.getMessage());
    }

    @Test
    @DisplayName("TC14: Ngoại lệ quyền - Người dùng không có vai trò HOST")
    void tc14_forbidden_throwsAuthFailure() {
        // Principal không có hostId
        var principal = new Principal(UUID.randomUUID(), AccountRole.CUSTOMER, null, UUID.randomUUID());
        var identity = new SessionIdentity(UUID.randomUUID(), principal, "cust_user");
        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(identity, null, List.of())
        );

        CreateDepositContractRequest req = CreateDepositContractRequest.builder()
                .customerId(customer.getId())
                .roomId(room1.getId())
                .amountRequired(new BigDecimal("1000000"))
                .reservedFrom(LocalDate.now())
                .moveInDate(LocalDate.now().plusDays(5))
                .build();

        AuthFailure ex = assertThrows(AuthFailure.class, () -> service.createDepositContract(req));
        assertEquals(HttpStatus.FORBIDDEN, ex.getStatus());
        assertEquals(DepositContractMessages.FORBIDDEN, ex.getMessage());
    }

    @Test
    @DisplayName("TC15: Ngoại lệ 11g - Lỗi UC16 đồng bộ trạng thái phòng ném PropertyOperationException")
    void tc15_syncRoomStateError_throwsPropertyOperationException() {
        CreateDepositContractRequest req = CreateDepositContractRequest.builder()
                .customerId(customer.getId())
                .roomId(room1.getId())
                .amountRequired(new BigDecimal("2000000"))
                .reservedFrom(LocalDate.now())
                .moveInDate(LocalDate.now().plusDays(7))
                .build();

        when(customerRepository.findByIdAndHost_Id(customer.getId(), hostId)).thenReturn(Optional.of(customer));
        when(roomRepository.findByIdAndHostIdWithHierarchy(room1.getId(), hostId)).thenReturn(Optional.of(room1));
        when(depositContractRepository.existsByRoom_IdAndStatus(room1.getId(), DepositStatus.RESERVED)).thenReturn(false);
        when(roomOccupancyChecker.hasActiveTenancy(room1.getId())).thenReturn(false);

        when(depositContractRepository.save(any(DepositContract.class))).thenAnswer(i -> i.getArgument(0));

        // Giả lập lỗi đồng bộ UC16
        doThrow(new RuntimeException("Database deadlock"))
                .when(roomStateSyncService)
                .syncRoomState(any(), any(), any(), any(), any());

        PropertyOperationException ex = assertThrows(PropertyOperationException.class, () -> service.createDepositContract(req));
        assertEquals(DepositContractMessages.SYNC_ROOM_STATE_ERROR, ex.getMessage());
    }

    // ==========================================
    // UC25: HỦY ĐẶT CỌC TEST SUITE
    // ==========================================

    @Test
    @DisplayName("UC25-01: Hủy hợp đồng RESERVED thành công - Kích hoạt UC16 trả phòng về VACANT")
    void uc25_cancelReservedContract_success() {
        UUID contractId = UUID.randomUUID();
        DepositContract contract = new DepositContract();
        ReflectionTestUtils.setField(contract, "id", contractId);
        contract.setHost(host);
        contract.setCustomer(customer);
        contract.setRoom(room1);
        contract.setStatus(DepositStatus.RESERVED);
        contract.setContractNumber("HDC-20261111-0001");
        contract.setAmountRequired(new BigDecimal("3000000"));
        contract.setReservedFrom(LocalDate.now());
        contract.setMoveInDate(LocalDate.now().plusDays(7));

        when(depositContractRepository.findByIdAndHost_IdForUpdate(contractId, hostId)).thenReturn(Optional.of(contract));
        when(depositContractRepository.save(any(DepositContract.class))).thenAnswer(i -> i.getArgument(0));

        CancelDepositContractRequest req = CancelDepositContractRequest.builder()
                .reason("Khách đổi ý không thuê nữa")
                .build();

        DepositContractResponse response = service.cancelDepositContract(contractId, req);

        assertNotNull(response);
        assertEquals(DepositStatus.CANCELLED, response.getStatus());
        assertEquals("Khách đổi ý không thuê nữa", response.getCancelReason());
        assertNotNull(response.getCancelledAt());

        // Kiểm tra UC16 đã được kích hoạt hoàn trả phòng về VACANT
        verify(roomStateSyncService, times(1)).syncRoomState(
                eq(room1),
                eq(RoomStatus.RESERVED),
                eq(RoomStatus.VACANT),
                contains("HDC-20261111-0001: Khách đổi ý không thuê nữa"),
                eq(actorAccount)
        );
    }

    @Test
    @DisplayName("UC25-02: Hủy hợp đồng DRAFT thành công - Không gọi UC16")
    void uc25_cancelDraftContract_success_doesNotCallUC16() {
        UUID contractId = UUID.randomUUID();
        DepositContract contract = new DepositContract();
        ReflectionTestUtils.setField(contract, "id", contractId);
        contract.setHost(host);
        contract.setCustomer(customer);
        contract.setRoom(room1);
        contract.setStatus(DepositStatus.DRAFT);
        contract.setContractNumber("HDC-20261111-DRAFT");
        contract.setAmountRequired(new BigDecimal("2000000"));
        contract.setReservedFrom(LocalDate.now());
        contract.setMoveInDate(LocalDate.now().plusDays(5));

        when(depositContractRepository.findByIdAndHost_IdForUpdate(contractId, hostId)).thenReturn(Optional.of(contract));
        when(depositContractRepository.save(any(DepositContract.class))).thenAnswer(i -> i.getArgument(0));

        CancelDepositContractRequest req = CancelDepositContractRequest.builder()
                .reason("Hủy bản nháp")
                .build();

        DepositContractResponse response = service.cancelDepositContract(contractId, req);

        assertNotNull(response);
        assertEquals(DepositStatus.CANCELLED, response.getStatus());
        assertEquals("Hủy bản nháp", response.getCancelReason());
        assertNotNull(response.getCancelledAt());

        // Hợp đồng DRAFT chưa giữ chỗ, KHÔNG được gọi syncRoomState
        verify(roomStateSyncService, never()).syncRoomState(any(), any(), any(), any(), any());
    }

    @Test
    @DisplayName("UC25-03: Ngoại lệ 6a - Lý do hủy để trống hoặc chỉ có khoảng trắng ném BadRequestException")
    void uc25_cancelContract_emptyReason_throwsBadRequest() {
        UUID contractId = UUID.randomUUID();
        CancelDepositContractRequest req = CancelDepositContractRequest.builder()
                .reason("   ")
                .build();

        BadRequestException ex = assertThrows(BadRequestException.class,
                () -> service.cancelDepositContract(contractId, req));
        assertEquals(DepositContractMessages.CANCEL_REASON_REQUIRED, ex.getMessage());
    }

    @Test
    @DisplayName("UC25-04: Ngoại lệ 4b - Hợp đồng đã CONVERTED ném ConflictException")
    void uc25_cancelContract_alreadyConverted_throwsConflict() {
        UUID contractId = UUID.randomUUID();
        DepositContract contract = new DepositContract();
        ReflectionTestUtils.setField(contract, "id", contractId);
        contract.setHost(host);
        contract.setStatus(DepositStatus.CONVERTED);

        when(depositContractRepository.findByIdAndHost_IdForUpdate(contractId, hostId)).thenReturn(Optional.of(contract));

        CancelDepositContractRequest req = CancelDepositContractRequest.builder()
                .reason("Khách báo hủy")
                .build();

        ConflictException ex = assertThrows(ConflictException.class,
                () -> service.cancelDepositContract(contractId, req));
        assertEquals(DepositContractMessages.CONTRACT_ALREADY_CONVERTED, ex.getMessage());
    }

    @Test
    @DisplayName("UC25-05: Ngoại lệ 4c - Hợp đồng đã CANCELLED trước đó ném ConflictException")
    void uc25_cancelContract_alreadyCancelled_throwsConflict() {
        UUID contractId = UUID.randomUUID();
        DepositContract contract = new DepositContract();
        ReflectionTestUtils.setField(contract, "id", contractId);
        contract.setHost(host);
        contract.setStatus(DepositStatus.CANCELLED);

        when(depositContractRepository.findByIdAndHost_IdForUpdate(contractId, hostId)).thenReturn(Optional.of(contract));

        CancelDepositContractRequest req = CancelDepositContractRequest.builder()
                .reason("Hủy tiếp")
                .build();

        ConflictException ex = assertThrows(ConflictException.class,
                () -> service.cancelDepositContract(contractId, req));
        assertEquals(DepositContractMessages.CONTRACT_ALREADY_CANCELLED, ex.getMessage());
    }

    @Test
    @DisplayName("UC25-06: Ngoại lệ 3e - Không tìm thấy hợp đồng thuộc Host ném ResourceNotFoundException")
    void uc25_cancelContract_notFound_throwsResourceNotFound() {
        UUID contractId = UUID.randomUUID();
        when(depositContractRepository.findByIdAndHost_IdForUpdate(contractId, hostId)).thenReturn(Optional.empty());

        CancelDepositContractRequest req = CancelDepositContractRequest.builder()
                .reason("Hủy hợp đồng lạ")
                .build();

        ResourceNotFoundException ex = assertThrows(ResourceNotFoundException.class,
                () -> service.cancelDepositContract(contractId, req));
        assertEquals(DepositContractMessages.CONTRACT_NOT_FOUND, ex.getMessage());
    }

    @Test
    void exportPreservesOriginalContactAndDoesNotBackfillMissingIdentity() {
        var extractor = new ContractDocumentDataExtractor(mock(RentalContractRepository.class),
                depositContractRepository, mock(RoomServiceConfigRepository.class), mock(FundingRepository.class));
        var contract = new DepositContract();
        contract.setHost(host);
        contract.setCustomer(customer);
        contract.setPartySnapshot(ContractParties.builder().hostName("Chủ cũ")
                .customerName("Lê Hoàng Nam").phone("0911222333").build());
        UUID id = UUID.randomUUID();
        when(depositContractRepository.findByIdAndHost_Id(id, hostId)).thenReturn(Optional.of(contract));
        var fields = extractor.extract(id, hostId).getValues();
        assertEquals("0911222333", fields.get("khach_thue_sdt"));
        assertEquals("Chủ cũ", fields.get("chu_nha_ten"));
        assertEquals("---", fields.get("khach_thue_cccd"));
        contract.setPartySnapshot(null);
        assertEquals("---", extractor.extract(id, hostId).getValues().get("khach_thue_sdt"));
    }

    @Test
    void replacingCustomerKeepsOriginalHostAndAuditsBothCustomerIds() {
        UUID id = UUID.randomUUID();
        UUID previousId = UUID.randomUUID();
        Customer previous = mock(Customer.class);
        when(previous.getId()).thenReturn(previousId);
        var contract = new DepositContract();
        contract.setHost(host);
        contract.setCustomer(previous);
        contract.setRoom(room1);
        contract.setStatus(DepositStatus.RESERVED);
        contract.setPartySnapshot(ContractParties.builder().hostName("Chủ cũ")
                .customerAddress("Địa chỉ cũ").phone("0911222333").build());
        when(depositContractRepository.findByIdAndHost_Id(id, hostId)).thenReturn(Optional.of(contract));
        when(customerRepository.findByIdAndHost_Id(customer.getId(), hostId)).thenReturn(Optional.of(customer));
        when(depositContractRepository.save(contract)).thenReturn(contract);
        var request = UpdateDepositContractRequest.builder().customerId(customer.getId()).roomId(room1.getId())
                .amountRequired(new BigDecimal("2500000")).reservedFrom(LocalDate.now())
                .moveInDate(LocalDate.now().plusDays(5)).build();
        var snapshot = service.updateDepositContract(id, request).getPartySnapshot();
        assertEquals("Chủ cũ", snapshot.hostName());
        assertEquals(customer.getPhone(), snapshot.phone());
        assertNull(snapshot.customerAddress());
        verify(auditRepository).save(argThat(entry -> id.equals(entry.getResourceId())
                && customer.getId().equals(entry.getCustomerId())
                && entry.getDetail().contains(previousId.toString())));
    }
}
