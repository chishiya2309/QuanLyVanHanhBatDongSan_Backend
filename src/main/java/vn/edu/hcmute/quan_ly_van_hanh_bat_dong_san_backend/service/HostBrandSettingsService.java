package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service;

import org.springframework.web.multipart.MultipartFile;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.UpdateHostBrandRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.HostBrandResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.HostLogoUploadResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.SessionIdentity;

public interface HostBrandSettingsService {
    HostBrandResponse getBrand(SessionIdentity identity);

    HostLogoUploadResponse uploadLogo(SessionIdentity identity, MultipartFile file);

    HostBrandResponse updateBrand(SessionIdentity identity, UpdateHostBrandRequest request);
}
