package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl;

import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Predicate;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.lang.Nullable;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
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
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.AvailableCustomerForDepositResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.AvailableRoomForDepositResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.ExpiringRentalContractResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.RentalContractResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.TerminationRecordResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.AuthFailure;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.BadRequestException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.ConflictException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.ResourceNotFoundException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.ContractParties;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.Principal;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.SessionIdentity;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.CashLedgerService;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.RentalContractService;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.RoomOccupancyChecker;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.RoomStateSyncService;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.SettlementFinanceSyncService;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

@Service
@Slf4j
public class RentalContractServiceImpl implements RentalContractService {

    private static final BigDecimal MAX_MONEY_AMOUNT = new BigDecimal("999999999999");

    private final RentalContractRepository rentalContractRepository;
    private final DepositContractRepository depositContractRepository;
    private final RoomRepository roomRepository;
    private final ContractRepository contractRepository;
    private final AccountRepository accountRepository;
    private final RoomStateSyncService roomStateSyncService;

    private final HostRepository hostRepository;
    private final CustomerRepository customerRepository;
    private final RoomOccupancyChecker roomOccupancyChecker;
    private final AmendmentRepository amendmentRepository;
    private final RoomTenancyRepository roomTenancyRepository;
    private final TerminationRecordRepository terminationRecordRepository;
    private final SettlementFinanceSyncService settlementFinanceSyncService;
    private final CashLedgerService cashLedgerService;
    private final DashboardDebtRepository dashboardDebtRepository;

    @Autowired
    public RentalContractServiceImpl(
            RentalContractRepository rentalContractRepository,
            DepositContractRepository depositContractRepository,
            RoomRepository roomRepository,
            ContractRepository contractRepository,
            AccountRepository accountRepository,
            RoomStateSyncService roomStateSyncService,
            HostRepository hostRepository,
            CustomerRepository customerRepository,
            RoomOccupancyChecker roomOccupancyChecker,
            AmendmentRepository amendmentRepository,
            RoomTenancyRepository roomTenancyRepository,
            TerminationRecordRepository terminationRecordRepository,
            SettlementFinanceSyncService settlementFinanceSyncService,
            @Nullable CashLedgerService cashLedgerService,
            @Nullable DashboardDebtRepository dashboardDebtRepository) {
        this.rentalContractRepository = rentalContractRepository;
        this.depositContractRepository = depositContractRepository;
        this.roomRepository = roomRepository;
        this.contractRepository = contractRepository;
        this.accountRepository = accountRepository;
        this.roomStateSyncService = roomStateSyncService;
        this.hostRepository = hostRepository;
        this.customerRepository = customerRepository;
        this.roomOccupancyChecker = roomOccupancyChecker;
        this.amendmentRepository = amendmentRepository;
        this.roomTenancyRepository = roomTenancyRepository;
        this.terminationRecordRepository = terminationRecordRepository;
        this.settlementFinanceSyncService = settlementFinanceSyncService;
        this.cashLedgerService = cashLedgerService;
        this.dashboardDebtRepository = dashboardDebtRepository;
    }

    public RentalContractServiceImpl(
            RentalContractRepository rentalContractRepository,
            DepositContractRepository depositContractRepository,
            RoomRepository roomRepository,
            ContractRepository contractRepository,
            AccountRepository accountRepository,
            RoomStateSyncService roomStateSyncService,
            HostRepository hostRepository,
            CustomerRepository customerRepository,
            RoomOccupancyChecker roomOccupancyChecker,
            AmendmentRepository amendmentRepository,
            RoomTenancyRepository roomTenancyRepository,
            TerminationRecordRepository terminationRecordRepository,
            SettlementFinanceSyncService settlementFinanceSyncService,
            @Nullable CashLedgerService cashLedgerService) {
        this(rentalContractRepository, depositContractRepository, roomRepository, contractRepository, accountRepository,
                roomStateSyncService, hostRepository, customerRepository, roomOccupancyChecker, amendmentRepository,
                roomTenancyRepository, terminationRecordRepository, settlementFinanceSyncService, cashLedgerService, null);
    }

    public RentalContractServiceImpl(
            RentalContractRepository rentalContractRepository,
            DepositContractRepository depositContractRepository,
            RoomRepository roomRepository,
            ContractRepository contractRepository,
            AccountRepository accountRepository,
            RoomStateSyncService roomStateSyncService,
            HostRepository hostRepository,
            CustomerRepository customerRepository,
            RoomOccupancyChecker roomOccupancyChecker,
            AmendmentRepository amendmentRepository,
            RoomTenancyRepository roomTenancyRepository,
            TerminationRecordRepository terminationRecordRepository,
            SettlementFinanceSyncService settlementFinanceSyncService) {
        this(rentalContractRepository, depositContractRepository, roomRepository, contractRepository, accountRepository,
                roomStateSyncService, hostRepository, customerRepository, roomOccupancyChecker, amendmentRepository,
                roomTenancyRepository, terminationRecordRepository, settlementFinanceSyncService, null);
    }

    public RentalContractServiceImpl(
            RentalContractRepository rentalContractRepository,
            DepositContractRepository depositContractRepository,
            RoomRepository roomRepository,
            ContractRepository contractRepository,
            AccountRepository accountRepository,
            RoomStateSyncService roomStateSyncService,
            HostRepository hostRepository,
            CustomerRepository customerRepository,
            RoomOccupancyChecker roomOccupancyChecker,
            AmendmentRepository amendmentRepository,
            RoomTenancyRepository roomTenancyRepository) {
        this(rentalContractRepository, depositContractRepository, roomRepository, contractRepository, accountRepository,
                roomStateSyncService, hostRepository, customerRepository, roomOccupancyChecker, amendmentRepository, roomTenancyRepository, null, null);
    }

    public RentalContractServiceImpl(
            RentalContractRepository rentalContractRepository,
            DepositContractRepository depositContractRepository,
            RoomRepository roomRepository,
            ContractRepository contractRepository,
            AccountRepository accountRepository,
            RoomStateSyncService roomStateSyncService,
            HostRepository hostRepository,
            CustomerRepository customerRepository,
            RoomOccupancyChecker roomOccupancyChecker) {
        this(rentalContractRepository, depositContractRepository, roomRepository, contractRepository, accountRepository,
                roomStateSyncService, hostRepository, customerRepository, roomOccupancyChecker, null, null, null, null);
    }

    public RentalContractServiceImpl(
            RentalContractRepository rentalContractRepository,
            DepositContractRepository depositContractRepository,
            RoomRepository roomRepository,
            ContractRepository contractRepository,
            AccountRepository accountRepository,
            RoomStateSyncService roomStateSyncService) {
        this(rentalContractRepository, depositContractRepository, roomRepository, contractRepository, accountRepository,
                roomStateSyncService, null, null, null, null, null, null, null);
    }

    // =========================================================================
    // UC26: CHUYỂN ĐỔI TỪ HỢP ĐỒNG ĐẶT CỌC
    // =========================================================================

