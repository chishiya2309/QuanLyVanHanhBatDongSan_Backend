package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request;

import io.swagger.v3.oas.annotations.media.Schema;
import tools.jackson.databind.JsonNode;
import java.util.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.PaymentPolicyFailure;

public final class PaymentPolicyRequests {
    public record Save(@Schema(requiredMode=Schema.RequiredMode.REQUIRED) Boolean allowCash,
                       @Schema(requiredMode=Schema.RequiredMode.REQUIRED) Boolean allowTransfer,
                       UUID cashDefaultId, UUID bankDefaultId,
                       @Schema(description="null khi tạo mới; phiên bản GET khi cập nhật", minimum="0") Long version) {}

    public record Apply(@Schema(requiredMode=Schema.RequiredMode.REQUIRED) Boolean applyToAll,
                        List<UUID> roomIds,
                        @Schema(requiredMode=Schema.RequiredMode.REQUIRED, minimum="0") Long sourcePolicyVersion,
                        @Schema(requiredMode=Schema.RequiredMode.REQUIRED, allowableValues="true") Boolean confirmed) {}

    public static Save save(JsonNode body) {
        object(body, Set.of("allowCash", "allowTransfer", "cashDefaultId", "bankDefaultId", "version"));
        boolean cash = bool(body.get("allowCash"), "allowCash");
        boolean bank = bool(body.get("allowTransfer"), "allowTransfer");
        // Disabled defaults are ignored, including stale or malformed client values.
        return new Save(cash, bank, cash ? uuid(body.get("cashDefaultId"), "cashDefaultId") : null,
                bank ? uuid(body.get("bankDefaultId"), "bankDefaultId") : null, version(body.get("version"), "version", true));
    }

    public static Apply apply(JsonNode body) {
        object(body, Set.of("applyToAll", "roomIds", "sourcePolicyVersion", "confirmed"));
        boolean all = bool(body.get("applyToAll"), "applyToAll");
        boolean confirmed = bool(body.get("confirmed"), "confirmed");
        if (!confirmed) throw PaymentPolicyFailure.invalid("confirmed", "Vui lòng xác nhận ghi đè cấu hình thanh toán.");
        var ids = new LinkedHashSet<UUID>();
        var node = body.get("roomIds");
        if (node != null) {
            if (!node.isArray()) throw PaymentPolicyFailure.invalid("roomIds", "roomIds phải là danh sách UUID.");
            for (var item : node) {
                UUID id = uuid(item, "roomIds");
                if (id == null) throw PaymentPolicyFailure.invalid("roomIds", "Định danh phòng không hợp lệ.");
                ids.add(id);
            }
        }
        if (all && !ids.isEmpty()) throw PaymentPolicyFailure.invalid("roomIds", "Không gửi roomIds khi áp dụng tất cả.");
        if (!all && ids.isEmpty()) throw PaymentPolicyFailure.invalid("roomIds", PaymentPolicyFailure.TARGETS_REQUIRED);
        return new Apply(all, List.copyOf(ids), version(body.get("sourcePolicyVersion"), "sourcePolicyVersion", false), true);
    }

    private static UUID uuid(JsonNode node, String field) {
        if (node == null || node.isNull()) return null;
        if (!node.isString() || !node.asString().matches("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}"))
            throw PaymentPolicyFailure.invalid(field, "Định danh phải là UUID hợp lệ.");
        return UUID.fromString(node.asString());
    }
    private static Long version(JsonNode node, String field, boolean nullable) {
        if (nullable && (node == null || node.isNull())) return null;
        if (node == null || !node.isIntegralNumber() || !node.canConvertToLong() || node.longValue() < 0)
            throw PaymentPolicyFailure.invalid(field, "Phiên bản phải là số nguyên không âm.");
        return node.longValue();
    }
    private static boolean bool(JsonNode node, String field) {
        if (node == null || !node.isBoolean()) throw PaymentPolicyFailure.invalid(field, "Trường này phải là true hoặc false.");
        return node.booleanValue();
    }
    private static void object(JsonNode node, Set<String> fields) {
        if (node == null || !node.isObject()) throw PaymentPolicyFailure.invalid("body", "Dữ liệu phải là JSON object.");
        for (String key : node.propertyNames()) if (!fields.contains(key))
            throw PaymentPolicyFailure.invalid(key, "Không được phép gửi trường " + key);
    }
    private PaymentPolicyRequests() {}
}
