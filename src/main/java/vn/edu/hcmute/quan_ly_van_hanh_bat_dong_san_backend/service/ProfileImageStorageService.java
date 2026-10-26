package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.ValidatedProfileImage;
import java.util.UUID;
public interface ProfileImageStorageService {
    String upload(UUID hostId, ValidatedProfileImage image);
    String presign(String objectKey);
    void deleteUnreferenced(String objectKey);
}
