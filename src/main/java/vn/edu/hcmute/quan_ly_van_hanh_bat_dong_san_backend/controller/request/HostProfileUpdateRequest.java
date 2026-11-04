package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request;
import io.swagger.v3.oas.annotations.media.Schema;
public record HostProfileUpdateRequest(@Schema(type = "string", description = "Không được null hoặc trắng") PatchField<String> businessName,
        @Schema(type = "string", description = "Di động Việt Nam dạng 0… hoặc số quốc tế E.164; lưu E.164; không được null hoặc trắng") PatchField<String> phoneNumber,
        @Schema(type = "string", nullable = true, description = "null để xóa") PatchField<String> officeAddress,
        boolean removeLogo) implements PersonalProfilePatch {}
