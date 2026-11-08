package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.auth;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.core.env.MapPropertySource;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.config.SwaggerCsrfTransformer;

import java.util.List;
import java.util.Map;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "spring.profiles.active=dev,isolated-test",
        "spring.datasource.url=jdbc:h2:mem:swagger-csrf;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa", "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop", "spring.jpa.show-sql=false", "spring.flyway.enabled=false",
        "app.auth.private-key-location=classpath:keys/test-private.pem",
        "app.auth.public-key-location=classpath:keys/test-public.pem",
        "app.auth.secure-cookies=false", "app.auth.google-enabled=false"
})
@AutoConfigureMockMvc
class SwaggerCsrfTest {
    @Autowired MockMvc mvc;

    @Test void customerDocumentsRequireCookieAndCsrfInTheSameSecurityObject() throws Exception {
        var docs=mvc.perform(get("/v3/api-docs/backend-service")).andExpect(status().isOk());
        for(var path:List.of("/api/v1/customers","/api/v1/customers/{customerId}",
                "/api/v1/customers/{customerId}/vehicles","/api/v1/customers/{customerId}/vehicles/{vehicleId}")) {
            String base="$.paths['"+path+"']";
            String write=path.endsWith("}")?"put":"post";
            docs.andExpect(jsonPath(base+".get.security[0].accessCookie").isArray())
                    .andExpect(jsonPath(base+".get.security[0].csrfHeader").doesNotExist())
                    .andExpect(jsonPath(base+"."+write+".security[0].accessCookie").isArray())
                    .andExpect(jsonPath(base+"."+write+".security[0].csrfHeader").isArray());
        }
    }

    @Test void policyDocumentsPartialFieldsAndCookieCsrfTogether() throws Exception {
        var docs = mvc.perform(get("/v3/api-docs/backend-service")).andExpect(status().isOk());
        var path = "$.paths['/api/v1/services/{serviceId}/policy']";
        for (var method : List.of("get", "patch")) {
            docs.andExpect(jsonPath(path + "." + method + ".security[0].accessCookie").isArray());
            for (var status : List.of("200","400","401","403","404","500"))
                docs.andExpect(jsonPath(path + "." + method + ".responses['" + status + "']").exists());
        }
        docs.andExpect(jsonPath(path + ".patch.security[0].csrfHeader").isArray())
                .andExpect(jsonPath(path + ".patch.responses['409']").exists())
                .andExpect(jsonPath(path + ".get.security[0].csrfHeader").doesNotExist())
                .andExpect(jsonPath("$.components.schemas.UpdateServicePolicyRequest.required").value(org.hamcrest.Matchers.contains("version")))
                .andExpect(jsonPath("$.components.schemas.UpdateServicePolicyRequest.properties.supplied").doesNotExist())
                .andExpect(jsonPath("$.components.schemas.UpdateServicePolicyRequest.properties.buildings.minItems").value(1))
                .andExpect(jsonPath("$.components.schemas.ServicePolicyResponse.properties.buildingConfigurations.type").value("array"));
    }

    @Test void serviceCatalogDocumentsRequiredInputsAndCookieCsrfTogether() throws Exception {
        var docs = mvc.perform(get("/v3/api-docs/backend-service")).andExpect(status().isOk());
        for (String endpoint : List.of("/api/v1/services.get", "/api/v1/services.post", "/api/v1/services/{serviceId}.get",
                "/api/v1/services/{serviceId}.put", "/api/v1/services/{serviceId}/status.patch")) {
            int split = endpoint.lastIndexOf('.');
            String method = endpoint.substring(split + 1);
            String operation = "$.paths['" + endpoint.substring(0, split) + "']." + method;
            docs.andExpect(jsonPath(operation + ".security[0].accessCookie").isArray());
            for (var code : List.of("400", "401", "403", "404", "500"))
                docs.andExpect(jsonPath(operation + ".responses['" + code + "']").exists());
            if (method.equals("get")) docs.andExpect(jsonPath(operation + ".security[0].csrfHeader").doesNotExist());
            else docs.andExpect(jsonPath(operation + ".security[0].csrfHeader").isArray());
        }
        docs.andExpect(jsonPath("$.components.schemas.CreateCatalogServiceRequest.required").value(org.hamcrest.Matchers.hasItems("name", "unit", "method", "defaultPrice")))
                .andExpect(jsonPath("$.components.schemas.UpdateCatalogServiceRequest.required").value(org.hamcrest.Matchers.hasItems("name", "unit", "defaultPrice", "version")))
                .andExpect(jsonPath("$.components.schemas.ChangeCatalogServiceStatusRequest.required").value(org.hamcrest.Matchers.hasItems("active", "version")))
                .andExpect(jsonPath("$.components.schemas.UpdateCatalogServiceRequest.properties.method").doesNotExist())
                .andExpect(jsonPath("$.components.schemas.CatalogServiceResponse.properties.pricingStatus").exists());
    }

