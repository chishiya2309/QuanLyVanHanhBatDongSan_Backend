package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request;

import tools.jackson.core.*;
import tools.jackson.databind.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.ChargeMethod;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.CatalogFailure;
import java.util.Map;

public final class CatalogRequestFields {
    public static void reject(String field) { throw CatalogFailure.validation(Map.of(field, "Trường không được hỗ trợ")); }
    public static class Method extends ValueDeserializer<ChargeMethod> {
        @Override public ChargeMethod deserialize(JsonParser p, DeserializationContext c) {
            if (p.hasToken(JsonToken.VALUE_STRING)) {
                try { return ChargeMethod.valueOf(p.getString()); } catch (IllegalArgumentException ignored) { }
            }
            return c.reportInputMismatch(ChargeMethod.class, "Expected supported charge method");
        }
    }
    public static class Version extends ValueDeserializer<Long> {
        @Override public Long deserialize(JsonParser p, DeserializationContext c) {
            if (p.hasToken(JsonToken.VALUE_NUMBER_INT)) return p.getLongValue();
            return c.reportInputMismatch(Long.class, "Expected integer version");
        }
    }
    public static class Flag extends ValueDeserializer<Boolean> {
        @Override public Boolean deserialize(JsonParser p, DeserializationContext c) {
            if (p.hasToken(JsonToken.VALUE_TRUE)) return true;
            if (p.hasToken(JsonToken.VALUE_FALSE)) return false;
            return c.reportInputMismatch(Boolean.class, "Expected boolean");
        }
    }
    private CatalogRequestFields() {}
}
