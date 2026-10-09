package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request;

import lombok.Getter;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.Gender;

import java.io.Serializable;
import java.util.Date;

@Getter
public class UserUpdateRequest implements Serializable {
    private Long id;
    private String firstName;
    private String lastName;
    private Gender gender;
    private Date dob;
    private String username;
    private String email;
    private String phone;
}