    @Override
    @Transactional(rollbackFor = Exception.class)
    public RentalContractResponse convertFromDeposit(UUID depositId, ConvertDepositToRentalRequest request) {
        UUID hostId = getCurrentHostId();
        Account currentAccount = getCurrentAccount();

        // 1. Kiểm tra tham số đầu vào
        if (request.getStartDate() == null || request.getEndDate() == null) {
            throw new BadRequestException("Ngày bắt đầu và kết thúc thuê không được để trống");
        }
        if (!request.getEndDate().isAfter(request.getStartDate())) {
            throw new BadRequestException(RentalContractMessages.END_DATE_MUST_BE_AFTER_START_DATE);
        }
        if (request.getRent() == null || request.getRent().compareTo(BigDecimal.ZERO) <= 0) {
            throw new BadRequestException(RentalContractMessages.RENT_REQUIRED);
        }
        if (request.getRent().compareTo(MAX_MONEY_AMOUNT) > 0) {
            throw new BadRequestException(RentalContractMessages.RENT_MAX_EXCEEDED);
        }
        if (request.getDepositRequired() != null && request.getDepositRequired().compareTo(MAX_MONEY_AMOUNT) > 0) {
            throw new BadRequestException(RentalContractMessages.DEPOSIT_MAX_EXCEEDED);
        }
        int cycleMonths = request.getCycleMonths() != null ? request.getCycleMonths() : 1;
        if (cycleMonths < 1 || cycleMonths > 60) {
            throw new BadRequestException(RentalContractMessages.CYCLE_MONTHS_INVALID);
        }
        int billingAnchor = request.getBillingAnchor() != null ? request.getBillingAnchor() : 1;
        if (billingAnchor < 1 || billingAnchor > 31) {
            throw new BadRequestException(RentalContractMessages.BILLING_ANCHOR_INVALID);
        }

        // 2. Khóa bi quan DepositContract
        DepositContract depositContract = depositContractRepository.findByIdAndHost_IdForUpdate(depositId, hostId)
                .orElseThrow(() -> new ResourceNotFoundException(RentalContractMessages.DEPOSIT_NOT_FOUND));

        if (depositContract.getStatus() == DepositStatus.CONVERTED || rentalContractRepository.existsByConvertedFrom_Id(depositId)) {
            throw new ConflictException(RentalContractMessages.CONTRACT_ALREADY_CONVERTED);
        }
        if (depositContract.getStatus() == DepositStatus.CANCELLED) {
            throw new ConflictException(RentalContractMessages.CONTRACT_ALREADY_CANCELLED);
        }
        if (!depositContract.canConvertToRental()) {
            throw new ConflictException(RentalContractMessages.DEPOSIT_MUST_BE_RESERVED);
        }

        // 3. Khóa bi quan Room
        Room room = depositContract.getRoom();
        if (room == null) {
            throw new ConflictException("Hợp đồng đặt cọc không có thông tin phòng liên kết");
        }
        Room lockedRoom = roomRepository.findByIdAndHostIdForUpdate(room.getId(), hostId)
                .orElseThrow(() -> new ResourceNotFoundException(DepositContractMessages.ROOM_NOT_FOUND));

        // 4. Sinh mã hợp đồng thuê HDT-yyyyMMdd-XXXX
        String contractNumber = generateRentalContractNumber(hostId);

        // 5. Tạo snapshot các bên tham gia
        ContractParties snapshot = buildPartiesSnapshot(depositContract.getHost(), depositContract.getCustomer());

        // 6. Tạo đối tượng RentalContract
        RentalContract rentalContract = new RentalContract();
        rentalContract.setHost(depositContract.getHost());
        rentalContract.setCustomer(depositContract.getCustomer());
        rentalContract.setContractNumber(contractNumber);
        rentalContract.setStartDate(request.getStartDate());
        rentalContract.setEndDate(request.getEndDate());

        BigDecimal depositRequired = (request.getDepositRequired() != null && request.getDepositRequired().compareTo(BigDecimal.ZERO) >= 0)
                ? request.getDepositRequired()
                : depositContract.getAmountRequired();
        rentalContract.setDepositRequired(depositRequired != null ? depositRequired : BigDecimal.ZERO);
        rentalContract.setCycleMonths(cycleMonths);
        rentalContract.setBillingAnchor(billingAnchor);
        rentalContract.setStatus(RentalStatus.ACTIVE);
        rentalContract.setConvertedFrom(depositContract);
        rentalContract.setPartySnapshot(snapshot);

        // 7. Tạo lượt ở RoomTenancy đầu tiên
        RoomTenancy tenancy = RoomTenancy.builder()
                .rentalContract(rentalContract)
                .room(lockedRoom)
                .fromDate(request.getStartDate())
                .toDate(request.getEndDate())
                .rent(request.getRent())
                .build();
        rentalContract.addTenancy(tenancy);

        // 8. Đánh dấu cọc đã chuyển đổi và lưu các bên
        depositContract.markConverted();
        depositContractRepository.save(depositContract);

        RentalContract saved = rentalContractRepository.save(rentalContract);

        // 9. Đồng bộ trạng thái phòng sang OCCUPIED (UC16)
        try {
            roomStateSyncService.syncRoomState(
                    lockedRoom,
                    RoomStatus.RESERVED,
                    RoomStatus.OCCUPIED,
                    "Chuyển từ hợp đồng đặt cọc " + depositContract.getContractNumber() + " sang hợp đồng thuê " + saved.getContractNumber(),
                    currentAccount
            );
        } catch (Exception ex) {
            log.error("Lỗi khi đồng bộ trạng thái phòng sang OCCUPIED cho phòng {}", lockedRoom.getId(), ex);
            throw new RuntimeException(RentalContractMessages.SYNC_ROOM_STATE_ERROR, ex);
        }

        // 10. UC59 (4a): Kế thừa liên kết khoản cọc (convertedFrom), tuyệt đối không sinh bản ghi Thu mới.
        return RentalContractResponse.from(saved);
    }

    // =========================================================================
    // UC27: LẬP VÀ CẬP NHẬT HỢP ĐỒNG THUÊ
    // =========================================================================

