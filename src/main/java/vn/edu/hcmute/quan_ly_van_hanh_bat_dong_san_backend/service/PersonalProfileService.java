package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.ProfileUpdateRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.PersonalProfileResponse;
import org.springframework.web.multipart.MultipartFile;
import java.util.Map;
public interface PersonalProfileService {
    PersonalProfileResponse getCurrentProfile();
    PersonalProfileResponse updateCurrentProfile(ProfileUpdateRequest request, MultipartFile logo, Map<String, String> targets);
}
