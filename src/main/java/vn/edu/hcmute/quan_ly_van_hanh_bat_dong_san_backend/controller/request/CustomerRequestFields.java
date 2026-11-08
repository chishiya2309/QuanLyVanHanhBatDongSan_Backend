package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request;

import tools.jackson.core.*;
import tools.jackson.databind.*;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.Map;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.CustomerFailure;

/** Strict UC21 JSON types, without changing application-wide coercion. */
public final class CustomerRequestFields {
    public static void reject(String field) { throw CustomerFailure.validation(Map.of(field, "Trường không được hỗ trợ")); }
    public static class Version extends ValueDeserializer<Long> {
        @Override public Long deserialize(JsonParser p, DeserializationContext c) {
            if (p.hasToken(JsonToken.VALUE_NUMBER_INT)) return p.getLongValue();
            return c.reportInputMismatch(Long.class, "Expected integer version");
        }
    }
    public static class Identity extends ValueDeserializer<IdentityType> {
        @Override public IdentityType deserialize(JsonParser p, DeserializationContext c) {
            if (p.hasToken(JsonToken.VALUE_STRING)) {
                try { return IdentityType.valueOf(p.getString()); } catch (IllegalArgumentException ignored) { }
            }
            return c.reportInputMismatch(IdentityType.class, "Expected supported identity type");
        }
    }
    public static class Type extends ValueDeserializer<VehicleType> {
        @Override public VehicleType deserialize(JsonParser p, DeserializationContext c) {
            if (p.hasToken(JsonToken.VALUE_STRING)) {
                try { return VehicleType.valueOf(p.getString()); } catch (IllegalArgumentException ignored) { }
            }
            return c.reportInputMismatch(VehicleType.class, "Expected supported vehicle type");
        }
    }
    public static class Date extends ValueDeserializer<LocalDate> {
        @Override public LocalDate deserialize(JsonParser p, DeserializationContext c) {
            if (p.hasToken(JsonToken.VALUE_STRING) && p.getString().matches("\\d{4}-\\d{2}-\\d{2}")) {
                try { return LocalDate.parse(p.getString()); } catch (DateTimeParseException ignored) { }
            }
            return c.reportInputMismatch(LocalDate.class, "Expected valid yyyy-MM-dd date");
        }
    }
    private CustomerRequestFields() {}
}
