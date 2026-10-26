package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.PersonalProfilePatch;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.*;
public interface ProfileTransactionService {
    ProfileSnapshot read(Principal principal);
    ProfileSnapshot update(Principal principal, PersonalProfilePatch patch, String newLogoKey);
    boolean isLogoReferenced(String objectKey);
}
