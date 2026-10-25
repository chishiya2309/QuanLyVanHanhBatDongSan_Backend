package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller;

import io.swagger.v3.oas.annotations.*;
import io.swagger.v3.oas.annotations.media.*;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.*;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.ErrorResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.PersonalProfileService;
import java.util.*;
import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.ProfileMessages.*;

@RestController
@RequestMapping("/api/v1/profile")
@RequiredArgsConstructor
@Tag(name = "Personal profile", description = "UC04 / FC-01-04, FC-01-05. Chỉ hồ sơ của tài khoản hiện tại; Customer chỉ xem, email chỉ xem.")
@SecurityRequirement(name = "accessCookie")
@ApiResponses({
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Dữ liệu hoặc trường cập nhật không hợp lệ", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = SESSION_INVALID),
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Không có quyền cập nhật hoặc CSRF không hợp lệ"),
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = NOT_FOUND),
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409", description = PHONE_DUPLICATE),
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = "Lỗi lưu hồ sơ hoặc S3")
})
public class PersonalProfileController {
    private final PersonalProfileService profiles;

    @GetMapping
    @Operation(summary = "Xem hồ sơ cá nhân", description = "Admin: họ tên, điện thoại, email. Host: thương hiệu, liên hệ, văn phòng, logo. Customer: thông tin cá nhân và giấy tờ; không có ảnh.")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = VIEW)
    public ApiResponse<PersonalProfileResponse> get(HttpServletResponse response) {
        response.setHeader("Cache-Control", "no-store");
        return new ApiResponse<>(200, VIEW, profiles.getCurrentProfile());
    }

    @PatchMapping(consumes = "application/json")
    @SecurityRequirement(name = "accessCookie") @SecurityRequirement(name = "csrfHeader")
    @Operation(summary = "Cập nhật một phần hồ sơ", description = "Admin: fullName/phoneNumber. Host: businessName/phoneNumber/officeAddress/removeLogo. Trường vắng mặt giữ nguyên, null xóa trường tùy chọn. Email và các định danh không được gửi.")
    @io.swagger.v3.oas.annotations.parameters.RequestBody(content = @Content(mediaType = "application/json", examples = {
            @ExampleObject(name = "Admin", value = "{\"fullName\":\"Nguyễn Văn An\",\"phoneNumber\":null}"),
            @ExampleObject(name = "Host", value = "{\"businessName\":\"Đơn vị A\",\"officeAddress\":null,\"removeLogo\":false}") }))
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = SUCCESS)
    public ApiResponse<PersonalProfileResponse> patch(@RequestBody ProfileUpdateRequest body,
            HttpServletRequest request, HttpServletResponse response) {
        return update(body, null, request, response);
    }

    @PatchMapping(consumes = "multipart/form-data")
    @SecurityRequirement(name = "accessCookie") @SecurityRequirement(name = "csrfHeader")
    @Operation(summary = "Cập nhật hồ sơ Host kèm logo", description = "Part profile: JSON object như PATCH JSON; part logo: JPEG/PNG tối đa 5 MiB mặc định. Không gửi logo cùng removeLogo=true. Bucket S3 riêng tư; trả presigned URL, không lưu URL có chữ ký.")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = SUCCESS)
    public ApiResponse<PersonalProfileResponse> patchMultipart(@RequestPart("profile") ProfileUpdateRequest body,
            @RequestPart(value = "logo", required = false) MultipartFile logo, HttpServletRequest request, HttpServletResponse response) {
        return update(body, logo, request, response);
    }

    private ApiResponse<PersonalProfileResponse> update(ProfileUpdateRequest body, MultipartFile logo,
            HttpServletRequest request, HttpServletResponse response) {
        response.setHeader("Cache-Control", "no-store");
        Map<String, String> targets = new LinkedHashMap<>();
        for (String name : List.of("id", "accountId", "hostId", "customerId", "profileId"))
            if (request.getParameter(name) != null) targets.put(name, request.getParameter(name));
        for (String name : List.of("X-Account-Id", "X-Host-Id", "X-Customer-Id", "X-Profile-Id"))
            if (request.getHeader(name) != null) targets.put(name, request.getHeader(name));
        return new ApiResponse<>(200, SUCCESS, profiles.updateCurrentProfile(body, logo, targets));
    }
}
