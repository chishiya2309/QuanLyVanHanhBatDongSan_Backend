package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.meter;

import lombok.Getter;
import org.springframework.http.HttpStatus;
import java.util.Map;

@Getter
public class MeterFailure extends RuntimeException {
    private final HttpStatus status;
    private final String code;
    private final Map<String,String> fields;
    public MeterFailure(HttpStatus status, String code, String message) { this(status, code, message, Map.of()); }
    public MeterFailure(HttpStatus status, String code, String message, Map<String,String> fields) {
        super(message); this.status=status; this.code=code; this.fields=fields;
    }
    public static MeterFailure invalid(String field) {
        return new MeterFailure(HttpStatus.BAD_REQUEST,"INVALID_DATA","Dữ liệu không hợp lệ",Map.of(field,"Vui lòng cung cấp giá trị hợp lệ"));
    }
    public static MeterFailure missing() { return new MeterFailure(HttpStatus.NOT_FOUND,"NOT_FOUND","Không tìm thấy dữ liệu trong phạm vi quản lý"); }
    public static MeterFailure conflict(String code, String message) { return new MeterFailure(HttpStatus.CONFLICT,code,message); }
}
