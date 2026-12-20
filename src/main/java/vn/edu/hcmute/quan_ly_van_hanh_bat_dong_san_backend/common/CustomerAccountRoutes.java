package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common;

import java.util.UUID;

public final class CustomerAccountRoutes {
    public static final String ACCOUNT_SUBPATH = "/account";
    public static final String LOCK_SUBPATH = "/account/lock";
    public static final String UNLOCK_SUBPATH = "/account/unlock";
    public static final String RESET_PASSWORD_SUBPATH = "/account/reset-password";

    public static String accountUri(UUID customerId) {
        return CustomerRoutes.BASE + "/" + customerId + ACCOUNT_SUBPATH;
    }

    public static String lockUri(UUID customerId) {
        return CustomerRoutes.BASE + "/" + customerId + LOCK_SUBPATH;
    }

    public static String unlockUri(UUID customerId) {
        return CustomerRoutes.BASE + "/" + customerId + UNLOCK_SUBPATH;
    }

    public static String resetPasswordUri(UUID customerId) {
        return CustomerRoutes.BASE + "/" + customerId + RESET_PASSWORD_SUBPATH;
    }

    public static boolean isAccountRoute(String path) {
        return CustomerRoutes.matches(path) && path.contains("/account");
    }

    private CustomerAccountRoutes() {}
}
