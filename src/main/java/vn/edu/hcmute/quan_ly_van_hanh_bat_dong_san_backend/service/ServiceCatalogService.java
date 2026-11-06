package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service;

import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.CatalogServiceResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.CatalogRate;
import java.time.Instant;
import java.util.*;

public interface ServiceCatalogService {
    List<CatalogServiceResponse> list();
    CatalogServiceResponse get(UUID serviceId);
    CatalogServiceResponse create(CreateCatalogServiceRequest request);
    CatalogServiceResponse update(UUID serviceId, UpdateCatalogServiceRequest request);
    CatalogServiceResponse changeStatus(UUID serviceId, ChangeCatalogServiceStatusRequest request);
    CatalogRate resolveRateAt(UUID serviceId, Instant basisAt);
}
