package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.validation;

import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.ChargeMethod;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.CatalogFailure;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.Money;
import java.math.BigDecimal;
import java.util.*;

public final class CatalogInputValidator {
    public record Values(String name, String unit, Money price) {}
    public static Values info(String name, String unit, BigDecimal amount, ChargeMethod method, boolean creating) {
        Map<String, String> fields = new LinkedHashMap<>();
        name = text(name, "name", "Tên dịch vụ", 255, fields);
        unit = text(unit, "unit", "Đơn vị", 50, fields);
        Money price = null;
        try { if (amount != null) price = new Money(amount); }
        catch (IllegalArgumentException | ArithmeticException ignored) { }
        if (price == null) fields.put("defaultPrice", "Đơn giá phải là số nguyên VND không âm, tối đa 19 chữ số");
        if (creating && method == null) fields.put("method", "Vui lòng chọn phương pháp tính được hỗ trợ");
        if (!fields.isEmpty()) throw CatalogFailure.validation(fields);
        return new Values(name, unit, price);
    }
    public static void version(Long version) {
        if (version == null || version < 0) throw CatalogFailure.validation(Map.of("version", "Version phải là số nguyên không âm"));
    }
    private static String text(String value, String field, String label, int max, Map<String, String> errors) {
        value = value == null ? null : value.strip();
        if (value == null || value.isBlank()) errors.put(field, label + " không được bỏ trống");
        else if (value.length() > max) errors.put(field, label + " tối đa " + max + " ký tự");
        return value;
    }
    private CatalogInputValidator() {}
}
