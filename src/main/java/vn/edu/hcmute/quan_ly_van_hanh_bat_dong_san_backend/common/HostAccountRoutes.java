package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common;

public final class HostAccountRoutes {
    public static final String BASE = "/api/v1/admin/host-accounts";

    private HostAccountRoutes() {}

    public static boolean matches(String path) {
        return BASE.equals(path) || path.startsWith(BASE + "/");
    }

    public static String failureMessage(String path) {
        if (BASE.equals(path) || (BASE + "/").equals(path)) return HostAccountMessages.LIST_FAILURE;
        if (path.endsWith("/lock")) return HostAccountMessages.LOCK_FAILURE;
        if (path.endsWith("/unlock")) return HostAccountMessages.UNLOCK_FAILURE;
        return HostAccountMessages.DETAIL_FAILURE;
    }
}
