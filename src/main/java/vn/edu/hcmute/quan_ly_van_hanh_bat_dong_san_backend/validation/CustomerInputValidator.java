package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.validation;

import jakarta.validation.Validator;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.VehicleType;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.CustomerFailure;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.Customer;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.ModelValues;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.*;
import java.util.*;
import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.CustomerMessages.INVALID_DATA;

@Component
@RequiredArgsConstructor
public class CustomerInputValidator {
    private final Validator validator;
    public CustomerInfo profile(CustomerInfo info) {
        if (info == null) throw CustomerFailure.validation(Map.of());
        var errors = new LinkedHashMap<String, String>();
        String name = text(info.fullName()), phone = text(info.phone()), email = text(info.email());
        String number = text(info.identityNo());
        if (name == null) errors.put("fullName", "Vui lòng nhập họ tên");
        if (number != null) number = number.toUpperCase(Locale.ROOT);
        length(name, "fullName", errors);
        length(phone, "phone", errors);
        length(email, "email", errors);
        length(number, "identityNo", errors);
        if (email != null && !validator.validateValue(Customer.class, "email", email).isEmpty())
            errors.put("email", "Email không hợp lệ");
        if (info.identityType() == null && number != null) errors.put("identityType", "Vui lòng chọn loại giấy tờ");
        if (info.identityType() != null && number == null) errors.put("identityNo", "Vui lòng nhập số giấy tờ");
        if (!errors.isEmpty()) throw CustomerFailure.validation(errors);
        return new CustomerInfo(name, phone, email, info.identityType(), number, info.birthDate(), text(info.address()), text(info.note()));
    }
    public VehicleInfo vehicle(UUID id, VehicleType type, String plateNumber, String note) {
        var errors = new LinkedHashMap<String, String>();
        String plate = text(plateNumber);
        if (type == null) errors.put("type", "Vui lòng chọn loại phương tiện");
        if (plate == null) errors.put("plateNumber", "Vui lòng nhập biển số");
        length(plate, "plateNumber", errors);
        if (!errors.isEmpty()) throw CustomerFailure.validation(errors);
        return new VehicleInfo(id, type, plate, text(note));
    }
    public CustomerSearchQuery search(CustomerSearchQuery query) {
        if (query == null) throw CustomerFailure.validation(Map.of());
        var errors = new LinkedHashMap<String, String>();
        if (query.page() < 0) errors.put("page", "Trang phải là số nguyên không âm");
        if (query.size() < 1 || query.size() > 100) errors.put("size", "Số bản ghi mỗi trang phải từ 1 đến 100");
        String q = text(query.q());
        if (q != null && q.length() > 200) errors.put("q", "Từ khóa tối đa 200 ký tự");
        if (!errors.isEmpty()) throw CustomerFailure.validation(errors);
        return new CustomerSearchQuery(query.page(), query.size(), q);
    }
    public static void version(Long value, String field) {
        if (value == null || value < 0) throw CustomerFailure.validation(Map.of(field, "Version phải là số nguyên không âm"));
    }
    public static void id(UUID value, String field) {
        if (value == null) throw CustomerFailure.validation(Map.of(field, INVALID_DATA));
    }
    private static String text(String value) { return ModelValues.optionalText(value); }
    private static void length(String value, String field, Map<String, String> errors) {
        if (value != null && value.length() > 255) errors.put(field, "Tối đa 255 ký tự");
    }
}
