package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AccountRole;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.RentalContractMessages;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.ConvertDepositToRentalRequest;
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

        service = new RentalContractServiceImpl(
                rentalContractRepository,
                depositContractRepository,
                roomRepository,
                contractRepository,
                accountRepository,
                roomStateSyncService
        );

        hostId = UUID.randomUUID();
        accountId = UUID.randomUUID();

        host = mock(Host.class);
        when(host.getId()).thenReturn(hostId);
        when(host.getBusinessName()).thenReturn("Nhà trọ Hưng Thịnh");
        when(host.getOfficeAddress()).thenReturn("100 Đặng Văn Bi, Thủ Đức");

        customer = mock(Customer.class);
        when(customer.getId()).thenReturn(UUID.randomUUID());
        when(customer.getFullName()).thenReturn("Nguyễn Văn A");
        when(customer.getPhone()).thenReturn("0901234567");
        when(customer.getIdentityNo()).thenReturn("079123456789");

        Floor floor = mock(Floor.class);
        when(floor.getLevel()).thenReturn(2);
        Building building = mock(Building.class);
        when(building.getName()).thenReturn("Tòa nhà Sunrise");
        when(floor.getBuilding()).thenReturn(building);

        room = mock(Room.class);
        when(room.getId()).thenReturn(UUID.randomUUID());
        when(room.getCode()).thenReturn("P201");
        when(room.getName()).thenReturn("Phòng 201");
        when(room.getFloor()).thenReturn(floor);

        depositContract = new DepositContract();
        depositContract.setId(UUID.randomUUID());
        depositContract.setHost(host);
        depositContract.setCustomer(customer);
        depositContract.setRoom(room);
        depositContract.setContractNumber("HDC-20261112-0001");
        depositContract.setAmountRequired(new BigDecimal("3000000"));
        depositContract.setStatus(DepositStatus.RESERVED);
        depositContract.setReservedFrom(LocalDate.of(2026, 11, 15));
        depositContract.setMoveInDate(LocalDate.of(2026, 11, 20));

        actorAccount = mock(Account.class);
        when(actorAccount.getId()).thenReturn(accountId);
        when(actorAccount.getRole()).thenReturn(AccountRole.HOST);

        mockSecurityContext(hostId, accountId, AccountRole.HOST);
        when(accountRepository.findById(accountId)).thenReturn(Optional.of(actorAccount));
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    private void mockSecurityContext(UUID hId, UUID aId, AccountRole role) {
        var principal = new Principal(aId, role, hId, null);
        var identity = new SessionIdentity(UUID.randomUUID(), principal, "user");
        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(identity, null, List.of())
        );
    }

    @Test
    @DisplayName("TC-UC26-01: Ngoại lệ 1a - Chưa đăng nhập trả về 401 Unauthorized")
    void testConvertFromDeposit_Unauthorized() {
        SecurityContextHolder.clearContext();

        ConvertDepositToRentalRequest req = ConvertDepositToRentalRequest.builder()
                .startDate(LocalDate.of(2026, 11, 20))
                .endDate(LocalDate.of(2027, 11, 20))
                .rent(new BigDecimal("4500000"))
                .build();

        assertThrows(AuthFailure.class, () -> service.convertFromDeposit(depositContract.getId(), req));
    }

    @Test
    @DisplayName("TC-UC26-02: Ngoại lệ quyền - Vai trò không phải HOST trả về 403 Forbidden")
    void testConvertFromDeposit_Forbidden() {
        mockSecurityContext(null, accountId, AccountRole.CUSTOMER);

        ConvertDepositToRentalRequest req = ConvertDepositToRentalRequest.builder()
                .startDate(LocalDate.of(2026, 11, 20))
                .endDate(LocalDate.of(2027, 11, 20))
                .rent(new BigDecimal("4500000"))
                .build();

        assertThrows(AuthFailure.class, () -> service.convertFromDeposit(depositContract.getId(), req));
    }

    @Test
    @DisplayName("TC-UC26-03: Ngoại lệ 3g - Không tìm thấy hợp đồng cọc trả về 404 Not Found")
    void testConvertFromDeposit_NotFound() {
        UUID randomId = UUID.randomUUID();
        when(depositContractRepository.findByIdAndHost_IdForUpdate(randomId, hostId)).thenReturn(Optional.empty());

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
    @DisplayName("TC-UC26-04: Ngoại lệ 6a - Ngày kết thúc <= ngày bắt đầu trả về 400 Bad Request")
    void testConvertFromDeposit_EndDateBeforeOrEqualStartDate() {
        ConvertDepositToRentalRequest req = ConvertDepositToRentalRequest.builder()
                .startDate(LocalDate.of(2026, 11, 20))
                .endDate(LocalDate.of(2026, 11, 20))
                .rent(new BigDecimal("4500000"))
                .build();

        BadRequestException ex = assertThrows(BadRequestException.class,
                () -> service.convertFromDeposit(depositContract.getId(), req));
        assertEquals(RentalContractMessages.END_DATE_MUST_BE_AFTER_START_DATE, ex.getMessage());
    }

    @Test
    @DisplayName("TC-UC26-05: Ngoại lệ 7a - Giá thuê <= 0 trả về 400 Bad Request")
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
    @DisplayName("TC-UC26-06: Ngoại lệ validation - cycleMonths < 1 hoặc billingAnchor ngoài 1-31")
    void testConvertFromDeposit_InvalidCycleOrAnchor() {
        ConvertDepositToRentalRequest req1 = ConvertDepositToRentalRequest.builder()
                .startDate(LocalDate.of(2026, 11, 20))
                .endDate(LocalDate.of(2027, 11, 20))
                .rent(new BigDecimal("4500000"))
                .cycleMonths(0)
                .build();

        assertThrows(BadRequestException.class, () -> service.convertFromDeposit(depositContract.getId(), req1));

        ConvertDepositToRentalRequest req2 = ConvertDepositToRentalRequest.builder()
                .startDate(LocalDate.of(2026, 11, 20))
                .endDate(LocalDate.of(2027, 11, 20))
                .rent(new BigDecimal("4500000"))
                .billingAnchor(32)
                .build();

        assertThrows(BadRequestException.class, () -> service.convertFromDeposit(depositContract.getId(), req2));
    }

    @Test
    @DisplayName("TC-UC26-07: Luồng chính - Chuyển cọc RESERVED sang thuê thành công")
    void testConvertFromDeposit_Success() {
        when(depositContractRepository.findByIdAndHost_IdForUpdate(depositContract.getId(), hostId))
                .thenReturn(Optional.of(depositContract));
        when(roomRepository.findByIdAndHostIdForUpdate(room.getId(), hostId))
                .thenReturn(Optional.of(room));
        when(contractRepository.existsByHost_IdAndContractNumber(eq(hostId), anyString()))
                .thenReturn(false);

        when(rentalContractRepository.save(any(RentalContract.class))).thenAnswer(invocation -> {
            RentalContract rc = invocation.getArgument(0);
            rc.setId(UUID.randomUUID());
            return rc;
        });

        ConvertDepositToRentalRequest req = ConvertDepositToRentalRequest.builder()
                .startDate(LocalDate.of(2026, 11, 20))
                .endDate(LocalDate.of(2027, 11, 20))
                .rent(new BigDecimal("4500000"))
                .depositRequired(new BigDecimal("3000000"))
                .cycleMonths(1)
                .billingAnchor(5)
                .build();

        RentalContractResponse res = service.convertFromDeposit(depositContract.getId(), req);

        assertNotNull(res);
        assertEquals(RentalStatus.ACTIVE, res.getStatus());
        assertEquals(depositContract.getId(), res.getConvertedFromDepositId());
        assertEquals("HDC-20261112-0001", res.getConvertedFromDepositNumber());
        assertEquals(DepositStatus.CONVERTED, depositContract.getStatus());
        assertEquals(1, res.getTenancies().size());
        assertEquals(new BigDecimal("4500000"), res.getTenancies().get(0).getRent());

        // Kiểm tra kích hoạt UC16
        verify(roomStateSyncService).syncRoomState(
                eq(room),
                eq(RoomStatus.RESERVED),
                eq(RoomStatus.OCCUPIED),
                anyString(),
                eq(actorAccount)
        );
    }

    @Test
    @DisplayName("TC-UC26-09: Ngoại lệ 4a - Cọc đã CONVERTED trả về 409 Conflict")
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
    @DisplayName("TC-UC26-10: Ngoại lệ 4b - Cọc đã CANCELLED trả về 409 Conflict")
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

    @Test
    @DisplayName("TC-UC26-11: Ngoại lệ 4c - Cọc đang DRAFT trả về 409 Conflict")
    void testConvertFromDeposit_DraftStatus() {
        depositContract.setStatus(DepositStatus.DRAFT);
        when(depositContractRepository.findByIdAndHost_IdForUpdate(depositContract.getId(), hostId))
                .thenReturn(Optional.of(depositContract));

        ConvertDepositToRentalRequest req = ConvertDepositToRentalRequest.builder()
                .startDate(LocalDate.of(2026, 11, 20))
                .endDate(LocalDate.of(2027, 11, 20))
                .rent(new BigDecimal("4500000"))
                .build();

        ConflictException ex = assertThrows(ConflictException.class,
                () -> service.convertFromDeposit(depositContract.getId(), req));
        assertEquals(RentalContractMessages.DEPOSIT_MUST_BE_RESERVED, ex.getMessage());
    }

    @Test
    @DisplayName("TC-UC26-13: Ngoại lệ 11g - Lỗi UC16 throw RuntimeException để rollback")
    void testConvertFromDeposit_SyncRoomStateError() {
        when(depositContractRepository.findByIdAndHost_IdForUpdate(depositContract.getId(), hostId))
                .thenReturn(Optional.of(depositContract));
        when(roomRepository.findByIdAndHostIdForUpdate(room.getId(), hostId))
                .thenReturn(Optional.of(room));
        when(rentalContractRepository.save(any(RentalContract.class))).thenAnswer(invocation -> invocation.getArgument(0));

        doThrow(new RuntimeException("Database error")).when(roomStateSyncService).syncRoomState(
                any(), any(), any(), any(), any()
        );

        ConvertDepositToRentalRequest req = ConvertDepositToRentalRequest.builder()
                .startDate(LocalDate.of(2026, 11, 20))
                .endDate(LocalDate.of(2027, 11, 20))
                .rent(new BigDecimal("4500000"))
                .build();

        RuntimeException ex = assertThrows(RuntimeException.class,
                () -> service.convertFromDeposit(depositContract.getId(), req));
        assertTrue(ex.getMessage().contains(RentalContractMessages.SYNC_ROOM_STATE_ERROR));
    }

    @Test
    @DisplayName("TC-UC26-14: Bổ trợ Detail - Xem chi tiết hợp đồng thuê thành công")
    void testGetRentalContractDetail_Success() {
        UUID rentalId = UUID.randomUUID();
        RentalContract rc = new RentalContract();
        rc.setId(rentalId);
        rc.setContractNumber("HDT-20261112-0001");
        rc.setHost(host);
        rc.setCustomer(customer);
        rc.setStartDate(LocalDate.of(2026, 11, 20));
        rc.setEndDate(LocalDate.of(2027, 11, 20));
        rc.setStatus(RentalStatus.ACTIVE);

        when(rentalContractRepository.findByIdAndHost_Id(rentalId, hostId)).thenReturn(Optional.of(rc));

        RentalContractResponse res = service.getRentalContractDetail(rentalId);

        assertNotNull(res);
        assertEquals(rentalId, res.getId());
        assertEquals("HDT-20261112-0001", res.getContractNumber());
    }
}
