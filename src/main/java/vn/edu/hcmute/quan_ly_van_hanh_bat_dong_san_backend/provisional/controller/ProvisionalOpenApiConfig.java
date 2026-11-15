package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.provisional.controller;

import io.swagger.v3.oas.models.media.*;
import io.swagger.v3.oas.models.headers.Header;
import io.swagger.v3.oas.models.responses.ApiResponse;
import org.springdoc.core.customizers.GlobalOpenApiCustomizer;
import org.springframework.context.annotation.*;
import java.util.Map;

@Configuration
public class ProvisionalOpenApiConfig {
    @Bean public GlobalOpenApiCustomizer provisionalDocumentation() {
        return api -> {
            if(api.getPaths()==null) return;
            api.getPaths().forEach((path,item)-> {
                if(!path.startsWith("/api/v1/provisional-charges/")) return;
                item.readOperations().forEach(operation-> {
                    Map.of("400","MISSING_CONTEXT_FIELDS","401","INVALID_SESSION","403","ACCESS_DENIED / TENANCY_TERMINATED_OR_MOVED",
                            "404","PERIOD_NOT_FOUND / INVALID_CONTEXT_LINK","409","PERIOD_SEALED_OR_INVOICE_ISSUED / CONTEXT_STALE_CONCURRENCY_CONFLICT",
                            "422","CALCULATION_OR_SOURCE_DATA_INVALID","500","DATA_ACCESS_ERROR / RELOAD_FAILED_KEEPING_STALE")
                        .forEach((status,description)->operation.getResponses().putIfAbsent(status,new ApiResponse().description(description)));
                    if(path.endsWith("/{periodId}")) {
                        operation.getResponses().addApiResponse("304",new ApiResponse().description("Nguồn không đổi; quyền đã được kiểm tra lại")
                                .addHeaderObject("ETag",new Header().schema(new StringSchema())));
                        var ok=operation.getResponses().get("200");
                        if(ok!=null) ok.addHeaderObject("ETag",new Header().schema(new StringSchema()));
                    }
                });
            });
        };
    }
}