    @Override
    @Transactional(rollbackFor = Exception.class)
    public RentalContractResponse createRentalContract(CreateRentalContractRequest request) {
        UUID hostId = getCurrentHostId();
        Account currentAccount = getCurrentAccount();

        // 1. Kiểm tra tham số bắt buộc
        if (request.getCustomerId() == null || request.getRoomId() == null) {
            throw new BadRequestException(RentalContractMessages.CUSTOMER_ROOM_REQUIRED);
        }
        if (request.getStartDate() == null) {
            throw new BadRequestException(RentalContractMessages.START_DATE_REQUIRED);
        }
        if (request.getEndDate() == null) {
            throw new BadRequestException(RentalContractMessages.END_DATE_REQUIRED);
        }
        if (!request.getEndDate().isAfter(request.getStartDate())) {
            throw new BadRequestException(RentalContractMessages.END_DATE_MUST_BE_AFTER_START_DATE);
        }
        if (request.getRent() == null || request.getRent().compareTo(BigDecimal.ZERO) <= 0) {
            throw new BadRequestException(RentalContractMessages.RENT_REQUIRED);
        }
        if (request.getRent().compareTo(MAX_MONEY_AMOUNT) > 0) {
            throw new BadRequestException(RentalContractMessages.RENT_MAX_EXCEEDED);
        }
        if (request.getDepositRequired() != null && request.getDepositRequired().compareTo(MAX_MONEY_AMOUNT) > 0) {
            throw new BadRequestException(RentalContractMessages.DEPOSIT_MAX_EXCEEDED);
        }
        if (request.getDepositRequired() == null) {
            throw new BadRequestException(RentalContractMessages.DEPOSIT_REQUIRED_MANDATORY);
        }
        if (request.getDepositRequired().compareTo(BigDecimal.ZERO) < 0) {
            throw new BadRequestException(RentalContractMessages.DEPOSIT_REQUIRED_NON_NEGATIVE);
        }
        if (request.getDepositRequired().compareTo(MAX_MONEY_AMOUNT) > 0) {
            throw new BadRequestException(RentalContractMessages.DEPOSIT_MAX_EXCEEDED);
        }
        int cycleMonths = request.getCycleMonths() != null ? request.getCycleMonths() : 1;
        if (cycleMonths < 1 || cycleMonths > 60) {
            throw new BadRequestException(RentalContractMessages.CYCLE_MONTHS_INVALID);
        }
        int billingAnchor = request.getBillingAnchor() != null
                ? request.getBillingAnchor()
                : request.getStartDate().getDayOfMonth();
        if (billingAnchor < 1 || billingAnchor > 31) {
            throw new BadRequestException(RentalContractMessages.BILLING_ANCHOR_INVALID);
        }

        // 2. Xác minh Host tồn tại
        Host host = hostRepository != null
                ? hostRepository.findById(hostId).orElseThrow(
                        () -> new AuthFailure(HttpStatus.UNAUTHORIZED, RentalContractMessages.SESSION_INVALID))
                : null;

        // 3. Xác minh Customer thuộc Host
        Customer customer = customerRepository.findByIdAndHost_Id(request.getCustomerId(), hostId)
                .orElseThrow(() -> new ResourceNotFoundException(DepositContractMessages.CUSTOMER_NOT_FOUND));

        if (host == null && customer != null) {
            host = customer.getHost();
        }

        // 4. Khóa bi quan Room và kiểm tra tính khả dụng VACANT
        Room lockedRoom = roomRepository.findByIdAndHostIdForUpdate(request.getRoomId(), hostId)
                .orElseThrow(() -> new ResourceNotFoundException(DepositContractMessages.ROOM_NOT_FOUND));

        if (!isRoomVacant(lockedRoom)) {
            log.warn("Phòng roomId={} không ở trạng thái VACANT để tạo hợp đồng thuê", lockedRoom.getId());
            throw new ConflictException(RentalContractMessages.ROOM_NOT_VACANT);
        }

        // 5. Sinh mã hợp đồng thuê HDT-yyyyMMdd-XXXX
        String contractNumber = generateRentalContractNumber(hostId);

        // 6. Tạo snapshot các bên tham gia
        ContractParties snapshot = buildPartiesSnapshot(host, customer);

        // 7. Tạo đối tượng RentalContract
        RentalContract rentalContract = new RentalContract();
        rentalContract.setHost(host);
        rentalContract.setCustomer(customer);
        rentalContract.setContractNumber(contractNumber);
        rentalContract.setStartDate(request.getStartDate());
        rentalContract.setEndDate(request.getEndDate());
        rentalContract.setDepositRequired(request.getDepositRequired());
        rentalContract.setCycleMonths(cycleMonths);
        rentalContract.setBillingAnchor(billingAnchor);
        rentalContract.setStatus(RentalStatus.ACTIVE);
        rentalContract.setPartySnapshot(snapshot);

        // 8. Tạo lượt ở RoomTenancy đầu tiên
        RoomTenancy tenancy = RoomTenancy.builder()
                .rentalContract(rentalContract)
                .room(lockedRoom)
                .fromDate(request.getStartDate())
                .toDate(request.getEndDate())
                .rent(request.getRent())
                .build();
        rentalContract.addTenancy(tenancy);

        RentalContract saved = rentalContractRepository.save(rentalContract);

        // 9. Đồng bộ trạng thái phòng sang OCCUPIED (UC16)
        try {
            roomStateSyncService.syncRoomState(
                    lockedRoom,
                    RoomStatus.VACANT,
                    RoomStatus.OCCUPIED,
                    "Lập hợp đồng thuê " + saved.getContractNumber(),
                    currentAccount);
        } catch (Exception ex) {
            log.error("Lỗi khi đồng bộ trạng thái phòng sang OCCUPIED cho phòng {}", lockedRoom.getId(), ex);
            throw new RuntimeException(RentalContractMessages.SYNC_ROOM_STATE_ERROR, ex);
        }

        // 10. UC59 (4a): Kế thừa liên kết khoản cọc (convertedFrom), tuyệt đối không sinh bản ghi Thu mới.
        if (request.getDepositPayment() != null && cashLedgerService != null) {
            var dp = request.getDepositPayment();
            cashLedgerService.receiveRentalDeposit(
                    dp.resolveIdempotencyKey("RNT-REC", saved.getId()),
                    saved.getId(),
                    dp.toPayment()
            );
        }

        return RentalContractResponse.from(saved);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public RentalContractResponse updateActiveRentalContract(UUID id, UpdateActiveRentalContractRequest request) {
        UUID hostId = getCurrentHostId();

        // 1. Kiểm tra tham số nếu có truyền
        if (request.getDepositRequired() != null && request.getDepositRequired().compareTo(BigDecimal.ZERO) < 0) {
            throw new BadRequestException(RentalContractMessages.DEPOSIT_REQUIRED_NON_NEGATIVE);
        }
        if (request.getDepositRequired() != null && request.getDepositRequired().compareTo(MAX_MONEY_AMOUNT) > 0) {
            throw new BadRequestException(RentalContractMessages.DEPOSIT_MAX_EXCEEDED);
        }
        if (request.getCycleMonths() != null && (request.getCycleMonths() < 1 || request.getCycleMonths() > 60)) {
            throw new BadRequestException(RentalContractMessages.CYCLE_MONTHS_INVALID);
        }
        if (request.getBillingAnchor() != null && (request.getBillingAnchor() < 1 || request.getBillingAnchor() > 31)) {
            throw new BadRequestException(RentalContractMessages.BILLING_ANCHOR_INVALID);
        }

        // 2. Khóa bi quan RentalContract
        RentalContract contract = rentalContractRepository.findByIdAndHost_IdForUpdate(id, hostId)
                .orElseThrow(() -> new ResourceNotFoundException(RentalContractMessages.CONTRACT_NOT_FOUND));

        if (contract.isTerminated()) {
            throw new ConflictException(RentalContractMessages.CONTRACT_TERMINATED);
        }
        if (!contract.isActive()) {
            throw new ConflictException(RentalContractMessages.CONTRACT_CANNOT_EDIT);
        }

        // 3. Kiểm tra khóa chu kỳ thanh toán / ngày chốt hóa đơn nếu kỳ hiện tại hoặc kỳ tới đã có hóa đơn (UC27_ALT_005)
        LocalDate today = LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh"));
        boolean billingCycleLocked = rentalContractRepository.hasCurrentOrFutureInvoice(contract.getId(), today);
        boolean cycleChanged = request.getCycleMonths() != null
                && !request.getCycleMonths().equals(contract.getCycleMonths());
        boolean anchorChanged = request.getBillingAnchor() != null
                && !request.getBillingAnchor().equals(contract.getBillingAnchor());
        if (billingCycleLocked && (cycleChanged || anchorChanged)) {
            throw new ConflictException(RentalContractMessages.BILLING_CYCLE_LOCKED_BY_INVOICE);
        }

        // 4. Cập nhật các trường điều khoản được phép
        contract.updateActiveDetails(
                request.getDepositRequired(),
                request.getCycleMonths(),
                request.getBillingAnchor(),
                request.getNote(),
                request.getContactInfo()
        );

        RentalContract saved = rentalContractRepository.save(contract);
        RentalContractResponse response = RentalContractResponse.from(saved);
        response.setBillingCycleLocked(billingCycleLocked);
        if (billingCycleLocked) {
            response.setBillingCycleLockReason(RentalContractMessages.BILLING_CYCLE_LOCKED_BY_INVOICE);
        }
        return response;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public RentalContractResponse updateDraftRentalContract(UUID id, CreateRentalContractRequest request) {
        UUID hostId = getCurrentHostId();

        // 1. Khóa bi quan RentalContract
        RentalContract contract = rentalContractRepository.findByIdAndHost_IdForUpdate(id, hostId)
                .orElseThrow(() -> new ResourceNotFoundException(RentalContractMessages.CONTRACT_NOT_FOUND));

        if (!contract.isDraft()) {
            throw new ConflictException(RentalContractMessages.CONTRACT_CANNOT_EDIT);
        }

        // 2. Validate dữ liệu
        if (request.getStartDate() == null || request.getEndDate() == null) {
            throw new BadRequestException("Ngày bắt đầu và kết thúc thuê không được để trống");
        }
        if (!request.getEndDate().isAfter(request.getStartDate())) {
            throw new BadRequestException(RentalContractMessages.END_DATE_MUST_BE_AFTER_START_DATE);
        }
        if (request.getRent() == null || request.getRent().compareTo(BigDecimal.ZERO) <= 0) {
            throw new BadRequestException(RentalContractMessages.RENT_REQUIRED);
        }
        if (request.getRent().compareTo(MAX_MONEY_AMOUNT) > 0) {
            throw new BadRequestException(RentalContractMessages.RENT_MAX_EXCEEDED);
        }
        if (request.getDepositRequired() != null && request.getDepositRequired().compareTo(MAX_MONEY_AMOUNT) > 0) {
            throw new BadRequestException(RentalContractMessages.DEPOSIT_MAX_EXCEEDED);
        }

        Customer customer = customerRepository.findByIdAndHost_Id(request.getCustomerId(), hostId)
                .orElseThrow(() -> new ResourceNotFoundException(DepositContractMessages.CUSTOMER_NOT_FOUND));

        ContractParties snapshot = buildPartiesSnapshot(contract.getHost(), customer);

        contract.updateDraftDetails(
                customer,
                request.getDepositRequired(),
                request.getStartDate(),
                request.getEndDate(),
                request.getCycleMonths(),
                request.getBillingAnchor(),
                snapshot);

        RentalContract saved = rentalContractRepository.save(contract);
        return RentalContractResponse.from(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public RentalContractResponse getRentalContractDetail(UUID id) {
        SessionIdentity identity = getCurrentSessionIdentity();
        Principal principal = identity.principal();
        if (principal == null) {
            throw new AuthFailure(HttpStatus.FORBIDDEN, RentalContractMessages.FORBIDDEN);
        }

        RentalContract contract;
        if (principal.role() == AccountRole.HOST) {
            UUID hostId = principal.hostId();
            if (hostId == null) {
                throw new AuthFailure(HttpStatus.FORBIDDEN, RentalContractMessages.FORBIDDEN);
            }
            contract = rentalContractRepository.findByIdAndHost_Id(id, hostId)
                    .orElseThrow(() -> new ResourceNotFoundException(RentalContractMessages.CONTRACT_NOT_FOUND));
        } else if (principal.role() == AccountRole.CUSTOMER) {
            UUID customerId = principal.customerId();
            if (customerId == null) {
                throw new AuthFailure(HttpStatus.FORBIDDEN, RentalContractMessages.FORBIDDEN);
            }
            contract = rentalContractRepository.findByIdAndCustomer_Id(id, customerId)
                    .orElseThrow(() -> new ResourceNotFoundException(RentalContractMessages.CONTRACT_NOT_FOUND));
        } else {
            throw new AuthFailure(HttpStatus.FORBIDDEN, RentalContractMessages.FORBIDDEN);
        }
        RentalContractResponse response = RentalContractResponse.from(contract);
        if (contract.isActive()) {
            LocalDate today = LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh"));
            boolean locked = rentalContractRepository.hasCurrentOrFutureInvoice(contract.getId(), today);
            response.setBillingCycleLocked(locked);
            if (locked) {
                response.setBillingCycleLockReason(RentalContractMessages.BILLING_CYCLE_LOCKED_BY_INVOICE);
            }
        } else {
            response.setBillingCycleLocked(false);
        }

        if (dashboardDebtRepository != null && contract.getHost() != null) {
            UUID contractHostId = contract.getHost().getId();
            var debtSummary = dashboardDebtRepository.summarizeContractDebt(contractHostId, contract.getId());
            response.setOutstandingDebt(debtSummary.totalDebt());
            response.setUnpaidInvoices(debtSummary.unpaidInvoices());
            UUID depositId = contract.getConvertedFrom() != null ? contract.getConvertedFrom().getId() : null;
            response.setDepositHeld(dashboardDebtRepository.calculateActualDepositHeld(
                    contractHostId, contract.getId(), depositId));
        } else {
            response.setOutstandingDebt(BigDecimal.ZERO);
            response.setUnpaidInvoices(List.of());
            response.setDepositHeld(contract.getDepositRequired() != null ? contract.getDepositRequired() : BigDecimal.ZERO);
        }
        return response;
    }

    @Override
    @Transactional(readOnly = true)
    public List<AvailableRoomForDepositResponse> getAvailableRooms() {
        UUID hostId = getCurrentHostId();
        List<Room> allRooms = roomRepository.searchRooms(hostId, null, null, null, null);
        return allRooms.stream()
                .filter(this::isRoomVacant)
                .map(AvailableRoomForDepositResponse::from)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<AvailableCustomerForDepositResponse> getAvailableCustomers() {
        UUID hostId = getCurrentHostId();
        List<Customer> customers = customerRepository.findAllByHost_IdOrderByFullNameAsc(hostId);
        return customers.stream()
                .map(AvailableCustomerForDepositResponse::from)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public Page<RentalContractResponse> searchRentalContracts(RentalContractFilterRequest filter, Pageable pageable) {
        UUID hostId = getCurrentHostId();

        if (filter != null) {
            if (filter.getStartDateFrom() != null && filter.getStartDateTo() != null
                    && filter.getStartDateFrom().isAfter(filter.getStartDateTo())) {
                throw new BadRequestException(RentalContractMessages.DATE_RANGE_INVALID);
            }
            if (filter.getEndDateFrom() != null && filter.getEndDateTo() != null
                    && filter.getEndDateFrom().isAfter(filter.getEndDateTo())) {
                throw new BadRequestException(RentalContractMessages.DATE_RANGE_INVALID);
            }
        }

        String keyword = filter != null && filter.getKeyword() != null ? filter.getKeyword().trim() : null;
        RentalStatus status = filter != null ? filter.getStatus() : null;
        UUID roomId = filter != null ? filter.getRoomId() : null;
        UUID buildingId = filter != null ? filter.getBuildingId() : null;
        UUID areaId = filter != null ? filter.getAreaId() : null;

        Pageable safePageable = pageable != null ? pageable
                : PageRequest.of(0, 20, Sort.by(Sort.Direction.DESC, "createdAt"));

        Specification<RentalContract> spec = (root, query, cb) -> {
            if (query != null && !Long.class.equals(query.getResultType())) {
                query.distinct(true);
            }

            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("host").get("id"), hostId));

            if (status != null) {
                predicates.add(cb.equal(root.get("status"), status));
            }

            if (filter != null) {
                if (filter.getStartDateFrom() != null) {
                    predicates.add(cb.greaterThanOrEqualTo(root.get("startDate"), filter.getStartDateFrom()));
                }
                if (filter.getStartDateTo() != null) {
                    predicates.add(cb.lessThanOrEqualTo(root.get("startDate"), filter.getStartDateTo()));
                }
                if (filter.getEndDateFrom() != null) {
                    predicates.add(cb.greaterThanOrEqualTo(root.get("endDate"), filter.getEndDateFrom()));
                }
                if (filter.getEndDateTo() != null) {
                    predicates.add(cb.lessThanOrEqualTo(root.get("endDate"), filter.getEndDateTo()));
                }
            }

            Join<RentalContract, RoomTenancy> tenancy = root.join("tenancies", JoinType.LEFT);
            Join<RoomTenancy, Room> room = tenancy.join("room", JoinType.LEFT);
            Join<RentalContract, Customer> customer = root.join("customer", JoinType.LEFT);

            LocalDate today = LocalDate.now();
            Predicate activeTenancy = cb.or(
                    cb.isNull(tenancy.get("toDate")),
                    cb.greaterThanOrEqualTo(tenancy.get("toDate"), today));

            if (roomId != null) {
                predicates.add(cb.and(cb.equal(room.get("id"), roomId), activeTenancy));
            }
            if (buildingId != null) {
                predicates.add(cb.and(cb.equal(room.get("floor").get("building").get("id"), buildingId), activeTenancy));
            }
            if (areaId != null) {
                predicates.add(cb.and(cb.equal(room.get("floor").get("building").get("area").get("id"), areaId), activeTenancy));
            }

            if (keyword != null && !keyword.isBlank()) {
                String pattern = "%" + keyword.toLowerCase() + "%";
                Predicate p1 = cb.like(cb.lower(root.get("contractNumber")), pattern);
                Predicate p2 = cb.like(cb.lower(customer.get("fullName")), pattern);
                Predicate p3 = cb.and(
                        cb.isNotNull(customer.get("phone")),
                        cb.like(cb.lower(customer.get("phone")), pattern));
                Predicate p4 = cb.and(cb.like(cb.lower(room.get("code")), pattern), activeTenancy);
                Predicate p5 = cb.and(cb.like(cb.lower(room.get("name")), pattern), activeTenancy);

                predicates.add(cb.or(p1, p2, p3, p4, p5));
            }

            return cb.and(predicates.toArray(new Predicate[0]));
        };

        Page<RentalContract> page = rentalContractRepository.findAll(spec, safePageable);
        return page.map(RentalContractResponse::from);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<ExpiringRentalContractResponse> getExpiringRentalContracts(int days, Pageable pageable) {
        UUID hostId = getCurrentHostId();
        int safeDays = days > 0 ? days : 30;
        LocalDate today = LocalDate.now();
        LocalDate targetDate = today.plusDays(safeDays);
        Pageable safePageable = pageable != null ? pageable : PageRequest.of(0, 20);

        Page<RentalContract> page = rentalContractRepository.findExpiringContracts(
                hostId, RentalStatus.ACTIVE, today, targetDate, safePageable);
        return page.map(rc -> ExpiringRentalContractResponse.from(rc, today));
    }

    @Override
    @Transactional(readOnly = true)
    public long countExpiringRentalContracts(int days) {
        UUID hostId = getCurrentHostId();
        int safeDays = days > 0 ? days : 30;
        LocalDate today = LocalDate.now();
        LocalDate targetDate = today.plusDays(safeDays);
        return rentalContractRepository.countExpiringContracts(hostId, RentalStatus.ACTIVE, today, targetDate);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<RentalContractResponse> getMyRentalContracts(Pageable pageable) {
        UUID customerId = getCurrentCustomerId();
        Pageable safePageable = pageable != null ? pageable
                : PageRequest.of(0, 10, Sort.by(Sort.Direction.DESC, "createdAt"));
        Page<RentalContract> page = rentalContractRepository.findAllByCustomer_Id(customerId, safePageable);
        return page.map(RentalContractResponse::from);
    }

    // =========================================================================
    // UC29: GIA HẠN HỢP ĐỒNG THUÊ
    // =========================================================================

    @Override
    @Transactional(rollbackFor = Exception.class)
    public RentalContractResponse extendRentalContract(UUID id, ExtendRentalContractRequest request) {
        SessionIdentity identity = getCurrentSessionIdentity();
        Principal principal = identity.principal();
        if (principal == null || principal.hostId() == null) {
            throw new AuthFailure(HttpStatus.FORBIDDEN, RentalContractMessages.FORBIDDEN);
        }
        UUID hostId = principal.hostId();
        Account currentAccount = getCurrentAccount();

        if (request == null || request.getNewEndDate() == null) {
            throw new BadRequestException("Vui lòng chọn ngày kết thúc mới");
        }
        if (request.getReason() == null || request.getReason().trim().isEmpty()) {
            throw new BadRequestException(RentalContractMessages.EXTEND_REASON_REQUIRED);
        }

        // Khóa bi quan hợp đồng thuê
        RentalContract contract = rentalContractRepository.findByIdAndHost_IdForUpdate(id, hostId)
                .orElseThrow(() -> new ResourceNotFoundException(RentalContractMessages.CONTRACT_NOT_FOUND));

        if (contract.isTerminated()) {
            throw new ConflictException(RentalContractMessages.EXTEND_TERMINATED_CONTRACT);
        }
        if (!contract.isActive()) {
            throw new ConflictException(RentalContractMessages.CONTRACT_CANNOT_EDIT);
        }

        LocalDate oldEndDate = contract.getEndDate();
        if (!request.getNewEndDate().isAfter(oldEndDate)) {
            throw new BadRequestException(RentalContractMessages.EXTEND_END_DATE_INVALID);
        }

        // Lấy lượt ở hiện tại khớp với ngày kết thúc cũ của hợp đồng
        RoomTenancy currentTenancy = contract.getTenancies().stream()
                .filter(t -> (t.getToDate() != null && t.getToDate().isEqual(oldEndDate)) || t.getToDate() == null)
                .findFirst()
                .orElseThrow(() -> new ConflictException("Không tìm thấy lượt ở hiện tại phù hợp để gia hạn"));

        Room room = roomRepository.findByIdAndHostIdForUpdate(currentTenancy.getRoom().getId(), hostId)
                .orElseThrow(() -> new ResourceNotFoundException("Phòng không tồn tại hoặc không thuộc quyền quản lý"));

        // Kiểm tra xung đột cọc giữ chỗ và hợp đồng thuê khác đã ký trước trong khoảng (oldEndDate, newEndDate]
        boolean hasDepositConflict = depositContractRepository.existsConflictingDepositReservation(
                room.getId(), oldEndDate, request.getNewEndDate());
        boolean hasRentalConflict = roomTenancyRepository != null && roomTenancyRepository.existsConflictingTenancy(
                room.getId(), contract.getId(), oldEndDate, request.getNewEndDate());

        if (hasDepositConflict || hasRentalConflict) {
            throw new ConflictException(RentalContractMessages.ROOM_CONFLICT_IN_EXTENSION);
        }

        // Tạo phụ lục Amendment và cập nhật ngày kết thúc
        contract.extend(request.getNewEndDate(), request.getReason(), currentAccount);

        // Cập nhật lượt ở hiện tại
        currentTenancy.setToDate(request.getNewEndDate());

        RentalContract saved = rentalContractRepository.save(contract);
        log.info("Gia hạn hợp đồng thuê thành công: id={}, contractNumber={}, oldEndDate={}, newEndDate={}",
                id, saved.getContractNumber(), oldEndDate, request.getNewEndDate());

        return RentalContractResponse.from(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public List<AmendmentResponse> getContractAmendments(UUID id) {
        UUID hostId = getCurrentHostId();
        // Kiểm tra quyền sở hữu của Host để chống lỗ hổng IDOR/Multi-tenancy
        RentalContract contract = rentalContractRepository.findByIdAndHost_Id(id, hostId)
                .orElseThrow(() -> new ResourceNotFoundException(RentalContractMessages.CONTRACT_NOT_FOUND));

        if (amendmentRepository == null) {
            return contract.getAmendments() != null
                    ? contract.getAmendments().stream().map(AmendmentResponse::from).toList()
                    : List.of();
        }

        return amendmentRepository.findAllByRentalContract_IdOrderByRecordedAtDesc(contract.getId())
                .stream()
                .map(AmendmentResponse::from)
                .toList();
    }

    // =========================================================================
    // UC30: CHUYỂN PHÒNG THUÊ
    // =========================================================================

    @Override
    @Transactional(readOnly = true)
    public List<AvailableRoomForDepositResponse> getAvailableRoomsForTransfer(UUID id) {
        UUID hostId = getCurrentHostId();
        RentalContract contract = rentalContractRepository.findByIdAndHost_Id(id, hostId)
                .orElseThrow(() -> new ResourceNotFoundException(RentalContractMessages.CONTRACT_NOT_FOUND));

        RoomTenancy currentTenancy = contract.getTenancies().stream()
                .filter(t -> t.getToDate() == null || t.getToDate().isEqual(contract.getEndDate()))
                .findFirst()
                .orElse(null);

        UUID currentRoomId = currentTenancy != null && currentTenancy.getRoom() != null ? currentTenancy.getRoom().getId() : null;

        List<Room> allRooms = roomRepository.searchRooms(hostId, null, null, null, null);
        return allRooms.stream()
                .filter(this::isRoomVacant)
                .filter(r -> currentRoomId == null || !r.getId().equals(currentRoomId))
                .map(AvailableRoomForDepositResponse::from)
                .toList();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public RentalContractResponse transferRoom(UUID id, TransferRoomRequest request) {
        SessionIdentity identity = getCurrentSessionIdentity();
        Principal principal = identity.principal();
        if (principal == null || principal.hostId() == null) {
            throw new AuthFailure(HttpStatus.FORBIDDEN, RentalContractMessages.FORBIDDEN);
        }
        UUID hostId = principal.hostId();
        Account currentAccount = getCurrentAccount();

        if (request == null || request.getNewRoomId() == null) {
            throw new BadRequestException(RentalContractMessages.TRANSFER_ROOM_REQUIRED);
        }
        if (request.getTransferDate() == null) {
            throw new BadRequestException(RentalContractMessages.TRANSFER_DATE_REQUIRED);
        }
        if (request.getNewRent() == null || request.getNewRent().compareTo(BigDecimal.ZERO) <= 0) {
            throw new BadRequestException(RentalContractMessages.RENT_INVALID);
        }
        if (request.getNewRent().compareTo(MAX_MONEY_AMOUNT) > 0) {
            throw new BadRequestException(RentalContractMessages.RENT_MAX_EXCEEDED);
        }

        // 1. Khóa bi quan hợp đồng thuê
        RentalContract contract = rentalContractRepository.findByIdAndHost_IdForUpdate(id, hostId)
                .orElseThrow(() -> new ResourceNotFoundException(RentalContractMessages.CONTRACT_NOT_FOUND));

        if (contract.isTerminated()) {
            throw new ConflictException(RentalContractMessages.TRANSFER_TERMINATED_CONTRACT);
        }
        if (!contract.isActive()) {
            throw new ConflictException(RentalContractMessages.CONTRACT_CANNOT_EDIT);
        }

        // 2. Xác định lượt ở hiện tại của hợp đồng
        RoomTenancy oldTenancy = contract.getTenancies().stream()
                .filter(t -> t.getToDate() == null || t.getToDate().isEqual(contract.getEndDate()))
                .findFirst()
                .orElseThrow(() -> new ConflictException("Không tìm thấy lượt ở hiện tại phù hợp để chuyển phòng"));

        UUID oldRoomId = oldTenancy.getRoom().getId();
        UUID newRoomId = request.getNewRoomId();

        // 3. Validate chuyển trùng phòng
        if (newRoomId.equals(oldRoomId)) {
            throw new BadRequestException(RentalContractMessages.TRANSFER_SAME_ROOM);
        }

        // 4. Validate thời hạn chuyển phòng: transferDate trong [oldTenancy.fromDate, contract.endDate]
        if (request.getTransferDate().isBefore(oldTenancy.getFromDate()) || request.getTransferDate().isAfter(contract.getEndDate())) {
            throw new BadRequestException(RentalContractMessages.TRANSFER_DATE_OUT_OF_RANGE);
        }

        // 5. Khóa bi quan 2 phòng theo thứ tự UUID tăng dần (Canonical Lock Ordering chống Deadlock)
        UUID firstId = oldRoomId.compareTo(newRoomId) < 0 ? oldRoomId : newRoomId;
        UUID secondId = oldRoomId.compareTo(newRoomId) < 0 ? newRoomId : oldRoomId;

        Room r1 = roomRepository.findByIdAndHostIdForUpdate(firstId, hostId)
                .orElseThrow(() -> new ResourceNotFoundException(firstId.equals(newRoomId) ? RentalContractMessages.ROOM_NOT_FOUND : "Không tìm thấy phòng hiện tại"));
        Room r2 = roomRepository.findByIdAndHostIdForUpdate(secondId, hostId)
                .orElseThrow(() -> new ResourceNotFoundException(secondId.equals(newRoomId) ? RentalContractMessages.ROOM_NOT_FOUND : "Không tìm thấy phòng hiện tại"));

        Room oldRoom = oldRoomId.equals(r1.getId()) ? r1 : r2;
        Room newRoom = newRoomId.equals(r1.getId()) ? r1 : r2;

        if (!isRoomVacant(newRoom)) {
            throw new ConflictException(RentalContractMessages.ROOM_NOT_VACANT);
        }

        // 6. Kiểm tra xung đột tương lai trên phòng mới trong [transferDate, contract.endDate]
        boolean hasDepositConflict = depositContractRepository.existsConflictingDepositReservationInPeriod(
                newRoomId, request.getTransferDate(), contract.getEndDate());
        boolean hasRentalConflict = roomTenancyRepository != null && roomTenancyRepository.existsOverlappingTenancy(
                newRoomId, contract.getId(), request.getTransferDate(), contract.getEndDate());

        if (hasDepositConflict || hasRentalConflict) {
            throw new ConflictException(RentalContractMessages.ROOM_CONFLICT_IN_TRANSFER);
        }

        // 7. Chốt lượt ở cũ (oldTenancy)
        oldTenancy.setToDate(request.getTransferDate());
        oldTenancy.setEndElectricityIndex(request.getOldRoomElectricityIndex());
        oldTenancy.setEndWaterIndex(request.getOldRoomWaterIndex());
        oldTenancy.setHandoverNote(request.getHandoverNote());

        // 8. Tạo lượt ở mới (newTenancy)
        RoomTenancy newTenancy = RoomTenancy.builder()
                .rentalContract(contract)
                .room(newRoom)
                .fromDate(request.getTransferDate())
                .toDate(contract.getEndDate())
                .rent(request.getNewRent())
                .startElectricityIndex(request.getNewRoomElectricityIndex())
                .startWaterIndex(request.getNewRoomWaterIndex())
                .build();
        contract.addTenancy(newTenancy);

        RentalContract savedContract = rentalContractRepository.save(contract);

        // 9. Đồng bộ trạng thái phòng (UC16)
        try {
            roomStateSyncService.syncRoomState(
                    oldRoom,
                    RoomStatus.OCCUPIED,
                    RoomStatus.VACANT,
                    "Chuyển phòng: Khách chuyển sang phòng " + newRoom.getCode() + " (HĐ: " + contract.getContractNumber() + ")",
                    currentAccount
            );
            roomStateSyncService.syncRoomState(
                    newRoom,
                    RoomStatus.VACANT,
                    RoomStatus.OCCUPIED,
                    "Chuyển phòng: Tiếp nhận khách từ phòng " + oldRoom.getCode() + " (HĐ: " + contract.getContractNumber() + ")",
                    currentAccount
            );
        } catch (Exception ex) {
            log.error("Lỗi khi đồng bộ trạng thái phòng khi chuyển phòng HĐ {}", contract.getContractNumber(), ex);
            throw new RuntimeException(RentalContractMessages.SYNC_ROOM_STATE_ERROR, ex);
        }

        log.info("Chuyển phòng hợp đồng thuê thành công: contractId={}, contractNumber={}, oldRoom={}, newRoom={}, transferDate={}, newRent={}",
                id, savedContract.getContractNumber(), oldRoom.getCode(), newRoom.getCode(), request.getTransferDate(), request.getNewRent());

        return RentalContractResponse.from(savedContract);
    }

    // =========================================================================
    // UC31: THANH LÝ HỢP ĐỒNG THUÊ (FC-06-12 & FC-09-21)
    // =========================================================================

    @Override
    @Transactional(rollbackFor = Exception.class)
    public TerminationRecordResponse terminateRentalContract(UUID id, TerminateRentalContractRequest request) {
        SessionIdentity identity = getCurrentSessionIdentity();
        Principal principal = identity.principal();
        if (principal == null || principal.hostId() == null) {
            throw new AuthFailure(HttpStatus.FORBIDDEN, RentalContractMessages.FORBIDDEN);
        }
        UUID hostId = principal.hostId();
        Account currentAccount = getCurrentAccount();

        // 1. Kiểm tra tham số đầu vào
        if (request == null) {
            throw new BadRequestException("Dữ liệu thanh lý không được để trống");
        }
        if (request.getEndedAt() == null) {
            throw new BadRequestException(RentalContractMessages.TERMINATE_ENDED_AT_REQUIRED);
        }
        if (request.getReason() == null || request.getReason().trim().isBlank()) {
            throw new BadRequestException(RentalContractMessages.TERMINATE_REASON_REQUIRED);
        }
        if (request.getDebtRemaining() != null && request.getDebtRemaining().compareTo(BigDecimal.ZERO) < 0) {
            throw new BadRequestException(RentalContractMessages.DEDUCTION_AMOUNT_INVALID);
        }
        if (request.getDebtRemaining() != null && request.getDebtRemaining().compareTo(MAX_MONEY_AMOUNT) > 0) {
            throw new BadRequestException(RentalContractMessages.DEBT_MAX_EXCEEDED);
        }
        if (request.getDeductionAmount() != null && request.getDeductionAmount().compareTo(BigDecimal.ZERO) < 0) {
            throw new BadRequestException(RentalContractMessages.DEDUCTION_AMOUNT_INVALID);
        }
        if (request.getDeductionAmount() != null && request.getDeductionAmount().compareTo(MAX_MONEY_AMOUNT) > 0) {
            throw new BadRequestException(RentalContractMessages.DEDUCTION_MAX_EXCEEDED);
        }
        if (request.getDeductionAmount() != null && request.getDeductionAmount().compareTo(BigDecimal.ZERO) > 0) {
            if (request.getDeductionReason() == null || request.getDeductionReason().trim().isBlank()) {
                throw new BadRequestException(RentalContractMessages.DEDUCTION_REASON_REQUIRED);
            }
        }

        // 2. Khóa bi quan hợp đồng thuê
        RentalContract contract = rentalContractRepository.findByIdAndHost_IdForUpdate(id, hostId)
                .orElseThrow(() -> new ResourceNotFoundException(RentalContractMessages.CONTRACT_NOT_FOUND));

        if (contract.isTerminated()) {
            throw new ConflictException(RentalContractMessages.TERMINATE_ALREADY_TERMINATED);
        }
        if (!contract.isActive()) {
            throw new ConflictException(RentalContractMessages.CONTRACT_CANNOT_EDIT);
        }

        // 3. Xác định lượt ở hiện tại
        RoomTenancy currentTenancy = contract.getCurrentTenancy();
        if (currentTenancy == null) {
            throw new ConflictException("Không tìm thấy lượt ở hiện tại phù hợp để thanh lý hợp đồng");
        }

        // 4. Validate ngày kết thúc thực tế: từ fromDate đến hiện tại (giờ Việt Nam)
        LocalDate today = LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh"));
        if (request.getEndedAt().isBefore(currentTenancy.getFromDate()) || request.getEndedAt().isAfter(today)) {
            throw new BadRequestException(RentalContractMessages.TERMINATE_ENDED_AT_INVALID);
        }

        // 5. Khóa bi quan phòng hiện tại
        Room room = roomRepository.findByIdAndHostIdForUpdate(currentTenancy.getRoom().getId(), hostId)
                .orElseThrow(() -> new ResourceNotFoundException(RentalContractMessages.ROOM_NOT_FOUND));

        // 6. Tính toán công nợ và hoàn cọc (UC31_FUNC_006: ưu tiên tiền cọc thực thu từ Sổ thu chi)
        BigDecimal depositHeld;
        if (dashboardDebtRepository != null) {
            UUID depositId = contract.getConvertedFrom() != null ? contract.getConvertedFrom().getId() : null;
            depositHeld = dashboardDebtRepository.calculateActualDepositHeld(hostId, contract.getId(), depositId);
        } else {
            depositHeld = contract.getDepositRequired() != null ? contract.getDepositRequired() : BigDecimal.ZERO;
        }
        BigDecimal debt;
        if (request.getDebtRemaining() != null) {
            debt = request.getDebtRemaining();
        } else if (dashboardDebtRepository != null) {
            debt = dashboardDebtRepository.summarizeContractDebt(hostId, contract.getId()).totalDebt();
        } else {
            debt = BigDecimal.ZERO;
        }
        BigDecimal deduction = request.getDeductionAmount() != null ? request.getDeductionAmount() : BigDecimal.ZERO;
        BigDecimal refundDue = depositHeld.subtract(debt).subtract(deduction);

        // 7. Chuyển trạng thái hợp đồng và đóng lượt ở
        contract.terminate(request.getEndedAt());

        // 8. Lưu biên bản thanh lý
        TerminationRecord record = TerminationRecord.builder()
                .rentalContract(contract)
                .endedAt(request.getEndedAt())
                .depositHeld(depositHeld)
                .debtRemaining(debt)
                .deductionAmount(deduction)
                .deductionReason(deduction.compareTo(BigDecimal.ZERO) > 0 ? request.getDeductionReason().trim() : null)
                .refundDue(refundDue)
                .reason(request.getReason().trim())
                .status(SettlementStatus.CONFIRMED)
                .recordedAt(java.time.Instant.now())
                .createdBy(currentAccount)
                .build();

        TerminationRecord savedRecord = terminationRecordRepository != null ? terminationRecordRepository.save(record) : record;
        rentalContractRepository.save(contract);

        // 9. Đồng bộ giải phóng phòng (UC16)
        try {
            roomStateSyncService.syncRoomState(
                    room,
                    RoomStatus.OCCUPIED,
                    RoomStatus.VACANT,
                    "Thanh lý hợp đồng thuê " + contract.getContractNumber() + ": " + request.getReason().trim(),
                    currentAccount
            );
        } catch (Exception ex) {
            log.error("Lỗi khi đồng bộ trạng thái phòng khi thanh lý HĐ {}", contract.getContractNumber(), ex);
            throw new RuntimeException(RentalContractMessages.SYNC_ROOM_STATE_ERROR, ex);
        }

        // 10. Đồng bộ sang phân hệ Tài chính (FC-09-21)
        if (settlementFinanceSyncService != null) {
            try {
                settlementFinanceSyncService.syncSettlementFinance(savedRecord);
            } catch (Exception ex) {
                log.warn("Lỗi ghi nhận tài chính khi thanh lý HĐ {}: {}", contract.getContractNumber(), ex.getMessage());
            }
        }

        // 11. UC59 (1a): Tự động hạch toán hoàn trả tiền cọc nếu Host xác nhận chi hoàn ngay khi thanh lý
        if (request.getRefundPayment() != null && cashLedgerService != null) {
            var rp = request.getRefundPayment();
            cashLedgerService.refundDeposit(
                    rp.resolveIdempotencyKey("SET-REF", savedRecord.getId()),
                    savedRecord.getId(),
                    rp.toPayment()
            );
        }

        log.info("Thanh lý hợp đồng thuê thành công: contractId={}, contractNumber={}, refundDue={}, roomCode={}",
                id, contract.getContractNumber(), refundDue, room.getCode());

        return TerminationRecordResponse.from(savedRecord);
    }

    @Override
    @Transactional(readOnly = true)
    public TerminationRecordResponse getTerminationRecord(UUID id) {
        SessionIdentity identity = getCurrentSessionIdentity();
        Principal principal = identity.principal();
        if (principal == null) {
            throw new AuthFailure(HttpStatus.FORBIDDEN, RentalContractMessages.FORBIDDEN);
        }

        if (principal.role() == AccountRole.HOST) {
            UUID hostId = principal.hostId();
            if (hostId == null) {
                throw new AuthFailure(HttpStatus.FORBIDDEN, RentalContractMessages.FORBIDDEN);
            }
            rentalContractRepository.findByIdAndHost_Id(id, hostId)
                    .orElseThrow(() -> new ResourceNotFoundException(RentalContractMessages.CONTRACT_NOT_FOUND));
        } else if (principal.role() == AccountRole.CUSTOMER) {
            UUID customerId = principal.customerId();
            if (customerId == null) {
                throw new AuthFailure(HttpStatus.FORBIDDEN, RentalContractMessages.FORBIDDEN);
            }
            rentalContractRepository.findByIdAndCustomer_Id(id, customerId)
                    .orElseThrow(() -> new ResourceNotFoundException(RentalContractMessages.CONTRACT_NOT_FOUND));
        } else {
            throw new AuthFailure(HttpStatus.FORBIDDEN, RentalContractMessages.FORBIDDEN);
        }

        if (terminationRecordRepository == null) {
            throw new ResourceNotFoundException(RentalContractMessages.TERMINATION_RECORD_NOT_FOUND);
        }

        TerminationRecord record = terminationRecordRepository.findByRentalContract_Id(id)
                .orElseThrow(() -> new ResourceNotFoundException(RentalContractMessages.TERMINATION_RECORD_NOT_FOUND));

        return TerminationRecordResponse.from(record);
    }

    // =========================================================================
    // HELPER METHODS
    // =========================================================================

    private boolean isRoomVacant(Room room) {
        if (room == null || room.getId() == null) {
            return false;
        }
        UUID roomId = room.getId();
        if (depositContractRepository.existsByRoom_IdAndStatus(roomId, DepositStatus.RESERVED)) {
            return false;
        }
        if (roomOccupancyChecker != null && roomOccupancyChecker.hasActiveTenancy(roomId)) {
            return false;
        }
        return !Boolean.TRUE.equals(room.getMaintenance());
    }

    private String generateRentalContractNumber(UUID hostId) {
        String datePrefix = LocalDate.now().format(DateTimeFormatter.BASIC_ISO_DATE);
        String contractNumber;
        int attempts = 0;
        do {
            String suffix = UUID.randomUUID().toString().substring(0, 4).toUpperCase(Locale.ROOT);
            contractNumber = "HDT-" + datePrefix + "-" + suffix;
            attempts++;
        } while (contractRepository.existsByHost_IdAndContractNumber(hostId, contractNumber) && attempts < 10);

        return contractNumber;
    }

    private ContractParties buildPartiesSnapshot(Host host, Customer customer) {
        if (host == null || customer == null) {
            return null;
        }
        return ContractParties.builder()
                .hostName(host.getBusinessName())
                .hostAddress(host.getOfficeAddress())
                .customerName(customer.getFullName())
                .identityNo(customer.getIdentityNo())
                .phone(customer.getPhone())
                .build();
    }

    private SessionIdentity getCurrentSessionIdentity() {
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !(authentication.getPrincipal() instanceof SessionIdentity identity)) {
            throw new AuthFailure(HttpStatus.UNAUTHORIZED, RentalContractMessages.SESSION_INVALID);
        }
        if (identity.principal() == null) {
            throw new AuthFailure(HttpStatus.FORBIDDEN, RentalContractMessages.FORBIDDEN);
        }
        return identity;
    }

    private UUID getCurrentHostId() {
        UUID hostId = getCurrentSessionIdentity().principal().hostId();
        if (hostId == null) {
            throw new AuthFailure(HttpStatus.FORBIDDEN, RentalContractMessages.FORBIDDEN);
        }
        return hostId;
    }

    private UUID getCurrentCustomerId() {
        UUID customerId = getCurrentSessionIdentity().principal().customerId();
        if (customerId == null) {
            throw new AuthFailure(HttpStatus.FORBIDDEN, RentalContractMessages.FORBIDDEN);
        }
        return customerId;
    }

    private Account getCurrentAccount() {
        UUID accountId = getCurrentSessionIdentity().principal().accountId();
        return accountRepository.findById(accountId)
                .orElseThrow(() -> new AuthFailure(HttpStatus.UNAUTHORIZED, RentalContractMessages.SESSION_INVALID));
    }
}
