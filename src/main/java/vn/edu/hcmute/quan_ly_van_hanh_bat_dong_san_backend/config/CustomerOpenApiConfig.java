package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.PathItem;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springdoc.core.customizers.GlobalOpenApiCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.CustomerRoutes;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.security.AuthCookies;
import java.util.LinkedHashMap;
import java.util.List;

@Configuration
public class CustomerOpenApiConfig {
    @Bean public GlobalOpenApiCustomizer customerApiSecurity() {
        return api -> {
            if (api.getPaths() == null || api.getPaths().keySet().stream().noneMatch(CustomerRoutes::matches)) return;
            if (api.getComponents() == null) api.setComponents(new Components());
            var components = api.getComponents();
            if (components.getSecuritySchemes() == null) components.setSecuritySchemes(new LinkedHashMap<>());
            components.getSecuritySchemes().putIfAbsent("accessCookie", new SecurityScheme().type(SecurityScheme.Type.APIKEY)
                    .in(SecurityScheme.In.COOKIE).name(AuthCookies.ACCESS));
            components.getSecuritySchemes().putIfAbsent("csrfHeader", new SecurityScheme().type(SecurityScheme.Type.APIKEY)
                    .in(SecurityScheme.In.HEADER).name("X-CSRF-TOKEN"));
            api.getPaths().forEach((path, item) -> {
                if (!CustomerRoutes.matches(path)) return;
                item.readOperationsMap().forEach((method, operation) -> {
                    var security = new SecurityRequirement().addList("accessCookie");
                    if (method != PathItem.HttpMethod.GET) security.addList("csrfHeader");
                    // Both keys in one object mean AND, unlike separate annotation entries (OR).
                    operation.setSecurity(List.of(security));
                });
            });
        };
    }
}
