package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.RentalContractMessages;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.ConvertDepositToRentalRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.RentalContractResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.AuthFailure;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.BadRequestException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.ConflictException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.ResourceNotFoundException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.ContractParties;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.SessionIdentity;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.RentalContractService;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.RoomStateSyncService;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class RentalContractServiceImpl implements RentalContractService {

    private final RentalContractRepository rentalContractRepository;
    private final DepositContractRepository depositContractRepository;
    private final RoomRepository roomRepository;
    private final ContractRepository contractRepository;
    private final AccountRepository accountRepository;
    private final RoomStateSyncService roomStateSyncService;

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
        int cycleMonths = request.getCycleMonths() != null ? request.getCycleMonths() : 1;
        if (cycleMonths < 1) {
            throw new BadRequestException(RentalContractMessages.CYCLE_MONTHS_INVALID);
        }
        int billingAnchor = request.getBillingAnchor() != null ? request.getBillingAnchor() : 1;
        if (billingAnchor < 1 || billingAnchor > 31) {
            throw new BadRequestException(RentalContractMessages.BILLING_ANCHOR_INVALID);
        }

        // 2. Khóa bi quan và kiểm tra hợp đồng đặt cọc nguồn
        DepositContract depositContract = depositContractRepository.findByIdAndHost_IdForUpdate(depositId, hostId)
                .orElseThrow(() -> new ResourceNotFoundException(RentalContractMessages.DEPOSIT_NOT_FOUND));

        if (depositContract.getStatus() == DepositStatus.CONVERTED) {
            throw new ConflictException(RentalContractMessages.CONTRACT_ALREADY_CONVERTED);
        }
        if (depositContract.getStatus() == DepositStatus.CANCELLED) {
            throw new ConflictException(RentalContractMessages.CONTRACT_ALREADY_CANCELLED);
        }
        if (depositContract.getStatus() != DepositStatus.RESERVED) {
            throw new ConflictException(RentalContractMessages.DEPOSIT_MUST_BE_RESERVED);
        }

        // 3. Khóa bi quan Room
        Room room = depositContract.getRoom();
        if (room == null) {
            throw new ConflictException("Hợp đồng đặt cọc không có thông tin phòng liên kết");
        }
        Room lockedRoom = roomRepository.findByIdAndHostIdForUpdate(room.getId(), hostId)
                .orElseThrow(() -> new ResourceNotFoundException("Phòng không tồn tại hoặc không thuộc quyền quản lý"));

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

        return RentalContractResponse.from(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public RentalContractResponse getRentalContractDetail(UUID id) {
        UUID hostId = getCurrentHostId();
        RentalContract contract = rentalContractRepository.findByIdAndHost_Id(id, hostId)
                .orElseThrow(() -> new ResourceNotFoundException(RentalContractMessages.CONTRACT_NOT_FOUND));
        return RentalContractResponse.from(contract);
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
        if (identity.principal() == null || identity.principal().hostId() == null) {
            throw new AuthFailure(HttpStatus.FORBIDDEN, RentalContractMessages.FORBIDDEN);
        }
        return identity;
    }

    private UUID getCurrentHostId() {
        return getCurrentSessionIdentity().principal().hostId();
    }

    private Account getCurrentAccount() {
        UUID accountId = getCurrentSessionIdentity().principal().accountId();
        if (accountId == null) {
            return null;
        }
        return accountRepository.findById(accountId).orElse(null);
    }
}

