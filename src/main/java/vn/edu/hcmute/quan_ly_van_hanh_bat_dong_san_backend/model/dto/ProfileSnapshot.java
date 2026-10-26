package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.PersonalProfileResponse;
import java.util.UUID;
public record ProfileSnapshot(UUID profileId, PersonalProfileResponse data, String logoObjectKey) {}
