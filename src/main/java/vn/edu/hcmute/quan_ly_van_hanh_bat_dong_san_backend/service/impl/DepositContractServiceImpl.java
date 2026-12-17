package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl;

import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Predicate;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.lang.Nullable;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.DepositContractMessages;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.IdentityType;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.CancelDepositContractRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.CreateDepositContractRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.DepositContractFilterRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.QuickCreateCustomerRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.UpdateDepositContractRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.AvailableCustomerForDepositResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.AvailableRoomForDepositResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.DepositContractResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.AuthFailure;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.BadRequestException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.ConflictException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.PropertyOperationException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.ResourceNotFoundException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.ContractParties;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.CustomerInfo;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.SessionIdentity;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.CashLedgerService;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.DepositContractService;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.RoomOccupancyChecker;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.RoomStateSyncService;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.*;

@Service
@Slf4j
public class DepositContractServiceImpl implements DepositContractService {

    private final DepositContractRepository depositContractRepository;
    private final ContractRepository contractRepository;
    private final RoomRepository roomRepository;
    private final CustomerRepository customerRepository;
    private final HostRepository hostRepository;
    private final AccountRepository accountRepository;
    private final RoomStateSyncService roomStateSyncService;
    private final RoomOccupancyChecker roomOccupancyChecker;
    private final RentalContractRepository rentalContractRepository;
    private final CashLedgerService cashLedgerService;

    private final SecurityAuditLogJpaRepository auditRepository;