    @Test void googleOnboardingDocumentsBrowserContextAndOnlyEditableRequestFields() throws Exception {
        var docs = mvc.perform(get("/v3/api-docs/backend-service")).andExpect(status().isOk());
        docs.andExpect(jsonPath("$.paths['/api/v1/auth/google/onboarding'].get.security").isEmpty());
        for (String action : List.of("register", "set-password", "cancel")) {
            docs.andExpect(jsonPath("$.paths['/api/v1/auth/google/" + action + "'].post.security[0].csrfHeader").isArray());
        }
        for (String schema : List.of("GoogleRegisterRequest", "GooglePasswordRequest")) {
            String properties = "$.components.schemas." + schema + ".properties";
            docs.andExpect(jsonPath(properties + ".flowId").exists())
                    .andExpect(jsonPath(properties + ".password.writeOnly").value(true))
                    .andExpect(jsonPath(properties + ".confirmPassword.writeOnly").value(true))
                    .andExpect(jsonPath(properties + ".email").doesNotExist())
                    .andExpect(jsonPath(properties + ".providerSubject").doesNotExist())
                    .andExpect(jsonPath(properties + ".role").doesNotExist());
        }
        docs.andExpect(jsonPath("$.paths['/api/v1/auth/google/link'].post.deprecated").value(true));
    }

    @Test void placementApiDocumentsCookieCsrfConflictsAndIndependentHistorySchemas() throws Exception {
        var docs = mvc.perform(get("/v3/api-docs/backend-service")).andExpect(status().isOk());
        for (String suffix : List.of("placements", "transfers", "history")) {
            boolean read = suffix.equals("history");
            String operation = "$.paths['/api/v1/assets/{assetId}/" + suffix + "']." + (read ? "get" : "post");
            docs.andExpect(jsonPath(operation + ".security[0].accessCookie").isArray());
            for (String code : List.of("400", "401", "403", "404", "500"))
                docs.andExpect(jsonPath(operation + ".responses['" + code + "']").exists());
            docs.andExpect(jsonPath(operation + ".responses['" + (suffix.equals("placements") ? "201" : "200") + "']").exists());
            if (read) docs.andExpect(jsonPath(operation + ".security[0].csrfHeader").doesNotExist());
            else docs.andExpect(jsonPath(operation + ".security[0].csrfHeader").isArray())
                    .andExpect(jsonPath(operation + ".responses['409']").exists());
        }
        docs.andExpect(jsonPath("$.components.schemas.AssetResponse.properties.currentPlacement").exists())
                .andExpect(jsonPath("$.components.schemas.TransferAssetRequest.required").value(org.hamcrest.Matchers.hasItem("sourcePlacementId")))
                .andExpect(jsonPath("$.components.schemas.AssetHistoryResponse.properties.locationHistory.type").value("array"))
                .andExpect(jsonPath("$.components.schemas.AssetHistoryResponse.properties.conditionHistory.type").value("array"))
                .andExpect(jsonPath("$.components.schemas.AssetConditionHistoryItemResponse.properties.placementId").exists());
        var document = new tools.jackson.databind.ObjectMapper().readTree(docs.andReturn().getResponse().getContentAsString());
        for (String suffix : List.of("placements", "transfers", "history")) {
            String status = suffix.equals("placements") ? "201" : "200";
            var content = document.get("paths").get("/api/v1/assets/{assetId}/" + suffix)
                    .get(suffix.equals("history") ? "get" : "post").get("responses").get(status).get("content");
            var example = content.get(content.propertyNames().iterator().next()).get("example");
            assertEquals(Integer.parseInt(status), example.get("status").asInt());
            if (suffix.equals("history")) {
                assertEquals(0, example.get("data").get("locationHistory").size());
                assertEquals(0, example.get("data").get("conditionHistory").size());
            } else assertEquals("GOOD", example.get("data").get("conditionAtStart").asText());
        }
    }

