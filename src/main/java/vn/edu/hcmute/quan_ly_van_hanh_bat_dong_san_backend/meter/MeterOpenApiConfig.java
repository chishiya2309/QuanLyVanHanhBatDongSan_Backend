package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.meter;

import io.swagger.v3.oas.models.PathItem;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.responses.ApiResponse;
import org.springdoc.core.customizers.GlobalOpenApiCustomizer;
import org.springframework.context.annotation.*;
import java.util.*;

@Configuration
public class MeterOpenApiConfig {
    @Bean public GlobalOpenApiCustomizer meterApiDocumentation() {
        return api->{
            if(api.getPaths()==null) return;
            api.getPaths().forEach((path,item)->{
                if(!path.startsWith("/api/v1/meter-readings")&&!path.equals("/api/v1/billing-periods")) return;
                item.readOperationsMap().forEach((method,op)->{
                    var security=new SecurityRequirement().addList("accessCookie");
                    if(method!=PathItem.HttpMethod.GET) security.addList("csrfHeader");
                    op.setSecurity(List.of(security));
                    Map.of("400","Thiếu bối cảnh hoặc dữ liệu không hợp lệ","401","Phiên không hợp lệ","403","Sai quyền hoặc CSRF",
                            "404","Không tìm thấy trong phạm vi Host","409","Dữ liệu cũ, bản ghi trùng, nguồn thiếu hoặc kỳ bị khóa","500","Không thể tải/lưu; kết quả commit có thể cần đối chiếu")
                        .forEach((code,description)->op.getResponses().putIfAbsent(code,new ApiResponse().description(description)));
                });
            });
        };
    }
}