    @Autowired
    public DepositContractServiceImpl(
            DepositContractRepository depositContractRepository,
            ContractRepository contractRepository,
            RoomRepository roomRepository,
            CustomerRepository customerRepository,
            HostRepository hostRepository,
            AccountRepository accountRepository,
            RoomStateSyncService roomStateSyncService,
            RoomOccupancyChecker roomOccupancyChecker,
            @Nullable RentalContractRepository rentalContractRepository,
            @Nullable CashLedgerService cashLedgerService,
            SecurityAuditLogJpaRepository auditRepository) {
        this.depositContractRepository = depositContractRepository;
        this.contractRepository = contractRepository;
        this.roomRepository = roomRepository;
        this.customerRepository = customerRepository;
        this.hostRepository = hostRepository;
        this.accountRepository = accountRepository;
        this.roomStateSyncService = roomStateSyncService;
        this.roomOccupancyChecker = roomOccupancyChecker;
        this.rentalContractRepository = rentalContractRepository;
        this.cashLedgerService = cashLedgerService;
        this.auditRepository = auditRepository;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public DepositContractResponse createDepositContract(CreateDepositContractRequest request) {
        UUID hostId = getCurrentHostId();
        Account currentAccount = getCurrentAccount();
        log.info("Bắt đầu tạo hợp đồng đặt cọc: hostId={}, customerId={}, roomId={}",
                hostId, request.getCustomerId(), request.getRoomId());

        // 1. Kiểm tra tính hợp lệ cơ bản của dữ liệu đầu vào (Ngoại lệ 5a, 7a, 7b)
        validateBasicTerms(request.getCustomerId(), request.getRoomId(),
                request.getAmountRequired(), request.getReservedFrom(), request.getMoveInDate());

        // 2. Xác minh Host tồn tại
        Host host = hostRepository.findById(hostId)
                .orElseThrow(() -> new AuthFailure(HttpStatus.UNAUTHORIZED, DepositContractMessages.SESSION_INVALID));

        // 3. Xác minh Customer thuộc Host
        Customer customer = customerRepository.findByIdAndHost_Id(request.getCustomerId(), hostId)
                .orElseThrow(() -> new ResourceNotFoundException(DepositContractMessages.CUSTOMER_NOT_FOUND));

        // 4. Xác minh Room thuộc Host
        Room room = roomRepository.findByIdAndHostIdWithHierarchy(request.getRoomId(), hostId)
                .orElseThrow(() -> new ResourceNotFoundException(DepositContractMessages.ROOM_NOT_FOUND));

        // 5. Kiểm tra phòng phải đang ở trạng thái VACANT (Ngoại lệ 9d)
        if (!isRoomVacant(room)) {
            log.warn("Phòng roomId={} không khả dụng để đặt cọc", room.getId());
            throw new ConflictException(DepositContractMessages.ROOM_NOT_VACANT);
        }

        // 6. Tự động sinh số hợp đồng duy nhất
        String contractNumber = generateContractNumber(hostId);

        // 7. Chụp thông tin các bên tại thời điểm tạo
        ContractParties snapshot = buildPartiesSnapshot(host, customer);

        // 8. Tạo bản ghi DepositContract
        DepositContract contract = new DepositContract();
        contract.setHost(host);
        contract.setCustomer(customer);
        contract.setRoom(room);
        contract.setContractNumber(contractNumber);
        contract.setAmountRequired(request.getAmountRequired());
        contract.setReservedFrom(request.getReservedFrom());
        contract.setMoveInDate(request.getMoveInDate());
        contract.setStatus(DepositStatus.RESERVED);
        contract.setNote(request.getNote() != null ? request.getNote().trim() : null);
        contract.setPartySnapshot(snapshot);

        DepositContract saved = depositContractRepository.save(contract);

        // 9. Kích hoạt UC16 - Đồng bộ trạng thái phòng sang RESERVED
        try {
            roomStateSyncService.syncRoomState(
                    room,
                    RoomStatus.VACANT,
                    RoomStatus.RESERVED,
                    "Lập hợp đồng đặt cọc " + contractNumber,
                    currentAccount
            );
        } catch (Exception e) {
            log.error("Lỗi khi đồng bộ trạng thái phòng khi tạo hợp đồng: {}", e.getMessage(), e);
            throw new PropertyOperationException(DepositContractMessages.SYNC_ROOM_STATE_ERROR, e);
        }

        if (request.getDepositPayment() != null && cashLedgerService != null) {
            var dp = request.getDepositPayment();
            cashLedgerService.receiveDeposit(
                    dp.resolveIdempotencyKey("DEP-REC", saved.getId()),
                    saved.getId(),
                    dp.toPayment()
            );
        }

        log.info("Tạo hợp đồng đặt cọc thành công: contractId={}, contractNumber={}", saved.getId(), contractNumber);
        return DepositContractResponse.from(saved);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public DepositContractResponse updateDepositContract(UUID id, UpdateDepositContractRequest request) {
        UUID hostId = getCurrentHostId();
        Account currentAccount = getCurrentAccount();
        log.info("Bắt đầu cập nhật hợp đồng đặt cọc: id={}, hostId={}", id, hostId);

        // 1. Kiểm tra tính hợp lệ cơ bản của dữ liệu đầu vào (Ngoại lệ 5a, 7a, 7b)
        validateBasicTerms(request.getCustomerId(), request.getRoomId(),
                request.getAmountRequired(), request.getReservedFrom(), request.getMoveInDate());

        // 2. Tìm hợp đồng đặt cọc thuộc quyền Host
        DepositContract contract = depositContractRepository.findByIdAndHost_Id(id, hostId)
                .orElseThrow(() -> new ResourceNotFoundException(DepositContractMessages.CONTRACT_NOT_FOUND));

        // 3. Kiểm tra trạng thái có được phép sửa không (Ngoại lệ 3e)
        if (!contract.canModify()) {
            log.warn("Hợp đồng đặt cọc id={} ở trạng thái {} không thể chỉnh sửa", id, contract.getStatus());
            throw new ConflictException(DepositContractMessages.CONTRACT_CANNOT_EDIT);
        }

        // 4. Xác minh Customer mới/hiện tại thuộc Host
        Customer customer = customerRepository.findByIdAndHost_Id(request.getCustomerId(), hostId)
                .orElseThrow(() -> new ResourceNotFoundException(DepositContractMessages.CUSTOMER_NOT_FOUND));

        // Editing terms must never refresh historical data from current profiles.
        ContractParties snapshot = contract.getPartySnapshot();
        UUID previousCustomerId = contract.getCustomer().getId();
        if (!Objects.equals(previousCustomerId, customer.getId())) {
            snapshot = withCustomer(snapshot == null ? ContractParties.builder() : snapshot.toBuilder(), customer);
            var actor = getCurrentSessionIdentity().principal();
            auditRepository.save(SecurityAuditLog.create(actor.accountId(), actor.role().name(), hostId,
                    customer.getId(), "DEPOSIT_CONTRACT", id, "DEPOSIT_CUSTOMER_CHANGED",
                    "previousCustomerId=" + previousCustomerId + ", customerId=" + customer.getId(),
                    java.time.Instant.now()));
        }

        Room oldRoom = contract.getRoom();
        boolean isRoomChanged = !oldRoom.getId().equals(request.getRoomId());

        if (!isRoomChanged) {
            // Luồng thay thế 1: Cập nhật thông tin không đổi phòng
            contract.updateDetails(
                    customer,
                    oldRoom,
                    request.getAmountRequired(),
                    request.getReservedFrom(),
                    request.getMoveInDate(),
                    request.getNote() != null ? request.getNote().trim() : null,
                    snapshot
            );
            DepositContract updated = depositContractRepository.save(contract);
            log.info("Cập nhật hợp đồng đặt cọc (không đổi phòng) thành công: id={}", id);
            return DepositContractResponse.from(updated);
        } else {
            // Luồng thay thế 2: Cập nhật hợp đồng có đổi phòng
            Room newRoom = roomRepository.findByIdAndHostIdWithHierarchy(request.getRoomId(), hostId)
                    .orElseThrow(() -> new ResourceNotFoundException(DepositContractMessages.ROOM_NOT_FOUND));

            // Kiểm tra phòng mới phải đang ở trạng thái VACANT (Ngoại lệ 4f)
            if (!isRoomVacant(newRoom)) {
                log.warn("Phòng mới roomId={} không khả dụng để đặt cọc", newRoom.getId());
                throw new ConflictException(DepositContractMessages.NEW_ROOM_NOT_VACANT);
            }

            // Đồng bộ trạng thái 2 phòng qua UC16:
            try {
                // Phòng cũ: RESERVED -> VACANT
                roomStateSyncService.syncRoomState(
                        oldRoom,
                        RoomStatus.RESERVED,
                        RoomStatus.VACANT,
                        "Đổi phòng trong hợp đồng đặt cọc " + contract.getContractNumber(),
                        currentAccount
                );

                // Phòng mới: VACANT -> RESERVED
                roomStateSyncService.syncRoomState(
                        newRoom,
                        RoomStatus.VACANT,
                        RoomStatus.RESERVED,
                        "Đổi sang phòng này trong hợp đồng đặt cọc " + contract.getContractNumber(),
                        currentAccount
                );
            } catch (Exception e) {
                log.error("Lỗi khi đồng bộ trạng thái 2 phòng khi đổi phòng: {}", e.getMessage(), e);
                throw new PropertyOperationException(DepositContractMessages.SYNC_ROOM_STATE_ERROR, e);
            }

            // Cập nhật thông tin phòng mới vào hợp đồng
            contract.updateDetails(
                    customer,
                    newRoom,
                    request.getAmountRequired(),
                    request.getReservedFrom(),
                    request.getMoveInDate(),
                    request.getNote() != null ? request.getNote().trim() : null,
                    snapshot
            );

            DepositContract updated = depositContractRepository.save(contract);
            log.info("Cập nhật hợp đồng đặt cọc và đổi phòng thành công: id={}, oldRoom={}, newRoom={}",
                    id, oldRoom.getCode(), newRoom.getCode());
            return DepositContractResponse.from(updated);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public DepositContractResponse cancelDepositContract(UUID id, CancelDepositContractRequest request) {
        UUID hostId = getCurrentHostId();
        Account currentAccount = getCurrentAccount();
        log.info("Bắt đầu hủy hợp đồng đặt cọc: id={}, hostId={}", id, hostId);

        // 1. Kiểm tra lý do hủy
        String reason = request != null && request.getReason() != null ? request.getReason().trim() : "";
        if (reason.isEmpty()) {
            throw new BadRequestException(DepositContractMessages.CANCEL_REASON_REQUIRED);
        }

        // 2. Tìm hợp đồng và áp dụng Khóa bi quan để chống Race Condition (Ngoại lệ 3e)
        DepositContract contract = depositContractRepository.findByIdAndHost_IdForUpdate(id, hostId)
                .orElseThrow(() -> new ResourceNotFoundException(DepositContractMessages.CONTRACT_NOT_FOUND));

        // 3. Kiểm tra trạng thái hợp đồng (Ngoại lệ 4b, 4c)
        DepositStatus previousStatus = contract.getStatus();
        if (previousStatus == DepositStatus.CONVERTED) {
            throw new ConflictException(DepositContractMessages.CONTRACT_ALREADY_CONVERTED);
        }
        if (previousStatus == DepositStatus.CANCELLED) {
            throw new ConflictException(DepositContractMessages.CONTRACT_ALREADY_CANCELLED);
        }
        if (!contract.canCancel()) {
            throw new ConflictException("Hợp đồng đặt cọc không ở trạng thái hợp lệ để hủy");
        }

        // 4. Cập nhật trạng thái hợp đồng sang CANCELLED
        contract.cancel(reason);
        DepositContract saved = depositContractRepository.save(contract);

        // 5. Kích hoạt UC16 - Đồng bộ trạng thái phòng về VACANT
        // QUAN TRỌNG: Chỉ hoàn trả trạng thái phòng khi trước đó hợp đồng đang RESERVED.
        // Nếu hợp đồng đang ở trạng thái DRAFT (chưa từng giữ chỗ phòng), không gọi UC16 để tránh sai lệch lịch sử phòng.
        if (previousStatus == DepositStatus.RESERVED) {
            Room room = contract.getRoom();
            if (room != null) {
                try {
                    roomStateSyncService.syncRoomState(
                            room,
                            RoomStatus.RESERVED,
                            RoomStatus.VACANT,
                            "Hủy hợp đồng đặt cọc " + contract.getContractNumber() + ": " + reason,
                            currentAccount
                    );
                    log.info("Đã đồng bộ trạng thái phòng {} về VACANT sau khi hủy hợp đồng {}", room.getCode(), contract.getContractNumber());
                } catch (Exception e) {
                    log.error("Lỗi khi đồng bộ trạng thái phòng khi hủy hợp đồng đặt cọc: {}", e.getMessage(), e);
                    throw new PropertyOperationException(DepositContractMessages.SYNC_ROOM_STATE_ERROR, e);
                }
            }
        } else {
            log.info("Hợp đồng id={} ở trạng thái DRAFT, hủy hợp đồng mà không cần hoàn trả trạng thái phòng", id);
        }

        if (request != null && request.getRefundPayment() != null && cashLedgerService != null) {
            var rp = request.getRefundPayment();
            cashLedgerService.refundCancelledDeposit(
                    rp.resolveIdempotencyKey("DEP-REF", saved.getId()),
                    saved.getId(),
                    rp.toPayment()
            );
        }

        log.info("Hủy hợp đồng đặt cọc thành công: id={}, contractNumber={}", saved.getId(), saved.getContractNumber());
        return DepositContractResponse.from(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public DepositContractResponse getDepositContractDetail(UUID id) {
        UUID hostId = getCurrentHostId();
        DepositContract contract = depositContractRepository.findByIdAndHost_Id(id, hostId)
                .orElseThrow(() -> new ResourceNotFoundException(DepositContractMessages.CONTRACT_NOT_FOUND));
        if (contract.getStatus() == DepositStatus.CONVERTED && rentalContractRepository != null) {
            var rentalOpt = rentalContractRepository.findByConvertedFrom_IdAndHost_Id(contract.getId(), hostId);
            if (rentalOpt.isPresent()) {
                var rental = rentalOpt.get();
                return DepositContractResponse.from(contract, rental.getId(), rental.getContractNumber());
            }
        }
        return DepositContractResponse.from(contract);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<DepositContractResponse> searchDepositContracts(DepositContractFilterRequest filter, Pageable pageable) {
        UUID hostId = getCurrentHostId();
        String keyword = filter != null && filter.getKeyword() != null && !filter.getKeyword().isBlank()
                ? filter.getKeyword().trim()
                : null;
        DepositStatus status = filter != null ? filter.getStatus() : null;
        UUID roomId = filter != null ? filter.getRoomId() : null;

        Pageable safePageable = pageable != null ? pageable : PageRequest.of(0, 20, Sort.by(Sort.Direction.DESC, "createdAt"));

        Specification<DepositContract> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("host").get("id"), hostId));

            if (status != null) {
                predicates.add(cb.equal(root.get("status"), status));
            }
            if (roomId != null) {
                predicates.add(cb.equal(root.get("room").get("id"), roomId));
            }
            if (keyword != null && !keyword.isBlank()) {
                String pattern = "%" + keyword.toLowerCase() + "%";
                Join<Object, Object> room = root.join("room", JoinType.LEFT);
                Join<Object, Object> customer = root.join("customer", JoinType.LEFT);

                Predicate p1 = cb.like(cb.lower(root.get("contractNumber")), pattern);
                Predicate p2 = cb.like(cb.lower(customer.get("fullName")), pattern);
                Predicate p3 = cb.and(
                        cb.isNotNull(customer.get("phone")),
                        cb.like(cb.lower(customer.get("phone")), pattern)
                );
                Predicate p4 = cb.like(cb.lower(room.get("code")), pattern);
                Predicate p5 = cb.like(cb.lower(room.get("name")), pattern);

                Predicate signedName = cb.like(cb.lower(cb.function("jsonb_extract_path_text", String.class,
                        root.get("partySnapshot"), cb.literal("customerName"))), pattern);
                Predicate signedPhone = cb.like(cb.function("jsonb_extract_path_text", String.class,
                        root.get("partySnapshot"), cb.literal("phone")), pattern);
                predicates.add(cb.or(p1, p2, p3, p4, p5, signedName, signedPhone));
            }

            return cb.and(predicates.toArray(new Predicate[0]));
        };

        Page<DepositContract> page = depositContractRepository.findAll(spec, safePageable);
        return page.map(dc -> {
            if (dc.getStatus() == DepositStatus.CONVERTED && rentalContractRepository != null) {
                var rentalOpt = rentalContractRepository.findByConvertedFrom_IdAndHost_Id(dc.getId(), hostId);
                if (rentalOpt.isPresent()) {
                    var rental = rentalOpt.get();
                    return DepositContractResponse.from(dc, rental.getId(), rental.getContractNumber());
                }
            }
            return DepositContractResponse.from(dc);
        });
    }

    @Override
    @Transactional(readOnly = true)
    public List<AvailableRoomForDepositResponse> getAvailableRoomsForDeposit() {
        UUID hostId = getCurrentHostId();
        List<Room> allRooms = roomRepository.searchRooms(hostId, null, null, null, null);

        return allRooms.stream()
                .filter(this::isRoomVacant)
                .map(AvailableRoomForDepositResponse::from)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<AvailableCustomerForDepositResponse> getAvailableCustomersForDeposit() {
        UUID hostId = getCurrentHostId();
        List<Customer> customers = customerRepository.findAllByHost_IdOrderByFullNameAsc(hostId);
        return customers.stream()
                .map(AvailableCustomerForDepositResponse::from)
                .toList();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public AvailableCustomerForDepositResponse quickCreateCustomer(QuickCreateCustomerRequest request) {
        UUID hostId = getCurrentHostId();
        Host host = hostRepository.findById(hostId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy thông tin Host"));

        String fullName = request.getFullName() != null ? request.getFullName().trim() : "";
        if (fullName.isBlank()) {
            throw new BadRequestException("Họ và tên khách thuê không được để trống");
        }

        String identityNo = request.getIdentityNo() != null && !request.getIdentityNo().isBlank()
                ? request.getIdentityNo().trim()
                : null;
        IdentityType identityType = identityNo != null
                ? (request.getIdentityType() != null ? request.getIdentityType() : IdentityType.CCCD)
                : null;

        if (identityNo != null) {
            boolean exists = customerRepository.findAllByHost_IdOrderByFullNameAsc(hostId).stream()
                    .anyMatch(c -> identityNo.equalsIgnoreCase(c.getIdentityNo()));
            if (exists) {
                throw new ConflictException("Số định danh (CCCD/CMND) này đã tồn tại trong danh sách khách thuê của bạn");
            }
        }

        String phone = request.getPhone() != null && !request.getPhone().isBlank()
                ? request.getPhone().trim()
                : null;
        String email = request.getEmail() != null && !request.getEmail().isBlank()
                ? request.getEmail().trim()
                : null;

        CustomerInfo info = new CustomerInfo(
                fullName,
                phone,
                email,
                identityType,
                identityNo,
                null,
                null,
                null
        );

        Customer customer = new Customer(host, info);
        customer = customerRepository.save(customer);
        log.info("Host {} tạo nhanh khách thuê thành công: id={}, fullName={}", hostId, customer.getId(), customer.getFullName());
        return AvailableCustomerForDepositResponse.from(customer);
    }

    // --- Private Helper Methods ---

    private void validateBasicTerms(UUID customerId, UUID roomId, BigDecimal amountRequired,
                                    LocalDate reservedFrom, LocalDate moveInDate) {
        if (customerId == null || roomId == null) {
            throw new BadRequestException(DepositContractMessages.CUSTOMER_ROOM_REQUIRED);
        }
        if (amountRequired == null || amountRequired.compareTo(BigDecimal.ZERO) <= 0) {
            throw new BadRequestException(DepositContractMessages.DEPOSIT_AMOUNT_INVALID);
        }
        if (reservedFrom == null) {
            throw new BadRequestException(DepositContractMessages.RESERVED_FROM_REQUIRED);
        }
        if (moveInDate == null) {
            throw new BadRequestException(DepositContractMessages.MOVE_IN_DATE_REQUIRED);
        }
        if (moveInDate.isBefore(reservedFrom)) {
            throw new BadRequestException(DepositContractMessages.MOVE_IN_DATE_INVALID);
        }
    }

    private boolean isRoomVacant(Room room) {
        if (room == null || room.getId() == null) {
            return false;
        }
        UUID roomId = room.getId();
        if (depositContractRepository.existsByRoom_IdAndStatus(roomId, DepositStatus.RESERVED)) {
            return false;
        }
        if (roomOccupancyChecker.hasActiveTenancy(roomId)) {
            return false;
        }
        return !Boolean.TRUE.equals(room.getMaintenance());
    }

    private String generateContractNumber(UUID hostId) {
        String datePrefix = LocalDate.now().format(DateTimeFormatter.BASIC_ISO_DATE);
        String contractNumber;
        int attempts = 0;
        do {
            String suffix = UUID.randomUUID().toString().substring(0, 4).toUpperCase(Locale.ROOT);
            contractNumber = "HDC-" + datePrefix + "-" + suffix;
            attempts++;
        } while (contractRepository.existsByHost_IdAndContractNumber(hostId, contractNumber) && attempts < 10);

        return contractNumber;
    }

    private ContractParties buildPartiesSnapshot(Host host, Customer customer) {
        return withCustomer(ContractParties.builder()
                .hostName(host.getBusinessName())
                .hostAddress(host.getOfficeAddress())
                .hostPhone(host.getBusinessPhone())
                .hostEmail(host.getBusinessEmail()), customer);
    }

    private ContractParties withCustomer(ContractParties.ContractPartiesBuilder builder, Customer customer) {
        return builder.customerEmail(customer.getEmail())
                .customerAddress(customer.getAddress())
                .customerBirthDate(customer.getBirthDate() == null ? null : customer.getBirthDate().toString())
                .customerName(customer.getFullName())
                .identityNo(customer.getIdentityNo())
                .phone(customer.getPhone())
                .build();
    }

    private SessionIdentity getCurrentSessionIdentity() {
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !(authentication.getPrincipal() instanceof SessionIdentity identity)) {
            throw new AuthFailure(HttpStatus.UNAUTHORIZED, DepositContractMessages.SESSION_INVALID);
        }
        if (identity.principal() == null || identity.principal().hostId() == null) {
            throw new AuthFailure(HttpStatus.FORBIDDEN, DepositContractMessages.FORBIDDEN);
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

