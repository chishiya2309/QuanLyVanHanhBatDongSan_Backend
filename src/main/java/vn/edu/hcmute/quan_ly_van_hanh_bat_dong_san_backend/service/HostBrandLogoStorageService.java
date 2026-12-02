package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service;

import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.HostLogoUploadResponse;

import java.util.UUID;

public interface HostBrandLogoStorageService {
    HostLogoUploadResponse upload(UUID hostId, byte[] content, String contentType, String extension);

    String presign(String objectKey);

    void deleteQuietly(String objectKey);

    boolean isValidManagedKeyForHost(UUID hostId, String objectKey);
}
