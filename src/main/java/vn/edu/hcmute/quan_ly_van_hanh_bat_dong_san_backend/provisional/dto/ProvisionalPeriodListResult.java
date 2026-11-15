package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.provisional.dto;
import java.util.*;
public record ProvisionalPeriodListResult(List<ProvisionalPeriodHeaderDto> periods, String code, String message) {
    public ProvisionalPeriodListResult { periods = List.copyOf(periods); }
}
