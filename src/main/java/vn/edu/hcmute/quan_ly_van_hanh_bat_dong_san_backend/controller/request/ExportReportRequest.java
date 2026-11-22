package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request;

import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.BadRequestException;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

public record ExportReportRequest(Format format, UUID areaId, UUID buildingId, DateRange expiryRange,
                                  DateRange trendRange) {
    public static final String INVALID_FILTER = "Bộ lọc xuất báo cáo không hợp lệ. Vui lòng kiểm tra và thử lại.";

    public ExportReportRequest {
        if (format == null) {
            format = Format.XLSX;
        }
    }

    public enum Format {
        XLSX("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", "xlsx"),
        PDF("application/pdf", "pdf");

        public final String mediaType;
        public final String extension;

        Format(String mediaType, String extension) {
            this.mediaType = mediaType;
            this.extension = extension;
        }
    }

    public record DateRange(LocalDate fromDate, LocalDate toDate) {
        public void validate() {
            if (fromDate == null || toDate == null || fromDate.isAfter(toDate)
                    || ChronoUnit.DAYS.between(fromDate, toDate) > 366) {
                throw new BadRequestException(INVALID_FILTER);
            }
        }
    }
}
