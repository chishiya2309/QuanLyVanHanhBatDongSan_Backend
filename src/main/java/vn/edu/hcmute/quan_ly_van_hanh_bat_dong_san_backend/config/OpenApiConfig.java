package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.info.License;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import io.swagger.v3.oas.models.servers.Server;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springdoc.core.models.GroupedOpenApi;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.HostAccountMessages;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.HostAccountRoutes;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AssetMessages;

@Configuration
@Profile("dev")
public class OpenApiConfig {
    @Bean
    public GroupedOpenApi publicApi(@org.springframework.beans.factory.annotation.Value("${openapi.service.api-docs}") String apiDocs,
                                    org.springdoc.core.customizers.OpenApiCustomizer authenticationSecurity) {
        return GroupedOpenApi.builder()
                .group(apiDocs)
                .packagesToScan("vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller")
                .addOpenApiCustomizer(authenticationSecurity)
                .build();
    }

    @Bean public OpenApiCustomizer authenticationSecurity() {
        return api -> {
            var hostList = api.getPaths() == null ? null : api.getPaths().get(HostAccountRoutes.BASE);
            if (hostList != null) {
                addSuccessExample(hostList.getGet(), Map.of("status", 200, "message", HostAccountMessages.EMPTY_LIST, "data", List.of()));
            }
            var hostDetail = api.getPaths() == null ? null : api.getPaths().get(HostAccountRoutes.BASE + "/{accountId}");
            if (hostDetail != null) {
                var detail = new LinkedHashMap<String, Object>();
                detail.put("accountId", "00000000-0000-0000-0000-000000000001");
                detail.put("loginEmail", "host@example.test");
                detail.put("businessName", "Nhà trọ An Bình");
                detail.put("status", "ACTIVE");
                detail.put("createdAt", "2026-10-26T00:00:00Z");
                detail.put("officeAddress", null);
                detail.put("businessPhone", "0901234567");
                detail.put("businessEmail", "contact@example.test");
                detail.put("logoUrl", null);
                addSuccessExample(hostDetail.getGet(), Map.of("status", 200, "message", HostAccountMessages.DETAIL_SUCCESS, "data", detail));
            }
            if (api.getPaths() != null) api.getPaths().forEach((path, item) -> {
                if (vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.CatalogRoutes.matches(path)) {
                    item.readOperationsMap().forEach((method, operation) -> {
                        var requirement = new SecurityRequirement().addList("accessCookie");
                        if (method != io.swagger.v3.oas.models.PathItem.HttpMethod.GET)
                            requirement.addList("csrfHeader");
                        operation.setSecurity(List.of(requirement));
                    });
                }
                if (vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AssetRoutes.matches(path)) {
                    item.readOperationsMap().forEach((method, operation) -> {
                        var requirement = new SecurityRequirement().addList("accessCookie");
                        if (method == io.swagger.v3.oas.models.PathItem.HttpMethod.POST
                                || method == io.swagger.v3.oas.models.PathItem.HttpMethod.PUT)
                            requirement.addList("csrfHeader");
                        operation.setSecurity(List.of(requirement));
                        if (path.endsWith("/history")) {
                            addSuccessExample(operation, Map.of("status", 200, "message", AssetMessages.HISTORY_SUCCESS,
                                    "data", Map.of("assetId", "00000000-0000-0000-0000-000000000001",
                                            "locationHistory", List.of(), "conditionHistory", List.of())));
                            return;
                        }
                        if (path.endsWith("/placements") || path.endsWith("/transfers")) {
                            addPlacementSuccessExample(operation, path.endsWith("/transfers"));
                            return;
                        }
                        boolean condition = path.endsWith("/condition-records");
                        boolean list = path.equals("/api/v1/assets") && method == io.swagger.v3.oas.models.PathItem.HttpMethod.GET;
                        boolean create = method == io.swagger.v3.oas.models.PathItem.HttpMethod.POST;
                        var exampleData = new LinkedHashMap<String, Object>();
                        if (condition) {
                            exampleData.put("recordId", "00000000-0000-0000-0000-000000000002");
                            exampleData.put("assetId", "00000000-0000-0000-0000-000000000001");
                            exampleData.put("condition", "DAMAGED");
                            exampleData.put("recordedAt", "2026-11-01T00:00:05Z");
                            exampleData.put("recordedByAccountId", "00000000-0000-0000-0000-000000000003");
                            exampleData.put("note", "Máy không làm lạnh");
                        } else if (list) {
                            exampleData.putAll(Map.of("content", List.of(), "page", 0, "size", 20,
                                    "totalElements", 0, "totalPages", 0, "first", true, "last", true));
                        } else {
                            exampleData.put("assetId", "00000000-0000-0000-0000-000000000001");
                            exampleData.put("name", "Máy lạnh Panasonic");
                            exampleData.put("purchaseValue", 8500000);
                            exampleData.put("condition", "GOOD");
                            exampleData.put("note", null);
                            exampleData.put("createdAt", "2026-11-01T00:00:00Z");
                            exampleData.put("updatedAt", "2026-11-01T00:00:00Z");
                            exampleData.put("currentPlacement", null);
                        }
                        String message = condition ? vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AssetMessages.CONDITION_SUCCESS
                                : list ? vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AssetMessages.LIST_SUCCESS
                                : create ? vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AssetMessages.CREATE_SUCCESS
                                : method == io.swagger.v3.oas.models.PathItem.HttpMethod.PUT
                                    ? vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AssetMessages.UPDATE_SUCCESS
                                    : vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AssetMessages.DETAIL_SUCCESS;
                        addSuccessExample(operation, create ? "201" : "200",
                                Map.of("status", create ? 201 : 200, "message", message, "data", exampleData));
                    });
                }
                if (vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.HostAccountRoutes.matches(path)
                        && item.getPatch() != null) {
                    item.getPatch().setSecurity(List.of(new SecurityRequirement().addList("accessCookie").addList("csrfHeader")));
                    item.getPatch().getResponses().get("403").setDescription(
                            vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.HostAccountMessages.FORBIDDEN + "; "
                                    + vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AuthMessages.CSRF_INVALID);
                }
            });
            var refresh = api.getPaths() == null ? null : api.getPaths().get("/api/v1/auth/refresh");
            if (refresh != null && refresh.getPost() != null) refresh.getPost().setSecurity(List.of(
                    new SecurityRequirement().addList("refreshCookie").addList("csrfHeader")));
            var profile = api.getPaths() == null ? null : api.getPaths().get("/api/v1/profile");
            if (profile != null && profile.getPatch() != null) {
                profile.getPatch().setSecurity(List.of(new SecurityRequirement().addList("accessCookie").addList("csrfHeader")));
                var form = new io.swagger.v3.oas.models.media.ObjectSchema();
                form.addProperty("profile", new io.swagger.v3.oas.models.media.Schema<>().$ref("#/components/schemas/ProfileUpdateRequest"));
                form.addProperty("logo", new io.swagger.v3.oas.models.media.StringSchema().format("binary"));
                form.addRequiredItem("profile");
                profile.getPatch().getRequestBody().getContent().addMediaType("multipart/form-data",
                        new io.swagger.v3.oas.models.media.MediaType().schema(form).addEncoding("profile",
                                new io.swagger.v3.oas.models.media.Encoding().contentType("application/json")));
            }
        };
    }

