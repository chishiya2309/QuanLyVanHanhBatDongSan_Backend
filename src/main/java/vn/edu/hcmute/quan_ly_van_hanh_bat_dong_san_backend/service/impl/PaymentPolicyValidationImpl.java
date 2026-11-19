package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl;

import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.PaymentPolicyValidation;
import org.springframework.stereotype.Component;
import java.util.Map;
import java.util.UUID;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.FundingSource;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.FundingType;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.PaymentPolicyFailure;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.RoomPaymentPolicy;

@Component
public class PaymentPolicyValidationImpl implements PaymentPolicyValidation {
    @Override
    public void methods(boolean cash, boolean transfer) {
        if (!cash && !transfer) throw PaymentPolicyFailure.invalid("allowCash", PaymentPolicyFailure.METHODS_REQUIRED);
    }
    @Override
    public FundingSource source(Map<UUID, FundingSource> sources, UUID id, FundingType type, boolean enabled) {
        if (!enabled) return null;
        String field = type == FundingType.CASH ? "cashDefaultId" : "bankDefaultId";
        if (id == null) throw PaymentPolicyFailure.invalid(field, PaymentPolicyFailure.DEFAULT_REQUIRED);
        var source = sources.get(id);
        if (source == null) throw PaymentPolicyFailure.invalid(field, "Không tìm thấy nguồn tiền hợp lệ.");
        if (source.getType() != type) throw PaymentPolicyFailure.invalid(field, "Nguồn mặc định phải có loại " + type + ".");
        if (!source.isActive()) throw PaymentPolicyFailure.invalid(field, PaymentPolicyFailure.INACTIVE);
        return source;
    }
    @Override
    public void configured(RoomPaymentPolicy policy) {
        if (policy == null) throw PaymentPolicyFailure.invalid("sourceRoomId", "Phòng chưa có cấu hình thanh toán đã lưu.");
        methods(policy.isAllowCash(), policy.isAllowTransfer());
    }
}
