package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request;

import tools.jackson.core.JsonParser;
import tools.jackson.core.JsonToken;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.ValueDeserializer;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.PropertyMessages;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.FieldValidationException;

public final class FloorLevelDeserializer extends ValueDeserializer<Integer> {
    @Override
    public Integer deserialize(JsonParser parser, DeserializationContext context) {
        if (!parser.hasToken(JsonToken.VALUE_NUMBER_INT)) {
            throw new FieldValidationException("level", PropertyMessages.FLOOR_LEVEL_INTEGER);
        }
        try {
            return parser.getBigIntegerValue().intValueExact();
        } catch (ArithmeticException overflow) {
            throw new FieldValidationException("level", PropertyMessages.FLOOR_LEVEL_RANGE);
        }
    }
}
