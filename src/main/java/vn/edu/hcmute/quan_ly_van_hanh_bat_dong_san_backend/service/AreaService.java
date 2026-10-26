package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service;

import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.CreateAreaRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.UpdateAreaRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.AreaResponse;

import java.util.List;
import java.util.UUID;

public interface AreaService {

    List<AreaResponse> getAreasByCurrentHost();

    AreaResponse createArea(CreateAreaRequest request);

    AreaResponse updateArea(UUID id, UpdateAreaRequest request);

    void deactivateArea(UUID id);

    void reactivateArea(UUID id);
}
