package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request;

import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.BadRequestException;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

public record ExpiringLeaseFilter(UUID areaId, UUID buildingId, LocalDate fromDate, LocalDate toDate,
                                  int page, int size, String sort) {
    public ExpiringLeaseFilter {
        if ((fromDate == null) != (toDate == null)
                || fromDate != null && (fromDate.isAfter(toDate) || ChronoUnit.DAYS.between(fromDate, toDate) > 366)
                || page < 0 || size < 1 || size > 100
                || !("daysRemaining,asc".equals(sort) || "daysRemaining,desc".equals(sort))) {
            throw new BadRequestException("Bộ lọc không hợp lệ. Vui lòng kiểm tra và chọn lại.");
        }
    }
}
