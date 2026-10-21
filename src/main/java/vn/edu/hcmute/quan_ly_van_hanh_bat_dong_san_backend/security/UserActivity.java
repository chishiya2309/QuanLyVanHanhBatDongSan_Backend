package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.security;

import java.lang.annotation.*;

/** Opt in only for user-driven business operations; never annotate background polling. */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface UserActivity {}
