package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.meter;

import io.swagger.v3.oas.annotations.media.Schema;
import tools.jackson.core.*;
import tools.jackson.databind.*;
import tools.jackson.databind.annotation.JsonDeserialize;
import tools.jackson.databind.node.ObjectNode;
import java.math.BigDecimal;
import java.time.Instant;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.*;

/** Keep exact numeric tokens; batch item validation happens inside the item boundary. */
public final class MeterRequests {
    @JsonDeserialize(using=CreateParser.class)
    public record Create(UUID periodId, UUID roomServiceId, BigDecimal endIndex, BigDecimal startIndex,
            @Schema(description="Opaque version returned by GET items") String version) {}
    @JsonDeserialize(using=CorrectParser.class)
    public record Correct(BigDecimal endIndex, String version) {}
    public enum SegmentEvent { INITIAL, REPLACEMENT, RESET }
    public record Segment(@NotNull Instant fromAt, @NotNull Instant toAt,
                          @NotNull @DecimalMin("0") BigDecimal startIndex, @NotNull @DecimalMin("0") BigDecimal endIndex,
                          @NotNull SegmentEvent event, @Size(max = 500) String reason) {}
    public record ConfirmSegments(@NotBlank String version, @NotNull @Size(min = 1) List<@Valid @NotNull Segment> segments) {}

    @JsonDeserialize(using=BatchParser.class)
    public record Batch(List<ObjectNode> items) {}
    public static class CreateParser extends ValueDeserializer<Create> {
        @Override public Create deserialize(JsonParser p, DeserializationContext c) { return create(read(p,c,Set.of("periodId","roomServiceId","endIndex","startIndex","version"))); }
    }
    public static class CorrectParser extends ValueDeserializer<Correct> {
        @Override public Correct deserialize(JsonParser p, DeserializationContext c) {
            var n=read(p,c,Set.of("endIndex","version")); return new Correct(number(n,"endIndex",true),version(n));
        }
    }
    public static class BatchParser extends ValueDeserializer<Batch> {
        @Override public Batch deserialize(JsonParser p, DeserializationContext c) {
            var n=read(p,c,Set.of("items"));
            if (!n.hasNonNull("items") || !n.get("items").isArray() || n.get("items").isEmpty()) throw MeterFailure.invalid("items");
            var items=new ArrayList<ObjectNode>();
            for (var item:n.get("items")) {
                if (!(item instanceof ObjectNode object)) throw MeterFailure.invalid("items");
                items.add(object);
            }
            return new Batch(List.copyOf(items));
        }
    }
    public static Create create(ObjectNode n) {
        n.properties().forEach(e->{ if (!Set.of("periodId","roomServiceId","endIndex","startIndex","version").contains(e.getKey())) throw MeterFailure.invalid(e.getKey()); });
        return new Create(id(n,"periodId"),id(n,"roomServiceId"),number(n,"endIndex",true),number(n,"startIndex",false),version(n));
    }
    public static UUID id(ObjectNode n,String key) {
        if (!n.hasNonNull(key) || !n.get(key).isString()) throw MeterFailure.invalid(key);
        try { var raw=n.get(key).asText(); var id=UUID.fromString(raw); if (!id.toString().equalsIgnoreCase(raw)) throw new IllegalArgumentException(); return id; }
        catch (IllegalArgumentException e) { throw MeterFailure.invalid(key); }
    }
    private static BigDecimal number(ObjectNode n,String key,boolean required) {
        if (!n.has(key) && !required) return null;
        if (!n.hasNonNull(key) || !n.get(key).isNumber()) throw MeterFailure.invalid(key);
        var value=n.get(key).decimalValue(); if(value.signum()<0) throw MeterFailure.invalid(key); return value;
    }
    private static String version(ObjectNode n) {
        if(!n.hasNonNull("version") || !n.get("version").isString() || !n.get("version").asText().matches("[a-f0-9]{64}")) throw MeterFailure.invalid("version");
        return n.get("version").asText();
    }
    private static ObjectNode read(JsonParser p,DeserializationContext c,Set<String> allowed) {
        if(!p.hasToken(JsonToken.START_OBJECT)) throw MeterFailure.invalid("body");
        var n=c.getNodeFactory().objectNode();
        while(p.nextToken()!=JsonToken.END_OBJECT) {
            if(p.currentToken()==null) throw MeterFailure.invalid("body");
            String key=p.currentName(); if(key==null || !allowed.contains(key) || n.has(key)) throw MeterFailure.invalid("body");
            p.nextToken(); n.set(key,exact(p,c));
        }
        return n;
    }
    /** Recursive parsing also rejects duplicate keys in batch items without converting decimals through double. */
    private static JsonNode exact(JsonParser p,DeserializationContext c) {
        if(p.hasToken(JsonToken.START_OBJECT)) {
            var o=c.getNodeFactory().objectNode();
            while(p.nextToken()!=JsonToken.END_OBJECT) {
                String k=p.currentName(); if(k==null || o.has(k)) throw MeterFailure.invalid("body");
                p.nextToken(); o.set(k,exact(p,c));
            }
            return o;
        }
        if(p.hasToken(JsonToken.START_ARRAY)) {
            var a=c.getNodeFactory().arrayNode(); while(p.nextToken()!=JsonToken.END_ARRAY) { if(p.currentToken()==null) throw MeterFailure.invalid("body"); a.add(exact(p,c)); } return a;
        }
        if(p.hasToken(JsonToken.VALUE_NUMBER_INT)||p.hasToken(JsonToken.VALUE_NUMBER_FLOAT)) return c.getNodeFactory().numberNode(p.getDecimalValue());
        return c.readTree(p);
    }
    private MeterRequests() {}
}
