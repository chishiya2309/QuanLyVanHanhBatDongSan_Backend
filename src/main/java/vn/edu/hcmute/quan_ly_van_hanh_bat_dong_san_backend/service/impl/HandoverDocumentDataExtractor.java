package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AssetState;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.DocumentMessages;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.ResourceNotFoundException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.HandoverReportRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.DocumentDataExtractor;

import java.math.BigDecimal;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.*;

@Slf4j
@Component
@RequiredArgsConstructor
public class HandoverDocumentDataExtractor implements DocumentDataExtractor {

    private final HandoverReportRepository handoverReportRepository;

    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter DATETIME_FMT = DateTimeFormatter.ofPattern("HH:mm dd/MM/yyyy");
    private static final DecimalFormat NUMBER_FMT;

    static {
        DecimalFormatSymbols symbols = new DecimalFormatSymbols(Locale.GERMAN);
        NUMBER_FMT = new DecimalFormat("#,##0.##", symbols);
    }

    @Override
    public boolean supports(TemplateType type) {
        return type == TemplateType.HANDOVER;
    }

    @Override
    @Transactional(readOnly = true)
    public DocumentData extract(UUID sourceId, UUID hostId) {
        HandoverReport report = handoverReportRepository.findByIdAndHostId(sourceId, hostId)
                .orElseThrow(() -> new ResourceNotFoundException(DocumentMessages.DOCUMENT_SOURCE_NOT_FOUND));

        Map<String, String> values = new LinkedHashMap<>();
        Map<String, List<Map<String, String>>> tables = new LinkedHashMap<>();

        RoomTenancy tenancy = report.getRoomTenancy();
        RentalContract contract = tenancy != null ? tenancy.getRentalContract() : null;
        Room room = tenancy != null ? tenancy.getRoom() : null;
        Host host = contract != null ? contract.getHost() : null;
        Customer customer = contract != null ? contract.getCustomer() : null;
        var partySnapshot = contract != null ? contract.getPartySnapshot() : null;

        // 1. Report Title & Type
        boolean isMoveIn = report.getType() == HandoverType.MOVE_IN;
        values.put("loai_bien_ban", isMoveIn ? "BIÊN BẢN BÀN GIAO NHẬN PHÒNG" : "BIÊN BẢN BÀN GIAO TRẢ PHÒNG");

        // 2. Dates
        Instant occurredAt = report.getOccurredAt() != null ? report.getOccurredAt() : report.getRecordedAt();
        if (occurredAt != null) {
            values.put("thoi_diem_ban_giao", DATETIME_FMT.format(occurredAt.atZone(ZoneId.systemDefault())));
            values.put("ngay_ban_giao_dinh_dang", DATE_FMT.format(occurredAt.atZone(ZoneId.systemDefault())));
        } else {
            values.put("thoi_diem_ban_giao", "---");
            values.put("ngay_ban_giao_dinh_dang", "---");
        }

        values.put("hien_trang_chung_phong", defaultStr(report.getRoomCondition()));
        values.put("nguoi_lap_bien_ban", report.getCreatedBy() != null ? defaultStr(report.getCreatedBy().getLoginName()) : "---");

        // 3. Contract Info
        values.put("so_hop_dong", contract != null ? defaultStr(contract.getContractNumber()) : "---");

        // 4. Host Info
        values.put("chu_nha_ten", host != null ? defaultStr(host.getBusinessName()) : "---");
        values.put("chu_nha_sdt", host != null ? defaultStr(host.getBusinessPhone()) : "---");

        // 5. Customer Info
        String custName = partySnapshot != null && partySnapshot.customerName() != null ? partySnapshot.customerName() : (customer != null ? customer.getFullName() : null);
        String custPhone = partySnapshot != null && partySnapshot.phone() != null ? partySnapshot.phone() : (customer != null ? customer.getPhone() : null);
        String custCccd = partySnapshot != null && partySnapshot.identityNo() != null ? partySnapshot.identityNo() : (customer != null ? customer.getIdentityNo() : null);
        values.put("khach_thue_ten", defaultStr(custName));
        values.put("khach_thue_sdt", defaultStr(custPhone));
        values.put("khach_thue_cccd", defaultStr(custCccd));

        // 6. Room Info
        if (room != null) {
            values.put("ma_phong", defaultStr(room.getCode()));
            values.put("ten_phong", defaultStr(room.getName()));
            Floor floor = room.getFloor();
            if (floor != null && floor.getBuilding() != null) {
                values.put("ten_toa_nha", defaultStr(floor.getBuilding().getName()));
                values.put("dia_chi_toa_nha", defaultStr(floor.getBuilding().getAddress()));
            } else {
                values.put("ten_toa_nha", "---");
                values.put("dia_chi_toa_nha", "---");
            }
        } else {
            values.put("ma_phong", "---");
            values.put("ten_phong", "---");
            values.put("ten_toa_nha", "---");
            values.put("dia_chi_toa_nha", "---");
        }

        // 7. For MOVE_OUT: lookup confirmed MOVE_IN report to compare
        Optional<HandoverReport> moveInOpt = Optional.empty();
        if (!isMoveIn && tenancy != null) {
            moveInOpt = handoverReportRepository
                    .findFirstByRoomTenancy_IdAndTypeAndConfirmedTrueOrderByRecordedAtDesc(tenancy.getId(), HandoverType.MOVE_IN);
        }

        Map<UUID, HandoverAssetCondition> moveInAssetMap = new HashMap<>();
        Map<UUID, HandoverMeterSnapshot> moveInMeterMap = new HashMap<>();
        if (moveInOpt.isPresent()) {
            HandoverReport moveIn = moveInOpt.get();
            if (moveIn.getAssetConditions() != null) {
                for (HandoverAssetCondition cond : moveIn.getAssetConditions()) {
                    if (cond.getAsset() != null) {
                        moveInAssetMap.put(cond.getAsset().getId(), cond);
                    }
                }
            }
            if (moveIn.getMeterSnapshots() != null) {
                for (HandoverMeterSnapshot snap : moveIn.getMeterSnapshots()) {
                    if (snap.getService() != null) {
                        moveInMeterMap.put(snap.getService().getId(), snap);
                    }
                }
            }
        }

        // 8. Asset Table (`asset_items`)
        List<Map<String, String>> assetItems = new ArrayList<>();
        List<String> damagedAssets = new ArrayList<>();
        if (report.getAssetConditions() != null) {
            int idx = 1;
            for (HandoverAssetCondition cond : report.getAssetConditions()) {
                Map<String, String> row = new LinkedHashMap<>();
                row.put("stt", String.valueOf(idx++));
                String assetName = cond.getAsset() != null ? cond.getAsset().getName() : "Tài sản";
                row.put("ten_tai_san", defaultStr(assetName));
                String currentCondStr = translateCondition(cond.getCondition());
                row.put("tinh_trang", currentCondStr);
                row.put("ghi_chu", defaultStr(cond.getNote()));

                if (!isMoveIn) {
                    HandoverAssetCondition initialCond = cond.getAsset() != null ? moveInAssetMap.get(cond.getAsset().getId()) : null;
                    String initCondStr = initialCond != null ? translateCondition(initialCond.getCondition()) : "---";
                    row.put("tinh_trang_nhan", initCondStr);
                    row.put("tinh_trang_tra", currentCondStr);

                    if (cond.getCondition() == AssetState.DAMAGED || cond.getCondition() == AssetState.RETIRED) {
                        damagedAssets.add(assetName + " (" + currentCondStr + ")");
                    }
                }

                assetItems.add(row);
            }
        }
        tables.put("asset_items", assetItems);

        // 9. Meter Table (`meter_items`)
        List<Map<String, String>> meterItems = new ArrayList<>();
        if (report.getMeterSnapshots() != null) {
            int idx = 1;
            for (HandoverMeterSnapshot snap : report.getMeterSnapshots()) {
                Map<String, String> row = new LinkedHashMap<>();
                row.put("stt", String.valueOf(idx++));
                String serviceName = snap.getService() != null ? snap.getService().getName() : "Dịch vụ";
                String unit = snap.getService() != null ? snap.getService().getUnit() : "";
                BigDecimal currentIndex = snap.getIndexValue() != null ? snap.getIndexValue() : BigDecimal.ZERO;

                row.put("ten_dich_vu", defaultStr(serviceName));
                row.put("don_vi", defaultStr(unit));
                row.put("chi_so_chot", NUMBER_FMT.format(currentIndex));

                if (!isMoveIn) {
                    HandoverMeterSnapshot initialSnap = snap.getService() != null ? moveInMeterMap.get(snap.getService().getId()) : null;
                    if (initialSnap != null && initialSnap.getIndexValue() != null) {
                        BigDecimal initIndex = initialSnap.getIndexValue();
                        BigDecimal consumption = currentIndex.subtract(initIndex);
                        row.put("chi_so_nhan", NUMBER_FMT.format(initIndex));
                        row.put("chi_so_tra", NUMBER_FMT.format(currentIndex));
                        row.put("tieu_thu", NUMBER_FMT.format(consumption.max(BigDecimal.ZERO)));
                    } else {
                        row.put("chi_so_nhan", "---");
                        row.put("chi_so_tra", NUMBER_FMT.format(currentIndex));
                        row.put("tieu_thu", "---");
                    }
                }

                meterItems.add(row);
            }
        }
        tables.put("meter_items", meterItems);

        // 10. Damage & compensation summary for MOVE_OUT
        if (!isMoveIn) {
            if (!damagedAssets.isEmpty()) {
                values.put("tom_tat_tai_san_hu_hai", String.join(", ", damagedAssets));
            } else {
                values.put("tom_tat_tai_san_hu_hai", "Không có hư hại phát sinh");
            }
            values.put("thoa_thuan_boi_thuong", defaultStr(report.getRoomCondition()));
        } else {
            values.put("tom_tat_tai_san_hu_hai", "---");
            values.put("thoa_thuan_boi_thuong", "---");
        }

        return DocumentData.builder()
                .type(TemplateType.HANDOVER)
                .values(values)
                .tables(tables)
                .build();
    }

    private String translateCondition(AssetState state) {
        if (state == null) return "---";
        return switch (state) {
            case GOOD -> "Tốt";
            case DAMAGED -> "Hư hỏng";
            case REPAIRING -> "Đang bảo trì/sửa chữa";
            case RETIRED -> "Thanh lý/Bỏ";
        };
    }

    private String defaultStr(String val) {
        return (val != null && !val.trim().isEmpty()) ? val.trim() : "---";
    }
}
