package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request;

import java.math.BigDecimal;
import tools.jackson.core.JsonParser;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.ValueDeserializer;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.PropertyMessages;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.FieldValidationException;

public final class RoomAreaDeserializer extends ValueDeserializer<BigDecimal> {
    @Override
    public BigDecimal deserialize(JsonParser parser, DeserializationContext context) {
        if (!parser.currentToken().isNumeric()) {
            throw new FieldValidationException("area", "Diện tích phải là số hợp lệ, ví dụ 28 hoặc 28,5.");
        }
        BigDecimal area = parser.getDecimalValue();
        if (area.signum() < 0) {
            throw new FieldValidationException("area", "Diện tích không được là số âm.");
        }
        if (area.signum() == 0) {
            throw new FieldValidationException("area", PropertyMessages.ROOM_AREA_MIN);
        }
        if (area.precision() - (long) area.scale() > 8) {
            throw new FieldValidationException("area", "undefined");
        }
        if (area.stripTrailingZeros().scale() > 2) {
            throw new FieldValidationException("area", "Diện tích chỉ được có tối đa 2 chữ số sau dấu thập phân.");
        }
        return area;
    }
}
