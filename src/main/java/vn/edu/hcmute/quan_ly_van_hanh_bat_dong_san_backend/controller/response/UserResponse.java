package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response;

import lombok.Getter;
import lombok.Setter;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.Gender;

import java.io.Serializable;
import java.util.Date;

@Getter
@Setter
public class UserResponse implements Serializable {
    private Long id;
    private String firstName;
    private String lastName;
    private Gender gender;
    private Date dob;
    private String username;
    private String email;
    private String phone;
}