    private static void addSuccessExample(Operation operation, Object example) {
        addSuccessExample(operation, "200", example);
    }

    private static void addPlacementSuccessExample(Operation operation, boolean transfer) {
        var placement = new LinkedHashMap<String, Object>();
        placement.put("placementId", "00000000-0000-0000-0000-000000000004");
        placement.put("assetId", "00000000-0000-0000-0000-000000000001");
        placement.put("roomId", "00000000-0000-0000-0000-000000000005");
        placement.put("roomCode", transfer ? "202" : "101");
        placement.put("roomName", transfer ? "Phòng 202" : "Phòng 101");
        placement.put("fromAt", "2026-11-02T08:00:00Z");
        placement.put("toAt", null);
        placement.put("conditionAtStart", "GOOD");
        int status = transfer ? 200 : 201;
        addSuccessExample(operation, Integer.toString(status), Map.of("status", status,
                "message", transfer ? AssetMessages.TRANSFER_SUCCESS : AssetMessages.ASSIGN_SUCCESS, "data", placement));
    }

    private static void addSuccessExample(Operation operation, String code, Object example) {
        if (operation == null) return;
        var response = operation.getResponses().get(code);
        if (response == null || response.getContent() == null) return;
        response.getContent().values().forEach(content -> content.setExample(example));
    }

    @Bean
    public OpenAPI openAPI(
            @Value("${openapi.service.title}") String title,
            @Value("${openapi.service.version}") String version,
            @Value("${openapi.service.server}") String serverUrl) {
                final String securitySchemeName = "accessCookie";
                return new OpenAPI()
                        .servers(List.of(new Server().url(serverUrl)))
                        .components(
                                new Components()
                                        .addSecuritySchemes(
                                                securitySchemeName,
                                                new SecurityScheme()
                                                        .type(SecurityScheme.Type.APIKEY)
                                                        .in(SecurityScheme.In.COOKIE)
                                                        .name("crm_access")
                                                        .description("JWT HttpOnly được Backend cấp sau đăng nhập")
                                        )
                                        .addSecuritySchemes("refreshCookie", new SecurityScheme().type(SecurityScheme.Type.APIKEY)
                                                .in(SecurityScheme.In.COOKIE).name("crm_refresh"))
                                        .addSecuritySchemes("csrfHeader", new SecurityScheme().type(SecurityScheme.Type.APIKEY)
                                                .in(SecurityScheme.In.HEADER).name("X-CSRF-TOKEN")
                                                .description("Swagger dev tự lấy token khi Execute. Client khác lấy data.token từ GET /api/v1/auth/csrf, lấy lại sau login/logout/OAuth callback"))
                        )
                        .security(List.of(new SecurityRequirement().addList(securitySchemeName)))
                        .info(new Info().title(title)
                                .description("API documents for Backend service")
                                .version(version)
                                .license(new License().name("Apache 2.0").url("https://springdoc.org")));

    }
}
