package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request;

import lombok.Getter;

import java.io.Serializable;

@Getter
public class UserPasswordRequest implements Serializable {
    private Long id;
    private String password;
    private String confirmPassword;
}
