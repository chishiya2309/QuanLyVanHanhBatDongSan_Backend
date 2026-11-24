package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request;

import io.swagger.v3.oas.annotations.media.Schema;
import tools.jackson.core.*;
import tools.jackson.databind.*;
import tools.jackson.databind.annotation.JsonDeserialize;
import tools.jackson.databind.node.ObjectNode;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.CatalogFailure;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.Money;
import java.math.BigDecimal;
import java.util.*;
import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.RoomServiceMessages.*;

public final class RoomServiceRequests {
    @JsonDeserialize(using = AddParser.class)
    @Schema(name = "AddRoomServiceRequest")
    public record Add(@Schema(requiredMode = Schema.RequiredMode.REQUIRED) UUID serviceId,
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "Opaque version from the available service") String version) {}
    @JsonDeserialize(using = StatusParser.class)
    @Schema(name = "RoomServiceStatusRequest")
    public record Status(@Schema(requiredMode = Schema.RequiredMode.REQUIRED) Boolean enabled,
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "Opaque version from the room service") String version) {}
    @JsonDeserialize(using = PriceParser.class)
    @Schema(name = "RoomServicePriceRequest")
    public record Price(@Schema(requiredMode = Schema.RequiredMode.REQUIRED, minimum = "0", example = "100000", description = "Exact integer VND, at most 19 digits") BigDecimal unitPrice,
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "Opaque version from the room service") String version) {}

    public static class AddParser extends ValueDeserializer<Add> {
        @Override public Add deserialize(JsonParser p, DeserializationContext ctx) {
            var n = read(p, ctx, Set.of("serviceId", "version"));
            if (!n.hasNonNull("serviceId") || !n.get("serviceId").isString()) throw invalid("serviceId", SERVICE_REQUIRED);
            UUID id;
            try {
                String raw = n.get("serviceId").asText();
                id = UUID.fromString(raw);
                if (!id.toString().equalsIgnoreCase(raw)) throw new IllegalArgumentException();
            } catch (IllegalArgumentException e) { throw invalid("serviceId", SERVICE_REQUIRED); }
            return new Add(id, version(n));
        }
    }
    public static class StatusParser extends ValueDeserializer<Status> {
        @Override public Status deserialize(JsonParser p, DeserializationContext ctx) {
            var n = read(p, ctx, Set.of("enabled", "version"));
            if (!n.hasNonNull("enabled") || !n.get("enabled").isBoolean()) throw invalid("enabled", "Vui lòng chọn trạng thái bật/tắt");
            return new Status(n.get("enabled").booleanValue(), version(n));
        }
    }
    public static class PriceParser extends ValueDeserializer<Price> {
        @Override public Price deserialize(JsonParser p, DeserializationContext ctx) {
            var n = read(p, ctx, Set.of("unitPrice", "version"));
            if (!n.hasNonNull("unitPrice") || !n.get("unitPrice").isNumber()) throw invalid("unitPrice", PRICE_INVALID);
            BigDecimal price = n.get("unitPrice").decimalValue();
            try { price = new Money(price).amount(); }
            catch (IllegalArgumentException | ArithmeticException e) { throw invalid("unitPrice", PRICE_INVALID); }
            return new Price(price, version(n));
        }
    }
    private static ObjectNode read(JsonParser p, DeserializationContext ctx, Set<String> allowed) {
        if (!p.hasToken(JsonToken.START_OBJECT)) throw invalid("body", "Dữ liệu không hợp lệ");
        var n = ctx.getNodeFactory().objectNode();
        while (p.nextToken() != JsonToken.END_OBJECT) {
            if (p.currentToken() == null) throw invalid("body", "Dữ liệu không hợp lệ");
            String field = p.currentName();
            if (field == null || !allowed.contains(field) || n.has(field)) throw invalid(field == null ? "body" : field, "Dữ liệu không hợp lệ");
            p.nextToken();
            if (field.equals("unitPrice") && (p.hasToken(JsonToken.VALUE_NUMBER_INT) || p.hasToken(JsonToken.VALUE_NUMBER_FLOAT)))
                n.put(field, p.getDecimalValue());
            else n.set(field, ctx.readTree(p));
        }
        return n;
    }
    private static String version(ObjectNode n) {
        if (!n.hasNonNull("version") || !n.get("version").isString() || !n.get("version").asText().matches("[a-f0-9]{64}"))
            throw invalid("version", "Vui lòng cung cấp phiên bản dữ liệu đã tải");
        return n.get("version").asText();
    }
    private static CatalogFailure invalid(String field, String message) { return CatalogFailure.validation(Map.of(field, message)); }
    private RoomServiceRequests() {}
}
