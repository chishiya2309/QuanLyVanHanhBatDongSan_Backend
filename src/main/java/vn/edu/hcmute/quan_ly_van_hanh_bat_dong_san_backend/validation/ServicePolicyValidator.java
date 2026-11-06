package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.validation;

import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.UpdateServicePolicyRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.CatalogFailure;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.Money;
import java.util.*;

public final class ServicePolicyValidator {
    public static Money validate(UpdateServicePolicyRequest request) {
        if (request == null) throw CatalogFailure.validation(Map.of());
        CatalogInputValidator.version(request.version());
        var errors = new LinkedHashMap<String, String>();
        if (request.supplied() == null || request.supplied().stream().noneMatch(Set.of("method", "defaultPrice", "prorate", "buildings")::contains))
            errors.put("body", "Vui lòng chọn nội dung cần thiết lập");
        if (request.has("method") && request.method() == null) errors.put("method", "Vui lòng chọn phương pháp tính");
        if (request.has("prorate") && request.prorate() == null) errors.put("prorate", "Vui lòng chọn chính sách ngày lẻ");
        Money price = null;
        if (request.has("defaultPrice")) {
            try { if (request.defaultPrice() != null) price = new Money(request.defaultPrice()); }
            catch (IllegalArgumentException | ArithmeticException ignored) { }
            if (price == null) errors.put("defaultPrice", "Đơn giá phải là số nguyên VND không âm, tối đa 19 chữ số");
        }
        if (request.has("buildings")) {
            if (request.buildings() == null || request.buildings().isEmpty()) errors.put("buildings", "Vui lòng chọn ít nhất một tòa nhà");
            else {
                var ids = new HashSet<UUID>();
                for (int i = 0; i < request.buildings().size(); i++) {
                    var item = request.buildings().get(i);
                    if (item == null || item.buildingId() == null || !ids.add(item.buildingId()))
                        errors.put("buildings[" + i + "].buildingId", "Tòa nhà phải hợp lệ và không trùng");
                }
            }
        }
        if (!errors.isEmpty()) throw CatalogFailure.validation(errors);
        return price;
    }
    private ServicePolicyValidator() {}
}