    @Test void assetsDocumentFiveEndpointsPaginationAndCookieCsrfTogether() throws Exception {
        var docs = mvc.perform(get("/v3/api-docs/backend-service")).andExpect(status().isOk());
        for (String endpoint : List.of("/api/v1/assets.get", "/api/v1/assets/{assetId}.get",
                "/api/v1/assets.post", "/api/v1/assets/{assetId}.put", "/api/v1/assets/{assetId}/condition-records.post")) {
            int split = endpoint.lastIndexOf('.');
            String path = endpoint.substring(0, split), method = endpoint.substring(split + 1);
            String operation = "$.paths['" + path + "']." + method;
            docs.andExpect(jsonPath(operation + ".security[0].accessCookie").isArray())
                    .andExpect(jsonPath(operation + ".responses['400']").exists())
                    .andExpect(jsonPath(operation + ".responses['401']").exists())
                    .andExpect(jsonPath(operation + ".responses['403']").exists())
                    .andExpect(jsonPath(operation + ".responses['500']").exists())
                    .andExpect(jsonPath(operation + ".responses['" + (method.equals("post") ? "201" : "200") + "']").exists());
            if (method.equals("get")) docs.andExpect(jsonPath(operation + ".security[0].csrfHeader").doesNotExist());
            else docs.andExpect(jsonPath(operation + ".security[0].csrfHeader").isArray())
                    .andExpect(jsonPath(operation + ".security.length()").value(1));
        }
        docs.andExpect(jsonPath("$.paths['/api/v1/assets'].get.parameters.length()").value(3))
                .andExpect(jsonPath("$.components.schemas.CreateAssetRequest.properties.purchaseValue").exists())
                .andExpect(jsonPath("$.components.schemas.AssetResponse.properties.condition").exists());
    }

    @Test void hostAccountDocumentsFourSecuredEndpointsWithoutRequestBodies() throws Exception {
        String base = "/api/v1/admin/host-accounts";
        var docs = mvc.perform(get("/v3/api-docs/backend-service")).andExpect(status().isOk());
        for (String endpoint : List.of(base + ".get", base + "/{accountId}.get",
                base + "/{accountId}/lock.patch", base + "/{accountId}/unlock.patch")) {
            int split = endpoint.lastIndexOf('.');
            String path = endpoint.substring(0, split), method = endpoint.substring(split + 1);
            docs.andExpect(jsonPath("$.paths['" + path + "']." + method + ".security[0].accessCookie").isArray())
                    .andExpect(jsonPath("$.paths['" + path + "']." + method + ".requestBody").doesNotExist())
                    .andExpect(jsonPath("$.paths['" + path + "']." + method + ".responses['200']").exists())
                    .andExpect(jsonPath("$.paths['" + path + "']." + method + ".responses['401']").exists())
                    .andExpect(jsonPath("$.paths['" + path + "']." + method + ".responses['403']").exists())
                    .andExpect(jsonPath("$.paths['" + path + "']." + method + ".responses['500']").exists());
            if (method.equals("patch"))
                docs.andExpect(jsonPath("$.paths['" + path + "'].patch.security[0].csrfHeader").isArray());
            else docs.andExpect(jsonPath("$.paths['" + path + "'].get.security[0].csrfHeader").doesNotExist());
        }
        docs.andExpect(jsonPath("$.components.schemas.HostAccountDetailResponse.properties.businessEmail.description")
                .value(containsString("Host.businessEmail")));
    }

