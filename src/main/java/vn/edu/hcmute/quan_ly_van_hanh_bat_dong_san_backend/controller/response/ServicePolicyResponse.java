package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.util.List;

@JsonInclude(JsonInclude.Include.ALWAYS)
public record ServicePolicyResponse(CatalogServiceResponse service, Boolean prorate, boolean methodChangeAllowed,
        List<BuildingServicePolicyResponse> buildingConfigurations) {}
