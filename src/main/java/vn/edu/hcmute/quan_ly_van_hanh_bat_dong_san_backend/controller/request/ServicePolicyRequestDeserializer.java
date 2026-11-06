package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request;

import tools.jackson.core.JsonParser;
import tools.jackson.core.JsonToken;
import tools.jackson.databind.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.ChargeMethod;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.CatalogFailure;
import java.math.BigDecimal;
import java.util.*;

/** UC20-only strict PATCH parser. Absence is represented separately from false/zero/null. */
public class ServicePolicyRequestDeserializer extends ValueDeserializer<UpdateServicePolicyRequest> {
    @Override public UpdateServicePolicyRequest deserialize(JsonParser parser, DeserializationContext context) {
        if (!parser.hasToken(JsonToken.START_OBJECT)) throw invalid("body");
        var node = context.getNodeFactory().objectNode();
        while (parser.nextToken() != JsonToken.END_OBJECT) {
            if (parser.currentToken() == null) throw invalid("body");
            String field = parser.currentName();
            if (field == null || node.has(field)) throw invalid(field == null ? "body" : field);
            parser.nextToken();
            if (field.equals("defaultPrice") && (parser.hasToken(JsonToken.VALUE_NUMBER_FLOAT) || parser.hasToken(JsonToken.VALUE_NUMBER_INT)))
                node.put(field, parser.getDecimalValue());
            else node.set(field, context.readTree(parser));
        }
        var allowed = Set.of("version", "method", "defaultPrice", "prorate", "buildings");
        for (String field : node.propertyNames()) if (!allowed.contains(field) || node.get(field).isNull()) throw invalid(field);
        Long version = null;
        if (node.has("version")) {
            var v = node.get("version");
            if (!v.isIntegralNumber() || !v.canConvertToLong()) throw invalid("version");
            version = v.longValue();
        }
        ChargeMethod method = null;
        if (node.has("method")) {
            if (!node.get("method").isString()) throw invalid("method");
            try { method = ChargeMethod.valueOf(node.get("method").asText()); }
            catch (IllegalArgumentException ignored) { throw invalid("method"); }
        }
        BigDecimal price = null;
        if (node.has("defaultPrice")) {
            if (!node.get("defaultPrice").isNumber()) throw invalid("defaultPrice");
            // Read from the exact numeric token/tree; no binary floating point conversion.
            price = node.get("defaultPrice").decimalValue();
        }
        Boolean prorate = null;
        if (node.has("prorate")) {
            if (!node.get("prorate").isBoolean()) throw invalid("prorate");
            prorate = node.get("prorate").booleanValue();
        }
        List<UpdateServicePolicyRequest.BuildingSelection> buildings = null;
        if (node.has("buildings")) {
            if (!node.get("buildings").isArray()) throw invalid("buildings");
            buildings = new ArrayList<>();
            int index = 0;
            for (var item : node.get("buildings")) {
                String path = "buildings[" + index++ + "].";
                if (!item.isObject()) throw invalid(path.substring(0, path.length() - 1));
                for (String field : item.propertyNames())
                    if (!Set.of("buildingId", "defaultForNewRoom").contains(field) || item.get(field).isNull()) throw invalid(path + field);
                if (!item.has("buildingId") || !item.get("buildingId").isString()) throw invalid(path + "buildingId");
                UUID id;
                String raw = item.get("buildingId").asText();
                try { id = UUID.fromString(raw); if (!id.toString().equalsIgnoreCase(raw)) throw new IllegalArgumentException(); }
                catch (IllegalArgumentException ignored) { throw invalid(path + "buildingId"); }
                Boolean defaults = null;
                if (item.has("defaultForNewRoom")) {
                    if (!item.get("defaultForNewRoom").isBoolean()) throw invalid(path + "defaultForNewRoom");
                    defaults = item.get("defaultForNewRoom").booleanValue();
                }
                buildings.add(new UpdateServicePolicyRequest.BuildingSelection(id, defaults));
            }
            buildings = List.copyOf(buildings);
        }
        return new UpdateServicePolicyRequest(version, method, price, prorate, buildings, Set.copyOf(node.propertyNames()));
    }
    private static CatalogFailure invalid(String field) { return CatalogFailure.validation(Map.of(field, "Dữ liệu không hợp lệ")); }
}
