package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl;

import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AssetState;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.CatalogSystemCode;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.ChargeMethod;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.RentalContractMessages;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.AssetConditionInput;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.CreateHandoverReportRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.MeterSnapshotInput;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.AuthFailure;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.BadRequestException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.ConflictException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.ResourceNotFoundException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.HandoverService;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.SessionIdentity;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class HandoverServiceImpl implements HandoverService {

    private final RentalContractRepository rentalContractRepository;
    private final RoomTenancyRepository roomTenancyRepository;
    private final HandoverReportRepository handoverReportRepository;
    private final HandoverAssetConditionRepository handoverAssetConditionRepository;
    private final HandoverMeterSnapshotRepository handoverMeterSnapshotRepository;
    private final AssetPlacementRepository assetPlacementRepository;
    private final AssetRepository assetRepository;
    private final AssetConditionRecordRepository assetConditionRecordRepository;
    private final CatalogServiceRepository catalogServiceRepository;
    private final AccountRepository accountRepository;

    @Override
    @Transactional(readOnly = true)
    public HandoverTemplateResponse getHandoverTemplate(UUID contractId, HandoverType type) {
        UUID hostId = getCurrentHostId();
        RentalContract contract = rentalContractRepository.findByIdAndHost_Id(contractId, hostId)
                .orElseThrow(() -> new ResourceNotFoundException(RentalContractMessages.CONTRACT_NOT_FOUND));

        RoomTenancy currentTenancy = contract.getCurrentTenancy();
        if (currentTenancy == null) {
            throw new ConflictException("Không tìm thấy thông tin lượt ở hợp đồng");
        }

        HandoverType targetType = type != null ? type : HandoverType.MOVE_IN;
        boolean hasConfirmedMoveIn = handoverReportRepository
                .existsByRoomTenancy_IdAndTypeAndConfirmedTrue(currentTenancy.getId(), HandoverType.MOVE_IN);
        boolean hasConfirmedMoveOut = handoverReportRepository
                .existsByRoomTenancy_IdAndTypeAndConfirmedTrue(currentTenancy.getId(), HandoverType.MOVE_OUT);

        HandoverReport confirmedMoveInReport = handoverReportRepository
                .findFirstByRoomTenancy_IdAndTypeAndConfirmedTrueOrderByRecordedAtDesc(currentTenancy.getId(), HandoverType.MOVE_IN)
                .orElse(null);

        Optional<HandoverReport> latestReport = handoverReportRepository
                .findFirstByRoomTenancy_IdAndTypeOrderByRecordedAtDesc(currentTenancy.getId(), targetType);

        HandoverReportResponse draftReport = latestReport.filter(r -> !r.isConfirmed())
                .map(r -> toReportResponse(r, confirmedMoveInReport)).orElse(null);
        HandoverReportResponse confirmedReport = latestReport.filter(HandoverReport::isConfirmed)
                .map(r -> toReportResponse(r, confirmedMoveInReport)).orElse(null);

        // Available Assets in Room
        List<AvailableAssetItemResponse> availableAssets = new ArrayList<>();
        if (currentTenancy.getRoom() != null) {
            List<AssetPlacement> placements = assetPlacementRepository.effectiveForRoom(
                    currentTenancy.getRoom().getId(), hostId, Instant.now());
            for (AssetPlacement p : placements) {
                Asset a = p.getAsset();
                AssetState initialCondition = null;
                String initialNote = null;
                if (confirmedMoveInReport != null && confirmedMoveInReport.getAssetConditions() != null) {
                    for (HandoverAssetCondition ac : confirmedMoveInReport.getAssetConditions()) {
                        if (ac.getAsset() != null && ac.getAsset().getId().equals(a.getId())) {
                            initialCondition = ac.getCondition();
                            initialNote = ac.getNote();
                            break;
                        }
                    }
                }
                if (initialCondition == null) {
                    initialCondition = p.getConditionAtStart() != null ? p.getConditionAtStart() : a.getCondition();
                    initialNote = a.getNote();
                }

                availableAssets.add(AvailableAssetItemResponse.builder()
                        .assetId(a.getId())
                        .assetName(a.getName())
                        .currentCondition(a.getCondition())
                        .note(a.getNote())
                        .initialCondition(initialCondition)
                        .initialNote(initialNote)
                        .build());
            }
        }

        // Available Metered Services
        List<AvailableServiceItemResponse> availableServices = new ArrayList<>();
        List<CatalogService> meteredServices = catalogServiceRepository.findAllByHostIdAndMethodOrderByNameAsc(hostId, ChargeMethod.METERED);
        for (CatalogService s : meteredServices) {
            BigDecimal initial = findInitialMeterIndex(s.getId(), confirmedMoveInReport, currentTenancy);
            if (initial == null && targetType == HandoverType.MOVE_IN) {
                initial = BigDecimal.ZERO;
            }

            availableServices.add(AvailableServiceItemResponse.builder()
                    .serviceId(s.getId())
                    .serviceName(s.getName())
                    .unit(s.getUnit())
                    .systemCode(s.getSystemCode())
                    .initialIndex(initial)
                    .build());
        }

        return HandoverTemplateResponse.builder()
                .contractId(contract.getId())
                .contractNumber(contract.getContractNumber())
                .roomId(currentTenancy.getRoom() != null ? currentTenancy.getRoom().getId() : null)
                .roomCode(currentTenancy.getRoom() != null ? currentTenancy.getRoom().getCode() : null)
                .roomName(currentTenancy.getRoom() != null ? currentTenancy.getRoom().getName() : null)
                .customerName(contract.getCustomer() != null ? contract.getCustomer().getFullName() : null)
                .customerPhone(contract.getCustomer() != null ? contract.getCustomer().getPhone() : null)
                .startDate(contract.getStartDate())
                .endDate(contract.getEndDate())
                .hasConfirmedMoveIn(hasConfirmedMoveIn)
                .hasConfirmedMoveOut(hasConfirmedMoveOut)
                .confirmedMoveInReport(confirmedMoveInReport != null ? HandoverReportResponse.fromEntity(confirmedMoveInReport) : null)
                .draftReport(draftReport)
                .confirmedReport(confirmedReport)
                .availableAssets(availableAssets)
                .availableServices(availableServices)
                .build();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public HandoverReportResponse createHandoverReport(UUID contractId, CreateHandoverReportRequest request) {
        UUID hostId = getCurrentHostId();
        Account account = getCurrentAccount();

        // 1. Khóa hợp đồng bi quan
        RentalContract contract = rentalContractRepository.findByIdAndHost_IdForUpdate(contractId, hostId)
                .orElseThrow(() -> new ResourceNotFoundException(RentalContractMessages.CONTRACT_NOT_FOUND));

        if (contract.getStatus() != RentalStatus.ACTIVE) {
            throw new ConflictException(RentalContractMessages.CONTRACT_CANNOT_EDIT);
        }

        // 2. Tìm lượt ở hiện tại & khóa bi quan
        RoomTenancy currentTenancy = contract.getCurrentTenancy();
        if (currentTenancy == null) {
            throw new ConflictException("Không tìm thấy thông tin lượt ở hợp lệ cho hợp đồng thuê");
        }
        currentTenancy = roomTenancyRepository.findByIdForUpdate(currentTenancy.getId()).orElse(currentTenancy);

        HandoverType type = request.getType() != null ? request.getType() : HandoverType.MOVE_IN;

        // Nếu đã có bản nháp chưa xác nhận cho lượt ở này, tái sử dụng và cập nhật bản nháp
        Optional<HandoverReport> existingDraft = handoverReportRepository
                .findFirstByRoomTenancy_IdAndTypeOrderByRecordedAtDesc(currentTenancy.getId(), type)
                .filter(r -> !r.isConfirmed());
        if (existingDraft.isPresent()) {
            return updateDraftHandoverReport(contractId, existingDraft.get().getId(), request);
        }

        // 3. Kiểm tra nếu đã có biên bản cùng loại xác nhận
        if (handoverReportRepository.existsByRoomTenancy_IdAndTypeAndConfirmedTrue(currentTenancy.getId(), type)) {
            throw new ConflictException(RentalContractMessages.HANDOVER_ALREADY_CONFIRMED);
        }

        boolean isConfirming = Boolean.TRUE.equals(request.getConfirmed());
        Instant occurredAt = request.getOccurredAt() != null ? request.getOccurredAt() : Instant.now();

        HandoverReport confirmedMoveIn = (type == HandoverType.MOVE_OUT)
                ? handoverReportRepository.findFirstByRoomTenancy_IdAndTypeAndConfirmedTrueOrderByRecordedAtDesc(currentTenancy.getId(), HandoverType.MOVE_IN).orElse(null)
                : null;

        // 4. Validate các điều kiện
        List<AssetPlacement> roomPlacements = assetPlacementRepository.effectiveForRoom(
                currentTenancy.getRoom().getId(), hostId, occurredAt);

        validateHandoverDetails(request, isConfirming, roomPlacements, type, currentTenancy, confirmedMoveIn);

        // 5. Tạo HandoverReport
        HandoverReport report = HandoverReport.builder()
                .roomTenancy(currentTenancy)
                .type(type)
                .occurredAt(occurredAt)
                .roomCondition(request.getRoomCondition())
                .confirmed(isConfirming)
                .recordedAt(Instant.now())
                .createdBy(account)
                .build();

        // 6. Gán snapshot tài sản
        if (request.getAssetItems() != null) {
            for (AssetConditionInput input : request.getAssetItems()) {
                Asset asset = assetRepository.findByIdAndHostId(input.getAssetId(), hostId)
                        .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy tài sản: " + input.getAssetId()));

                HandoverAssetCondition condition = HandoverAssetCondition.builder()
                        .asset(asset)
                        .condition(input.getCondition())
                        .note(input.getNote())
                        .build();
                report.addAssetCondition(condition);

                if (isConfirming) {
                    AssetPlacement placement = roomPlacements.stream()
                            .filter(p -> p.getAsset().getId().equals(asset.getId()))
                            .findFirst()
                            .orElse(null);
                    AssetConditionRecord record = asset.recordCondition(input.getCondition(), input.getNote(), account, occurredAt, placement);
                    assetRepository.save(asset);
                    if (assetConditionRecordRepository != null) {
                        assetConditionRecordRepository.save(record);
                    }
                }
            }
        }

        // 7. Gán snapshot chỉ số công tơ dịch vụ
        if (request.getMeterItems() != null) {
            for (MeterSnapshotInput input : request.getMeterItems()) {
                CatalogService service = catalogServiceRepository.findByIdAndHostId(input.getServiceId(), hostId)
                        .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy dịch vụ đo đếm: " + input.getServiceId()));

                HandoverMeterSnapshot snapshot = HandoverMeterSnapshot.builder()
                        .service(service)
                        .indexValue(input.getIndexValue())
                        .recordedAt(occurredAt)
                        .build();
                report.addMeterSnapshot(snapshot);

                if (isConfirming) {
                    if (service.getSystemCode() == CatalogSystemCode.ELECTRICITY ||
                            (service.getName() != null && service.getName().toLowerCase().contains("điện"))) {
                        if (type == HandoverType.MOVE_OUT) {
                            currentTenancy.setEndElectricityIndex(input.getIndexValue());
                        } else {
                            currentTenancy.setStartElectricityIndex(input.getIndexValue());
                        }
                    } else if (service.getSystemCode() == CatalogSystemCode.WATER ||
                            (service.getName() != null && service.getName().toLowerCase().contains("nước"))) {
                        if (type == HandoverType.MOVE_OUT) {
                            currentTenancy.setEndWaterIndex(input.getIndexValue());
                        } else {
                            currentTenancy.setStartWaterIndex(input.getIndexValue());
                        }
                    }
                }
            }
        }

        if (isConfirming) {
            roomTenancyRepository.save(currentTenancy);
        }

        HandoverReport saved = handoverReportRepository.save(report);
        return toReportResponse(saved, confirmedMoveIn);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public HandoverReportResponse updateDraftHandoverReport(UUID contractId, UUID reportId, CreateHandoverReportRequest request) {
        UUID hostId = getCurrentHostId();
        Account account = getCurrentAccount();

        RentalContract contract = rentalContractRepository.findByIdAndHost_IdForUpdate(contractId, hostId)
                .orElseThrow(() -> new ResourceNotFoundException(RentalContractMessages.CONTRACT_NOT_FOUND));

        if (contract.getStatus() != RentalStatus.ACTIVE) {
            throw new ConflictException(RentalContractMessages.CONTRACT_CANNOT_EDIT);
        }

        HandoverReport report = handoverReportRepository.findById(reportId)
                .orElseThrow(() -> new ResourceNotFoundException(RentalContractMessages.HANDOVER_NOT_FOUND));

        if (!report.getRoomTenancy().getRentalContract().getId().equals(contractId)) {
            throw new ResourceNotFoundException(RentalContractMessages.HANDOVER_NOT_FOUND);
        }

        if (report.isConfirmed()) {
            throw new ConflictException(RentalContractMessages.HANDOVER_LOCKED_CANNOT_EDIT);
        }

        RoomTenancy tenancy = report.getRoomTenancy();
        boolean isConfirming = Boolean.TRUE.equals(request.getConfirmed());
        Instant occurredAt = request.getOccurredAt() != null ? request.getOccurredAt() : report.getOccurredAt();

        if (isConfirming &&
                handoverReportRepository.existsByRoomTenancy_IdAndTypeAndConfirmedTrue(tenancy.getId(), report.getType())) {
            throw new ConflictException(RentalContractMessages.HANDOVER_ALREADY_CONFIRMED);
        }

        HandoverReport confirmedMoveIn = (report.getType() == HandoverType.MOVE_OUT)
                ? handoverReportRepository.findFirstByRoomTenancy_IdAndTypeAndConfirmedTrueOrderByRecordedAtDesc(tenancy.getId(), HandoverType.MOVE_IN).orElse(null)
                : null;

        List<AssetPlacement> roomPlacements = assetPlacementRepository.effectiveForRoom(
                tenancy.getRoom().getId(), hostId, occurredAt);

        validateHandoverDetails(request, isConfirming, roomPlacements, report.getType(), tenancy, confirmedMoveIn);

        report.setOccurredAt(occurredAt);
        report.setRoomCondition(request.getRoomCondition());

        // Đồng bộ danh sách tài sản (update in-place để tránh duplicate key constraint uk_handover_report_asset)
        Set<UUID> inputAssetIds = new HashSet<>();
        if (request.getAssetItems() != null) {
            for (AssetConditionInput input : request.getAssetItems()) {
                inputAssetIds.add(input.getAssetId());
                Asset asset = assetRepository.findByIdAndHostId(input.getAssetId(), hostId)
                        .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy tài sản: " + input.getAssetId()));

                HandoverAssetCondition existing = (report.getAssetConditions() != null)
                        ? report.getAssetConditions().stream()
                                .filter(c -> c.getAsset() != null && c.getAsset().getId().equals(input.getAssetId()))
                                .findFirst()
                                .orElse(null)
                        : null;

                if (existing != null) {
                    existing.setCondition(input.getCondition());
                    existing.setNote(input.getNote());
                } else {
                    HandoverAssetCondition condition = HandoverAssetCondition.builder()
                            .asset(asset)
                            .condition(input.getCondition())
                            .note(input.getNote())
                            .build();
                    report.addAssetCondition(condition);
                }

                if (isConfirming) {
                    AssetPlacement placement = roomPlacements.stream()
                            .filter(p -> p.getAsset().getId().equals(asset.getId()))
                            .findFirst()
                            .orElse(null);
                    AssetConditionRecord record = asset.recordCondition(input.getCondition(), input.getNote(), account, occurredAt, placement);
                    assetRepository.save(asset);
                    if (assetConditionRecordRepository != null) {
                        assetConditionRecordRepository.save(record);
                    }
                }
            }
        }
        if (report.getAssetConditions() != null) {
            report.getAssetConditions().removeIf(c -> c.getAsset() == null || !inputAssetIds.contains(c.getAsset().getId()));
        }

        // Đồng bộ danh sách chỉ số dịch vụ đo đếm (update in-place để tránh duplicate key constraint uk_handover_report_service)
        Set<UUID> inputServiceIds = new HashSet<>();
        if (request.getMeterItems() != null) {
            for (MeterSnapshotInput input : request.getMeterItems()) {
                inputServiceIds.add(input.getServiceId());
                CatalogService service = catalogServiceRepository.findByIdAndHostId(input.getServiceId(), hostId)
                        .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy dịch vụ: " + input.getServiceId()));

                HandoverMeterSnapshot existing = (report.getMeterSnapshots() != null)
                        ? report.getMeterSnapshots().stream()
                                .filter(s -> s.getService() != null && s.getService().getId().equals(input.getServiceId()))
                                .findFirst()
                                .orElse(null)
                        : null;

                if (existing != null) {
                    existing.setIndexValue(input.getIndexValue());
                    existing.setRecordedAt(occurredAt);
                } else {
                    HandoverMeterSnapshot snapshot = HandoverMeterSnapshot.builder()
                            .service(service)
                            .indexValue(input.getIndexValue())
                            .recordedAt(occurredAt)
                            .build();
                    report.addMeterSnapshot(snapshot);
                }

                if (isConfirming) {
                    if (service.getSystemCode() == CatalogSystemCode.ELECTRICITY ||
                            (service.getName() != null && service.getName().toLowerCase().contains("điện"))) {
                        if (report.getType() == HandoverType.MOVE_OUT) {
                            tenancy.setEndElectricityIndex(input.getIndexValue());
                        } else {
                            tenancy.setStartElectricityIndex(input.getIndexValue());
                        }
                    } else if (service.getSystemCode() == CatalogSystemCode.WATER ||
                            (service.getName() != null && service.getName().toLowerCase().contains("nước"))) {
                        if (report.getType() == HandoverType.MOVE_OUT) {
                            tenancy.setEndWaterIndex(input.getIndexValue());
                        } else {
                            tenancy.setStartWaterIndex(input.getIndexValue());
                        }
                    }
                }
            }
        }
        if (report.getMeterSnapshots() != null) {
            report.getMeterSnapshots().removeIf(s -> s.getService() == null || !inputServiceIds.contains(s.getService().getId()));
        }

        if (isConfirming) {
            report.confirm();
            roomTenancyRepository.save(tenancy);
        }

        HandoverReport saved = handoverReportRepository.save(report);
        return toReportResponse(saved, confirmedMoveIn);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public HandoverReportResponse confirmHandoverReport(UUID contractId, UUID reportId) {
        UUID hostId = getCurrentHostId();
        Account account = getCurrentAccount();

        RentalContract contract = rentalContractRepository.findByIdAndHost_IdForUpdate(contractId, hostId)
                .orElseThrow(() -> new ResourceNotFoundException(RentalContractMessages.CONTRACT_NOT_FOUND));

        if (contract.getStatus() != RentalStatus.ACTIVE) {
            throw new ConflictException(RentalContractMessages.CONTRACT_CANNOT_EDIT);
        }

        HandoverReport report = handoverReportRepository.findById(reportId)
                .orElseThrow(() -> new ResourceNotFoundException(RentalContractMessages.HANDOVER_NOT_FOUND));

        if (!report.getRoomTenancy().getRentalContract().getId().equals(contractId)) {
            throw new ResourceNotFoundException(RentalContractMessages.HANDOVER_NOT_FOUND);
        }

        if (report.isConfirmed()) {
            throw new ConflictException(RentalContractMessages.HANDOVER_LOCKED_CANNOT_EDIT);
        }

        RoomTenancy tenancy = report.getRoomTenancy();
        if (handoverReportRepository.existsByRoomTenancy_IdAndTypeAndConfirmedTrue(tenancy.getId(), report.getType())) {
            throw new ConflictException(RentalContractMessages.HANDOVER_ALREADY_CONFIRMED);
        }

        HandoverReport confirmedMoveIn = (report.getType() == HandoverType.MOVE_OUT)
                ? handoverReportRepository.findFirstByRoomTenancy_IdAndTypeAndConfirmedTrueOrderByRecordedAtDesc(tenancy.getId(), HandoverType.MOVE_IN).orElse(null)
                : null;

        List<AssetPlacement> roomPlacements = assetPlacementRepository.effectiveForRoom(
                tenancy.getRoom().getId(), hostId, report.getOccurredAt());

        if (report.getRoomCondition() == null || report.getRoomCondition().trim().isEmpty()) {
            throw new BadRequestException(RentalContractMessages.HANDOVER_ROOM_CONDITION_REQUIRED);
        }

        if (roomPlacements != null && !roomPlacements.isEmpty()) {
            Set<UUID> reportAssetIds = report.getAssetConditions() != null
                    ? report.getAssetConditions().stream().map(c -> c.getAsset().getId()).collect(Collectors.toSet())
                    : Collections.emptySet();

            for (AssetPlacement p : roomPlacements) {
                if (!reportAssetIds.contains(p.getAsset().getId())) {
                    throw new BadRequestException(RentalContractMessages.HANDOVER_ASSETS_INCOMPLETE);
                }
            }
        }

        if (report.getMeterSnapshots() != null) {
            for (HandoverMeterSnapshot ms : report.getMeterSnapshots()) {
                if (ms.getIndexValue() == null || ms.getIndexValue().compareTo(BigDecimal.ZERO) < 0) {
                    throw new BadRequestException(RentalContractMessages.HANDOVER_METER_INDEX_INVALID);
                }
                if (report.getType() == HandoverType.MOVE_OUT) {
                    BigDecimal initial = findInitialMeterIndex(ms.getService().getId(), confirmedMoveIn, tenancy);
                    if (initial != null && ms.getIndexValue().compareTo(initial) < 0) {
                        throw new BadRequestException(RentalContractMessages.HANDOVER_FINAL_METER_LESS_THAN_INITIAL);
                    }
                }
            }
        }

        report.confirm();

        if (report.getAssetConditions() != null) {
            for (HandoverAssetCondition ac : report.getAssetConditions()) {
                Asset asset = ac.getAsset();
                AssetPlacement placement = roomPlacements != null
                        ? roomPlacements.stream().filter(p -> p.getAsset().getId().equals(asset.getId())).findFirst().orElse(null)
                        : null;
                AssetConditionRecord record = asset.recordCondition(ac.getCondition(), ac.getNote(), account, report.getOccurredAt(), placement);
                assetRepository.save(asset);
                if (assetConditionRecordRepository != null) {
                    assetConditionRecordRepository.save(record);
                }
            }
        }

        if (report.getMeterSnapshots() != null) {
            for (HandoverMeterSnapshot ms : report.getMeterSnapshots()) {
                CatalogService service = ms.getService();
                if (service.getSystemCode() == CatalogSystemCode.ELECTRICITY ||
                        (service.getName() != null && service.getName().toLowerCase().contains("điện"))) {
                    if (report.getType() == HandoverType.MOVE_OUT) {
                        tenancy.setEndElectricityIndex(ms.getIndexValue());
                    } else {
                        tenancy.setStartElectricityIndex(ms.getIndexValue());
                    }
                } else if (service.getSystemCode() == CatalogSystemCode.WATER ||
                        (service.getName() != null && service.getName().toLowerCase().contains("nước"))) {
                    if (report.getType() == HandoverType.MOVE_OUT) {
                        tenancy.setEndWaterIndex(ms.getIndexValue());
                    } else {
                        tenancy.setStartWaterIndex(ms.getIndexValue());
                    }
                }
            }
        }

        roomTenancyRepository.save(tenancy);
        HandoverReport saved = handoverReportRepository.save(report);
        return toReportResponse(saved, confirmedMoveIn);
    }

    @Override
    @Transactional(readOnly = true)
    public List<HandoverReportResponse> getHandoverReports(UUID contractId) {
        var identity = getCurrentSessionIdentity();
        UUID hostId = identity.principal().hostId();
        UUID customerId = identity.principal().customerId();

        RentalContract contract;
        if (hostId != null) {
            contract = rentalContractRepository.findByIdAndHost_Id(contractId, hostId)
                    .orElseThrow(() -> new ResourceNotFoundException(RentalContractMessages.CONTRACT_NOT_FOUND));
        } else if (customerId != null) {
            contract = rentalContractRepository.findByIdAndCustomer_Id(contractId, customerId)
                    .orElseThrow(() -> new ResourceNotFoundException(RentalContractMessages.CONTRACT_NOT_FOUND));
        } else {
            throw new AuthFailure(HttpStatus.FORBIDDEN, RentalContractMessages.FORBIDDEN);
        }

        return handoverReportRepository.findAllByRentalContractIdOrderByRecordedAtDesc(contractId)
                .stream()
                .map(r -> {
                    HandoverReport confirmedMoveIn = (r.getType() == HandoverType.MOVE_OUT && r.getRoomTenancy() != null)
                            ? handoverReportRepository.findFirstByRoomTenancy_IdAndTypeAndConfirmedTrueOrderByRecordedAtDesc(r.getRoomTenancy().getId(), HandoverType.MOVE_IN).orElse(null)
                            : null;
                    return toReportResponse(r, confirmedMoveIn);
                })
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public HandoverReportResponse getHandoverReportDetail(UUID contractId, UUID reportId) {
        var identity = getCurrentSessionIdentity();
        UUID hostId = identity.principal().hostId();
        UUID customerId = identity.principal().customerId();

        RentalContract contract;
        if (hostId != null) {
            contract = rentalContractRepository.findByIdAndHost_Id(contractId, hostId)
                    .orElseThrow(() -> new ResourceNotFoundException(RentalContractMessages.CONTRACT_NOT_FOUND));
        } else if (customerId != null) {
            contract = rentalContractRepository.findByIdAndCustomer_Id(contractId, customerId)
                    .orElseThrow(() -> new ResourceNotFoundException(RentalContractMessages.CONTRACT_NOT_FOUND));
        } else {
            throw new AuthFailure(HttpStatus.FORBIDDEN, RentalContractMessages.FORBIDDEN);
        }

        HandoverReport report = handoverReportRepository.findById(reportId)
                .orElseThrow(() -> new ResourceNotFoundException(RentalContractMessages.HANDOVER_NOT_FOUND));

        if (report.getRoomTenancy() == null || report.getRoomTenancy().getRentalContract() == null
                || !report.getRoomTenancy().getRentalContract().getId().equals(contractId)) {
            throw new ResourceNotFoundException(RentalContractMessages.HANDOVER_NOT_FOUND);
        }

        HandoverReport confirmedMoveIn = (report.getType() == HandoverType.MOVE_OUT && report.getRoomTenancy() != null)
                ? handoverReportRepository.findFirstByRoomTenancy_IdAndTypeAndConfirmedTrueOrderByRecordedAtDesc(report.getRoomTenancy().getId(), HandoverType.MOVE_IN).orElse(null)
                : null;

        return toReportResponse(report, confirmedMoveIn);
    }

    private void validateHandoverDetails(CreateHandoverReportRequest request, boolean isConfirming,
                                         List<AssetPlacement> roomPlacements, HandoverType type,
                                         RoomTenancy tenancy, HandoverReport confirmedMoveIn) {
        Instant occurredAt = request.getOccurredAt();
        if (occurredAt != null) {
            if (occurredAt.isAfter(Instant.now().plus(Duration.ofMinutes(15)))) {
                throw new BadRequestException(RentalContractMessages.HANDOVER_OCCURRED_AT_INVALID);
            }
            if (type == HandoverType.MOVE_OUT) {
                if (confirmedMoveIn != null) {
                    if (occurredAt.isBefore(confirmedMoveIn.getOccurredAt())) {
                        throw new BadRequestException(RentalContractMessages.HANDOVER_OCCURRED_AT_INVALID);
                    }
                } else if (tenancy != null && tenancy.getFromDate() != null) {
                    Instant startOfDay = tenancy.getFromDate().atStartOfDay(ZoneId.of("Asia/Ho_Chi_Minh")).toInstant();
                    // Nếu ngày bắt đầu thuê nằm trong tương lai so với hiện tại (ví dụ hợp đồng đặt trước nhưng trả phòng/thanh lý sớm),
                    // mốc tối thiểu được tính từ thời điểm tạo lượt ở/hợp đồng thay vì chặn hoàn toàn.
                    Instant minAllowed = startOfDay.isAfter(Instant.now())
                            ? (tenancy.getCreatedAt() != null ? tenancy.getCreatedAt() : Instant.EPOCH)
                            : startOfDay;
                    if (occurredAt.isBefore(minAllowed)) {
                        throw new BadRequestException(RentalContractMessages.HANDOVER_OCCURRED_AT_INVALID);
                    }
                }
            }
        }

        if (request.getAssetItems() != null) {
            Set<UUID> seenAssets = new HashSet<>();
            for (AssetConditionInput input : request.getAssetItems()) {
                if (!seenAssets.add(input.getAssetId())) {
                    throw new BadRequestException("Tài sản trong biên bản không được trùng lặp");
                }
            }
        }

        if (request.getMeterItems() != null) {
            Set<UUID> seenServices = new HashSet<>();
            for (MeterSnapshotInput meter : request.getMeterItems()) {
                if (!seenServices.add(meter.getServiceId())) {
                    throw new BadRequestException("Dịch vụ đo đếm trong biên bản không được trùng lặp");
                }
                if (meter.getIndexValue() == null || meter.getIndexValue().compareTo(BigDecimal.ZERO) < 0) {
                    throw new BadRequestException(RentalContractMessages.HANDOVER_METER_INDEX_INVALID);
                }
                if (type == HandoverType.MOVE_OUT) {
                    BigDecimal initialIndex = findInitialMeterIndex(meter.getServiceId(), confirmedMoveIn, tenancy);
                    if (initialIndex != null && meter.getIndexValue().compareTo(initialIndex) < 0) {
                        throw new BadRequestException(RentalContractMessages.HANDOVER_FINAL_METER_LESS_THAN_INITIAL);
                    }
                }
            }
        }

        if (isConfirming) {
            if (request.getRoomCondition() == null || request.getRoomCondition().trim().isEmpty()) {
                throw new BadRequestException(RentalContractMessages.HANDOVER_ROOM_CONDITION_REQUIRED);
            }

            if (roomPlacements != null && !roomPlacements.isEmpty()) {
                Set<UUID> inputAssetIds = request.getAssetItems() != null
                        ? request.getAssetItems().stream().map(AssetConditionInput::getAssetId).collect(Collectors.toSet())
                        : Collections.emptySet();

                for (AssetPlacement p : roomPlacements) {
                    if (!inputAssetIds.contains(p.getAsset().getId())) {
                        throw new BadRequestException(RentalContractMessages.HANDOVER_ASSETS_INCOMPLETE);
                    }
                }
            }
        }
    }

    private BigDecimal findInitialMeterIndex(UUID serviceId, HandoverReport confirmedMoveIn, RoomTenancy tenancy) {
        if (serviceId == null) return null;
        if (confirmedMoveIn != null && confirmedMoveIn.getMeterSnapshots() != null) {
            for (HandoverMeterSnapshot ms : confirmedMoveIn.getMeterSnapshots()) {
                if (ms.getService() != null && ms.getService().getId().equals(serviceId)) {
                    return ms.getIndexValue();
                }
            }
        }
        if (tenancy != null) {
            CatalogService service = catalogServiceRepository.findById(serviceId).orElse(null);
            if (service != null) {
                if (service.getSystemCode() == CatalogSystemCode.ELECTRICITY ||
                        (service.getName() != null && service.getName().toLowerCase().contains("điện"))) {
                    return tenancy.getStartElectricityIndex();
                } else if (service.getSystemCode() == CatalogSystemCode.WATER ||
                        (service.getName() != null && service.getName().toLowerCase().contains("nước"))) {
                    return tenancy.getStartWaterIndex();
                }
            }
        }
        return null;
    }

    private HandoverReportResponse toReportResponse(HandoverReport report, HandoverReport confirmedMoveIn) {
        if (report == null) return null;
        HandoverReportResponse res = HandoverReportResponse.fromEntity(report);
        if (res == null) return null;

        if (report.getType() == HandoverType.MOVE_OUT) {
            // Danh sách tài sản hư hỏng / suy giảm phẩm cấp
            List<String> damagedSummaries = new ArrayList<>();
            if (report.getAssetConditions() != null) {
                for (HandoverAssetCondition ac : report.getAssetConditions()) {
                    if (ac.getCondition() != null && ac.getCondition() != AssetState.GOOD) {
                        String name = ac.getAsset() != null ? ac.getAsset().getName() : "Tài sản";
                        String note = ac.getNote() != null && !ac.getNote().isBlank() ? " (" + ac.getNote() + ")" : "";
                        damagedSummaries.add(name + ": " + ac.getCondition().name() + note);
                    }
                }
            }
            if (!damagedSummaries.isEmpty()) {
                res.setDamagedAssetsSummary(String.join(", ", damagedSummaries));
            }

            // Đối soát tiêu thụ công tơ dịch vụ
            List<MeterConsumptionResponse> consumptions = new ArrayList<>();
            if (report.getMeterSnapshots() != null) {
                for (HandoverMeterSnapshot ms : report.getMeterSnapshots()) {
                    CatalogService s = ms.getService();
                    BigDecimal initial = findInitialMeterIndex(s != null ? s.getId() : null, confirmedMoveIn, report.getRoomTenancy());
                    BigDecimal consumption = (initial != null && ms.getIndexValue() != null)
                            ? ms.getIndexValue().subtract(initial)
                            : null;

                    consumptions.add(MeterConsumptionResponse.builder()
                            .serviceId(s != null ? s.getId() : null)
                            .serviceName(s != null ? s.getName() : null)
                            .unit(s != null ? s.getUnit() : null)
                            .systemCode(s != null ? s.getSystemCode() : null)
                            .initialIndex(initial)
                            .finalIndex(ms.getIndexValue())
                            .consumption(consumption)
                            .build());
                }
            }
            res.setMeterConsumptions(consumptions);
        }

        return res;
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

    private Account getCurrentAccount() {
        UUID accountId = getCurrentSessionIdentity().principal().accountId();
        return accountRepository.findById(accountId)
                .orElseThrow(() -> new AuthFailure(HttpStatus.UNAUTHORIZED, RentalContractMessages.SESSION_INVALID));
    }
}
