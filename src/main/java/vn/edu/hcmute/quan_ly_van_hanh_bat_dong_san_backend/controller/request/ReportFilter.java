package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request;

import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.BadRequestException;

import java.time.LocalDate;
import java.util.Set;
import java.util.UUID;

public record ReportFilter(UUID areaId, UUID buildingId, int page, int size, String sort,
                           LocalDate fromDate, LocalDate toDate) {
    public static final String INVALID_FILTER = "Bộ lọc không hợp lệ. Vui lòng kiểm tra và chọn lại.";

    public ReportFilter(UUID areaId, UUID buildingId, int page, int size, String sort) {
        this(areaId, buildingId, page, size, sort, null, null);
    }
    private static final Set<String> SORTS = Set.of(
            "defaultRent,asc", "defaultRent,desc", "daysVacant,asc", "daysVacant,desc");

    public ReportFilter {
        if (page < 0 || size < 1 || size > 100 || sort == null || !SORTS.contains(sort)) {
            throw new BadRequestException("Trang, kích thước trang hoặc tiêu chí sắp xếp không hợp lệ.");
        }
    }
}
