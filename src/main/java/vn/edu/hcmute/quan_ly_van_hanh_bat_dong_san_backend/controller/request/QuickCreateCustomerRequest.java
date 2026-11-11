package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.IdentityType;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class QuickCreateCustomerRequest {

    @NotBlank(message = "Họ và tên khách thuê không được để trống")
    @Size(max = 100, message = "Họ và tên tối đa 100 ký tự")
    private String fullName;

    @Size(max = 20, message = "Số điện thoại tối đa 20 ký tự")
    private String phone;

    @Email(message = "Email không đúng định dạng")
    private String email;

    private IdentityType identityType;

    @Size(max = 50, message = "Số định danh/CCCD tối đa 50 ký tự")
    private String identityNo;
}

