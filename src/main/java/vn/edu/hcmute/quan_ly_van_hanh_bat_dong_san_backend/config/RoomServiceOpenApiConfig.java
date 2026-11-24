package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.PathItem;
import io.swagger.v3.oas.models.security.*;
import org.springdoc.core.customizers.GlobalOpenApiCustomizer;
import org.springframework.context.annotation.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.RoomServiceMessages;
import java.util.*;

@Configuration
public class RoomServiceOpenApiConfig {
    @Bean public GlobalOpenApiCustomizer roomServiceApiDocumentation() {
        return api -> {
            if (api.getPaths() == null || api.getPaths().keySet().stream().noneMatch(RoomServiceMessages::matches)) return;
            if (api.getComponents() == null) api.setComponents(new Components());
            var c = api.getComponents();
            if (c.getSecuritySchemes() == null) c.setSecuritySchemes(new LinkedHashMap<>());
            c.getSecuritySchemes().putIfAbsent("accessCookie", new SecurityScheme().type(SecurityScheme.Type.APIKEY).in(SecurityScheme.In.COOKIE).name("crm_access"));
            c.getSecuritySchemes().putIfAbsent("csrfHeader", new SecurityScheme().type(SecurityScheme.Type.APIKEY).in(SecurityScheme.In.HEADER).name("X-CSRF-TOKEN"));
            api.getPaths().forEach((path, item) -> {
                if (!RoomServiceMessages.matches(path)) return;
                item.readOperationsMap().forEach((method, op) -> {
                    var security = new SecurityRequirement().addList("accessCookie");
                    if (method != PathItem.HttpMethod.GET) security.addList("csrfHeader");
                    op.setSecurity(List.of(security));
                    if (op.getRequestBody() != null && op.getRequestBody().getContent() != null) {
                        var media = op.getRequestBody().getContent().get("application/json");
                        if (media != null) media.setExample(path.endsWith("/price") ? Map.of("unitPrice", 0, "version", "a".repeat(64))
                                : path.endsWith("/status") ? Map.of("enabled", false, "version", "a".repeat(64))
                                : Map.of("serviceId", "11111111-1111-4111-8111-111111111111", "version", "a".repeat(64)));
                    }
                    if (op.getResponses() != null) op.getResponses().forEach((code, response) -> {
                        if (response.getContent() == null) return;
                        var media = response.getContent().get("application/json");
                        if (media != null && (code.equals("200") || code.equals("201"))) {
                            var configured = exampleItem();
                            if (path.endsWith("/price")) {
                                configured.put("unitPrice", 0); configured.put("roomPrice", 0); configured.put("priceSource", "ROOM");
                            }
                            if (path.endsWith("/status")) configured.put("enabled", false);
                            Object data = configured;
                            if (method == PathItem.HttpMethod.GET) {
                                var result = new LinkedHashMap<String, Object>();
                                result.put("roomId", "22222222-2222-4222-8222-222222222222");
                                if (!path.endsWith("/available")) {
                                    result.put("roomCode", "101"); result.put("roomName", "Phòng 101");
                                    result.put("buildingId", "33333333-3333-4333-8333-333333333333"); result.put("buildingName", "Tòa A");
                                }
                                result.put("services", List.of(path.endsWith("/available")
                                        ? Map.of("serviceId", "11111111-1111-4111-8111-111111111111", "name", "Internet", "unit", "tháng", "method", "FIXED", "unitPrice", 100000, "priceSource", "CATALOG", "version", "a".repeat(64))
                                        : exampleItem()));
                                data = result;
                            }
                            media.setExample(Map.of("status", Integer.parseInt(code), "message", method == PathItem.HttpMethod.GET
                                    ? (path.endsWith("/available") ? RoomServiceMessages.AVAILABLE : RoomServiceMessages.GET_SUCCESS)
                                    : method == PathItem.HttpMethod.POST ? RoomServiceMessages.ADD_SUCCESS : RoomServiceMessages.SAVE_SUCCESS, "data", data));
                        }
                        if (media != null && Set.of("400", "409", "500").contains(code)) {
                            String message = code.equals("409") ? RoomServiceMessages.STALE : code.equals("500")
                                    ? method == PathItem.HttpMethod.GET ? RoomServiceMessages.GET_FAILURE : RoomServiceMessages.SAVE_FAILURE : "Dữ liệu không hợp lệ";
                            media.setExample(Map.of("status", Integer.parseInt(code), "message", message, "path", path,
                                    "fieldErrors", code.equals("400") && path.endsWith("/price") ? Map.of("unitPrice", RoomServiceMessages.PRICE_INVALID) : Map.of()));
                        }
                    });
                });
            });
        };
    }
    private static Map<String, Object> exampleItem() {
        var item = new LinkedHashMap<String, Object>();
        item.put("serviceId", "11111111-1111-4111-8111-111111111111");
        item.put("configurationId", "44444444-4444-4444-8444-444444444444");
        item.put("name", "Internet"); item.put("unit", "tháng"); item.put("method", "FIXED");
        item.put("serviceSource", "ROOM_PRIVATE"); item.put("enabled", true);
        item.put("unitPrice", 100000); item.put("priceSource", "CATALOG"); item.put("roomPrice", null);
        item.put("buildingPrice", null); item.put("catalogPrice", 100000); item.put("inheritedPrice", 100000);
        item.put("appliedAt", "2026-11-13T08:00:00Z"); item.put("effectiveFrom", "2026-11-13T08:00:00Z"); item.put("version", "a".repeat(64));
        return item;
    }
}
