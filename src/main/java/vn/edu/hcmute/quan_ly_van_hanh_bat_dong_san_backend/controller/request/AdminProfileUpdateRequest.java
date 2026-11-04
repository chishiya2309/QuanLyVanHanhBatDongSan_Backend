package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request;
import io.swagger.v3.oas.annotations.media.Schema;
public record AdminProfileUpdateRequest(@Schema(type = "string", description = "Bỏ qua để giữ nguyên; không được null hoặc trắng") PatchField<String> fullName,
        @Schema(type = "string", nullable = true, description = "Di động Việt Nam dạng 0… hoặc số quốc tế E.164; lưu E.164; null để xóa") PatchField<String> phoneNumber) implements PersonalProfilePatch {}