    @Test void personalProfileDocumentsBothPatchFormatsAndRequiresCookieAndCsrfTogether() throws Exception {
        mvc.perform(get("/v3/api-docs/backend-service")).andExpect(status().isOk())
                .andExpect(jsonPath("$.paths['/api/v1/profile'].get").exists())
                .andExpect(jsonPath("$.paths['/api/v1/profile'].patch.requestBody.content['application/json']").exists())
                .andExpect(jsonPath("$.paths['/api/v1/profile'].patch.requestBody.content['multipart/form-data']").exists())
                .andExpect(jsonPath("$.paths['/api/v1/profile'].patch.security[0].accessCookie").isArray())
                .andExpect(jsonPath("$.paths['/api/v1/profile'].patch.security[0].csrfHeader").isArray())
                .andExpect(jsonPath("$.paths['/api/v1/profile'].patch.responses['404'].description").value("Không tìm thấy thông tin hồ sơ"));
    }

    @Test void logoutDocumentsCsrfIdempotencyAndUc03ResponsesWithoutARequestBody() throws Exception {
        mvc.perform(get("/v3/api-docs/backend-service")).andExpect(status().isOk())
                .andExpect(jsonPath("$.paths['/api/v1/auth/logout'].post.description").value(containsString("UC03 / FC-01-03")))
                .andExpect(jsonPath("$.paths['/api/v1/auth/logout'].post.security[0].csrfHeader").isArray())
                .andExpect(jsonPath("$.paths['/api/v1/auth/logout'].post.requestBody").doesNotExist())
                .andExpect(jsonPath("$.paths['/api/v1/auth/logout'].post.responses['200'].description").value("Đăng xuất thành công"))
                .andExpect(jsonPath("$.paths['/api/v1/auth/logout'].post.responses['403']").exists())
                .andExpect(jsonPath("$.paths['/api/v1/auth/logout'].post.responses['500'].description")
                        .value("Đăng xuất không thành công. Vui lòng thử lại sau"))
                .andExpect(jsonPath("$.paths['/api/v1/auth/logout'].post.responses['500'].content['application/json']").exists());
    }

    @Test void swaggerInitializerInstallsInterceptorAndPreservesSpringdocConfiguration() throws Exception {
        mvc.perform(get("/swagger-ui/swagger-initializer.js")).andExpect(status().isOk())
                .andExpect(content().string(containsString("requestInterceptor: crmCsrfRequestInterceptor")))
                .andExpect(content().string(containsString("async function crmCsrfRequestInterceptor")))
                .andExpect(content().string(containsString("/v3/api-docs/swagger-config")));
        mvc.perform(get("/v3/api-docs/backend-service")).andExpect(status().isOk())
                .andExpect(jsonPath("$.paths['/api/v1/auth/login'].post.security[0].csrfHeader").isArray());
    }

    @Test void swaggerCookieHandshakeReachesLoginWhileMissingCsrfRemainsForbidden() throws Exception {
        mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isForbidden());
        mvc.perform(CsrfTestClient.protect(mvc, post("/api/v1/auth/login"))
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors.loginName").exists())
                .andExpect(jsonPath("$.fieldErrors.password").exists());
    }

    @Test void disablingSwaggerDoesNotRequireSwaggerBeansAtStartup() {
        for (String property : List.of("springdoc.api-docs.enabled", "springdoc.swagger-ui.enabled")) {
            try (var context = new AnnotationConfigApplicationContext()) {
                context.getEnvironment().setActiveProfiles("dev");
                context.getEnvironment().getPropertySources().addFirst(new MapPropertySource("test", Map.of(property, false)));
                context.register(SwaggerCsrfTransformer.class);
                context.refresh();
                assertEquals(0, context.getBeanNamesForType(SwaggerCsrfTransformer.class).length);
            }
        }
    }
}
