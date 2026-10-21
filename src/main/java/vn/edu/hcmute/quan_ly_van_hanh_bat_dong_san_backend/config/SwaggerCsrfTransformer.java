package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.config;

import jakarta.servlet.http.HttpServletRequest;
import org.springdoc.core.properties.SwaggerUiConfigProperties;
import org.springdoc.core.properties.SwaggerUiOAuthProperties;
import org.springdoc.core.providers.ObjectMapperProvider;
import org.springdoc.webmvc.ui.SwaggerIndexPageTransformer;
import org.springdoc.webmvc.ui.SwaggerWelcomeCommon;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.resource.ResourceTransformerChain;
import org.springframework.web.servlet.resource.TransformedResource;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

@Component
@Profile("dev")
@ConditionalOnProperty(name = {"springdoc.api-docs.enabled", "springdoc.swagger-ui.enabled"}, matchIfMissing = true)
public class SwaggerCsrfTransformer extends SwaggerIndexPageTransformer {
    private final String interceptor;

    public SwaggerCsrfTransformer(SwaggerUiConfigProperties config, SwaggerUiOAuthProperties oauth,
                                 SwaggerWelcomeCommon welcome, ObjectMapperProvider mapper) throws IOException {
        super(config, oauth, welcome, mapper);
        interceptor = new ClassPathResource("swagger/csrf-interceptor.js").getContentAsString(StandardCharsets.UTF_8);
    }

    @Override
    public Resource transform(HttpServletRequest request, Resource resource, ResourceTransformerChain chain) throws IOException {
        Resource transformed = super.transform(request, resource, chain);
        if (!"swagger-initializer.js".equals(resource.getFilename())) return transformed;
        String initializer = transformed.getContentAsString(StandardCharsets.UTF_8)
                .replace("SwaggerUIBundle({", "SwaggerUIBundle({\n    requestInterceptor: crmCsrfRequestInterceptor,");
        return new TransformedResource(transformed, (interceptor + "\n" + initializer).getBytes(StandardCharsets.UTF_8));
    }
}
