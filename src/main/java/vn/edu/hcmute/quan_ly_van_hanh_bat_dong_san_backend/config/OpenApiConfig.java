package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.info.License;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import io.swagger.v3.oas.models.servers.Server;
import org.springdoc.core.models.GroupedOpenApi;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

import java.util.List;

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

    @Bean public org.springdoc.core.customizers.OpenApiCustomizer authenticationSecurity() {
        return api -> {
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
