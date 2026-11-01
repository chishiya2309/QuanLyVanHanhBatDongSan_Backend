package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request;

import tools.jackson.core.JsonParser;
import tools.jackson.core.JsonToken;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.ValueDeserializer;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AssetState;
import java.math.BigDecimal;

/** Strict types for UC17 without changing coercion rules for existing APIs. */
public final class AssetRequestDeserializers {
    public static final class Text extends ValueDeserializer<String> {
        @Override public String deserialize(JsonParser parser, DeserializationContext context) {
            if (parser.hasToken(JsonToken.VALUE_STRING)) return parser.getString();
            return context.reportInputMismatch(String.class, "Expected a JSON string");
        }
    }

    public static final class Amount extends ValueDeserializer<BigDecimal> {
        @Override public BigDecimal deserialize(JsonParser parser, DeserializationContext context) {
            if (parser.hasToken(JsonToken.VALUE_NUMBER_INT) || parser.hasToken(JsonToken.VALUE_NUMBER_FLOAT))
                return parser.getDecimalValue();
            return context.reportInputMismatch(BigDecimal.class, "Expected a JSON number");
        }
    }

    public static final class Condition extends ValueDeserializer<AssetState> {
        @Override public AssetState deserialize(JsonParser parser, DeserializationContext context) {
            if (parser.hasToken(JsonToken.VALUE_STRING)) {
                try { return AssetState.valueOf(parser.getString()); }
                catch (IllegalArgumentException _) { /* use the same public validation message */ }
            }
            return context.reportInputMismatch(AssetState.class, "Expected a supported asset condition");
        }
    }

    private AssetRequestDeserializers() {}
}
