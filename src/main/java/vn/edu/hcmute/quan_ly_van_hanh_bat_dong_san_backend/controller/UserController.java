package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.swagger.v3.oas.models.links.Link;
import jakarta.validation.constraints.Min;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.Gender;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.UserCreationRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.UserPasswordRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.UserUpdateRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.ResponseEntity;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.UserResponse;

import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/user")
@Tag(name = "User Controller")
public class UserController {
//    @Operation(summary = "Get user list", description = "API retrieve user from db")
//    @GetMapping("/list")
//    // Trong SQL thì page tinh tu 0
//    // Sau nay lam cai response ok hon
//    public ResponseEntity<Long> getList(@RequestParam(required = false) String keyword,
//                                        @RequestParam(defaultValue = "0") int page,
//                                        @RequestParam(defaultValue = "20") int size) {
//        UserResponse userResponse1 = new UserResponse();
//        userResponse1.setId(1L);
//        userResponse1.setUsername("admin");
//        userResponse1.setFirstName("Hưng");
//        userResponse1.setLastName("Lê");
//        userResponse1.setGender(Gender.MALE);
//        userResponse1.setDob(new Date(20050923));
//        userResponse1.setUsername("hungover");
//        userResponse1.setPhone("0347983243");
//        userResponse1.setEmail("hunghaohao@gmail.com");
//
//
//        UserResponse userResponse2 = new UserResponse();
//        userResponse2.setId(2L);
//        userResponse2.setUsername("staff");
//        userResponse2.setFirstName("Phú");
//        userResponse2.setLastName("Lê");
//        userResponse2.setGender(Gender.MALE);
//        userResponse2.setDob(new Date(20050923));
//        userResponse2.setUsername("phule123");
//        userResponse2.setPhone("0347983236");
//        userResponse2.setEmail("casiphule@gmail.com");
//
//        List<UserResponse> userList = List.of(userResponse1, userResponse2);
//
//        Map<String, Object> result = new LinkedHashMap<>();
//        result.put("status", HttpStatus.OK.value());
//        result.put("message", "Get users successfully!");
//        result.put("data", userList);
//
//        return result;
//    }

    @Operation(summary = "Get user detail", description = "API retrieve user detail by ID")
    @GetMapping("/{userId}")
    // Trong SQL thì page tinh tu 0
    // Sau nay lam cai response ok hon
    public Map<String, Object> getUserDetail(@PathVariable @Min(1) Long userId) {
        UserResponse userResponse1 = new UserResponse();
        userResponse1.setId(1L);
        userResponse1.setUsername("admin");
        userResponse1.setFirstName("Hưng");
        userResponse1.setLastName("Lê");
        userResponse1.setGender(Gender.MALE);
        userResponse1.setDob(new Date(20050923));
        userResponse1.setUsername("hungover");
        userResponse1.setPhone("0347983243");
        userResponse1.setEmail("hunghaohao@gmail.com");

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("status", HttpStatus.OK.value());
        result.put("message", "Get user detail successfully!");
        result.put("data", userResponse1);

        return result;
    }

    @Operation(summary = "Create user", description = "API create new user")
    @PostMapping("/add")
    // Trong SQL thì page tinh tu 0
    // Sau nay lam cai response ok hon
    public Map<String, Object> createUser(@RequestBody UserCreationRequest req) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("status", HttpStatus.CREATED.value());
        result.put("message", "Tạo user mới thành công!");
        result.put("data", 3);
        return result;
    }

    @Operation(summary = "Update user", description = "API update user")
    @PutMapping("/upd")
    // Trong SQL thì page tinh tu 0
    // Sau nay lam cai response ok hon
    public Map<String, Object> updateUser(@RequestBody UserUpdateRequest req) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("status", HttpStatus.ACCEPTED.value());
        result.put("message", "Cập nhật user thành công!");
        result.put("data", "");
        return result;
    }

    @Operation(summary = "Change password", description = "API change user's password")
    @PatchMapping("/change-pwd")
    // Trong SQL thì page tinh tu 0
    // Sau nay lam cai response ok hon
    public Map<String, Object> changePassword(@RequestBody UserPasswordRequest req) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("status", HttpStatus.ACCEPTED.value());
        result.put("message", "Đổi mật khẩu thành công!");
        result.put("data", "");
        return result;
    }

    @Operation(summary = "Delete user", description = "API delete user")
    @DeleteMapping("/del/{userId}")
    // Trong SQL thì page tinh tu 0
    // Sau nay lam cai response ok hon
    public Map<String, Object> deletePassword(@PathVariable Long userId) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("status", HttpStatus.RESET_CONTENT.value());
        result.put("message", "Xoá user thành công!");
        result.put("data", "");
        return result;
    }
}
