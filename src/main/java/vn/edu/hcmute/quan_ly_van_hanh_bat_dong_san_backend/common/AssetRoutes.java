package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common;

public final class AssetRoutes {
    public static final String BASE = "/api/v1/assets";

    public static boolean matches(String path) {
        return BASE.equals(path) || path.startsWith(BASE + "/");
    }

    public static String failureMessage(String method, String path) {
        if (!"GET".equals(method)) return AssetMessages.SAVE_FAILURE;
        return BASE.equals(path) ? AssetMessages.LIST_FAILURE : AssetMessages.DETAIL_FAILURE;
    }

    private AssetRoutes() {}
}
