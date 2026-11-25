package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.BillingScheduleFilterRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.BillingScheduleResponses.BillingScheduleActionType;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.BillingScheduleResponses.BillingScheduleItemResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.BillingScheduleResponses.BillingScheduleOverviewResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.BillingScheduleResponses.BillingScheduleStatus;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.BillingScheduleResponses.BillingScheduleSummaryResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.BillingScheduleResponses.CycleSegmentResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.Host;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.RentalContract;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.RentalStatus;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.RoomTenancy;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.AccountRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.RentalContractRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.security.CatalogHostAccess;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.BillingScheduleService;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class BillingScheduleServiceImpl implements BillingScheduleService {

    private static final int UPCOMING_WINDOW_DAYS = 7;
    private static final String EMPTY_ACTIVE_CONTRACTS_MSG =
            "Chưa có hợp đồng thuê đang hoạt động để theo dõi lịch lập hóa đơn";
    private static final String NO_DUE_CONTRACTS_MSG =
            "Hiện không có hợp đồng nào đến kỳ cần lập hóa đơn";
    private static final String INVALID_CONTRACT_DATA_MSG =
            "Dữ liệu hợp đồng chưa hoàn chỉnh, vui lòng kiểm tra lại cấu hình chu kỳ thanh toán";

    private final RentalContractRepository rentalContractRepository;
    private final AccountRepository accountRepository;

    @Override
    @Transactional(readOnly = true)
    public BillingScheduleOverviewResponse getBillingSchedules(BillingScheduleFilterRequest filter) {
        Host host = CatalogHostAccess.requireHost(accountRepository);
        List<RentalContract> activeContracts = rentalContractRepository
                .findActiveContractsForBillingSchedule(host.getId(), RentalStatus.ACTIVE);

        if (activeContracts.isEmpty()) {
            return new BillingScheduleOverviewResponse(
                    new BillingScheduleSummaryResponse(0, 0, 0, 0, 0, 0),
                    Collections.emptyList(),
                    EMPTY_ACTIVE_CONTRACTS_MSG
            );
        }

        LocalDate today = LocalDate.now();
        List<BillingScheduleItemResponse> allItems = new ArrayList<>(activeContracts.size());
        for (RentalContract contract : activeContracts) {
            allItems.add(calculateScheduleItem(contract, null, null, today));
        }

        List<BillingScheduleItemResponse> filteredItems = applyFilters(allItems, filter);
        BillingScheduleSummaryResponse summary = buildSummary(filteredItems);

        boolean hasDueOrOverdue = filteredItems.stream()
                .anyMatch(item -> item.status() == BillingScheduleStatus.DEN_KY
                        || item.status() == BillingScheduleStatus.QUA_HAN);
        String emptyStateMessage = (!filteredItems.isEmpty() && !hasDueOrOverdue) ? NO_DUE_CONTRACTS_MSG : null;

        return new BillingScheduleOverviewResponse(summary, filteredItems, emptyStateMessage);
    }

    /**
     * Tính toán lịch lập hóa đơn cho một hợp đồng thuê.
     * Tách biệt thành phương thức thuần (pure logic) để dễ dàng unit test các trường hợp biên.
     */
    public BillingScheduleItemResponse calculateScheduleItem(
            RentalContract contract,
            LocalDate lastBilledCycleEnd,
            ExistingInvoiceInfo existingInvoice,
            LocalDate today
    ) {
        RoomTenancy currentTenancy = contract.getCurrentTenancy();
        UUID roomId = currentTenancy != null && currentTenancy.getRoom() != null
                ? currentTenancy.getRoom().getId() : null;
        String roomName = currentTenancy != null && currentTenancy.getRoom() != null
                ? currentTenancy.getRoom().getName() : null;
        UUID propertyId = currentTenancy != null && currentTenancy.getRoom() != null
                && currentTenancy.getRoom().getFloor() != null
                && currentTenancy.getRoom().getFloor().getBuilding() != null
                ? currentTenancy.getRoom().getFloor().getBuilding().getId() : null;
        String propertyName = currentTenancy != null && currentTenancy.getRoom() != null
                && currentTenancy.getRoom().getFloor() != null
                && currentTenancy.getRoom().getFloor().getBuilding() != null
                ? currentTenancy.getRoom().getFloor().getBuilding().getName() : null;
        String tenantName = contract.getCustomer() != null ? contract.getCustomer().getFullName() : null;

        LocalDate startDate = contract.getStartDate();
        LocalDate endDate = contract.getEndDate();
        Integer cycleMonths = contract.getCycleMonths();
        Integer anchorDay = contract.getBillingAnchor();

        // Ngoại lệ E4a: Dữ liệu ngày bắt đầu hoặc chu kỳ hợp đồng không hợp lệ
        if (startDate == null || cycleMonths == null || cycleMonths <= 0
                || (endDate != null && endDate.isBefore(startDate))) {
            return new BillingScheduleItemResponse(
                    contract.getId(), roomId, roomName, propertyId, propertyName, tenantName,
                    cycleMonths, anchorDay, null, null, null,
                    BillingScheduleStatus.CHUA_DEN_KY, 0L, BillingScheduleActionType.DISABLED,
                    null, false, Collections.emptyList(), false, INVALID_CONTRACT_DATA_MSG
            );
        }

        int effectiveAnchor = (anchorDay != null && anchorDay >= 1 && anchorDay <= 31)
                ? anchorDay : startDate.getDayOfMonth();

        LocalDate cycleStart;
        LocalDate cycleEnd;

        if (lastBilledCycleEnd == null) {
            cycleStart = startDate;
            cycleEnd = computeNextAnchorDate(cycleStart, cycleMonths, effectiveAnchor);
        } else {
            cycleStart = lastBilledCycleEnd;
            cycleEnd = computeNextAnchorDate(cycleStart, cycleMonths, effectiveAnchor);
        }

        if (endDate != null && cycleEnd.isAfter(endDate)) {
            cycleEnd = endDate;
        }

        LocalDate expectedClosingDate = cycleEnd;

        List<CycleSegmentResponse> segments = buildCycleSegments(contract.getTenancies(), cycleStart, cycleEnd);
        boolean hasRoomTransfer = segments.size() > 1;

        BillingScheduleStatus status;
        BillingScheduleActionType actionType;
        long overdueDays = 0L;
        UUID existingInvoiceId = existingInvoice != null ? existingInvoice.invoiceId() : null;

        if (existingInvoice != null && existingInvoice.issued()) {
            status = BillingScheduleStatus.DA_PHAT_HANH;
            actionType = BillingScheduleActionType.VIEW_INVOICE;
        } else if (existingInvoice != null) {
            status = BillingScheduleStatus.DA_CO_BAN_NHAP;
            actionType = BillingScheduleActionType.OPEN_DRAFT;
        } else if (today.isAfter(expectedClosingDate)) {
            status = BillingScheduleStatus.QUA_HAN;
            overdueDays = ChronoUnit.DAYS.between(expectedClosingDate, today);
            actionType = BillingScheduleActionType.CREATE_INVOICE;
        } else if (!today.isBefore(expectedClosingDate)) {
            status = BillingScheduleStatus.DEN_KY;
            actionType = BillingScheduleActionType.CREATE_INVOICE;
        } else if (!today.isBefore(expectedClosingDate.minusDays(UPCOMING_WINDOW_DAYS))
                && !startDate.isAfter(today)) {
            status = BillingScheduleStatus.SAP_DEN_KY;
            actionType = BillingScheduleActionType.CREATE_INVOICE;
        } else {
            status = BillingScheduleStatus.CHUA_DEN_KY;
            actionType = BillingScheduleActionType.CREATE_INVOICE;
        }

        return new BillingScheduleItemResponse(
                contract.getId(), roomId, roomName, propertyId, propertyName, tenantName,
                cycleMonths, effectiveAnchor, cycleStart, cycleEnd, expectedClosingDate,
                status, overdueDays, actionType, existingInvoiceId,
                hasRoomTransfer, segments, true, null
        );
    }

    /**
     * Tính ngày mốc chu kỳ kế tiếp, áp dụng quy tắc co về ngày cuối tháng (28/29/30)
     * khi anchorDay vượt quá số ngày của tháng đích mà không làm thay đổi anchorDay gốc.
     */
    static LocalDate computeNextAnchorDate(LocalDate fromDate, int cycleMonths, int anchorDay) {
        YearMonth targetMonth = YearMonth.from(fromDate).plusMonths(cycleMonths);
        int clampedDay = Math.min(anchorDay, targetMonth.lengthOfMonth());
        return targetMonth.atDay(clampedDay);
    }

    private List<CycleSegmentResponse> buildCycleSegments(
            List<RoomTenancy> tenancies, LocalDate cycleStart, LocalDate cycleEnd) {
        if (tenancies == null || tenancies.isEmpty()) {
            return Collections.emptyList();
        }
        List<CycleSegmentResponse> segments = new ArrayList<>();
        for (RoomTenancy tenancy : tenancies) {
            LocalDate tStart = tenancy.getFromDate();
            LocalDate tEnd = tenancy.getToDate() != null ? tenancy.getToDate() : cycleEnd;
            if (tStart == null || tEnd.isBefore(cycleStart) || tStart.isAfter(cycleEnd)) {
                continue;
            }
            LocalDate segStart = tStart.isAfter(cycleStart) ? tStart : cycleStart;
            LocalDate segEnd = tEnd.isBefore(cycleEnd) ? tEnd : cycleEnd;
            if (!segEnd.isBefore(segStart)) {
                long days = ChronoUnit.DAYS.between(segStart, segEnd) + 1;
                UUID rId = tenancy.getRoom() != null ? tenancy.getRoom().getId() : null;
                String rName = tenancy.getRoom() != null ? tenancy.getRoom().getName() : null;
                segments.add(new CycleSegmentResponse(rId, rName, segStart, segEnd, days));
            }
        }
        return segments;
    }

    private List<BillingScheduleItemResponse> applyFilters(
            List<BillingScheduleItemResponse> items, BillingScheduleFilterRequest filter) {
        if (filter == null) {
            return items;
        }
        return items.stream()
                .filter(item -> filter.propertyId() == null || filter.propertyId().equals(item.propertyId()))
                .filter(item -> filter.statuses() == null || filter.statuses().isEmpty()
                        || filter.statuses().contains(item.status()))
                .filter(item -> {
                    if (filter.month() == null && filter.year() == null) {
                        return true;
                    }
                    if (item.expectedClosingDate() == null) {
                        return false;
                    }
                    boolean matchMonth = filter.month() == null
                            || item.expectedClosingDate().getMonthValue() == filter.month();
                    boolean matchYear = filter.year() == null
                            || item.expectedClosingDate().getYear() == filter.year();
                    return matchMonth && matchYear;
                })
                .toList();
    }

    private BillingScheduleSummaryResponse buildSummary(List<BillingScheduleItemResponse> items) {
        long overdue = 0, due = 0, upcoming = 0, draft = 0, issued = 0;
        for (BillingScheduleItemResponse item : items) {
            switch (item.status()) {
                case QUA_HAN -> overdue++;
                case DEN_KY -> due++;
                case SAP_DEN_KY -> upcoming++;
                case DA_CO_BAN_NHAP -> draft++;
                case DA_PHAT_HANH -> issued++;
                case CHUA_DEN_KY -> { }
            }
        }
        return new BillingScheduleSummaryResponse(overdue, due, upcoming, draft, issued, items.size());
    }

    public record ExistingInvoiceInfo(UUID invoiceId, boolean issued) {
    }
}
