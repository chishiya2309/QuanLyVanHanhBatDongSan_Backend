package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common;

public final class AssetRoutes {
    public static final String BASE = "/api/v1/assets";

    public static boolean matches(String path) {
        return BASE.equals(path) || path.startsWith(BASE + "/");
    }

    public static String failureMessage(String method, String path) {
        if ("GET".equals(method) && path.matches(BASE + "/[^/]+/history")) return AssetMessages.HISTORY_FAILURE;
        if ("POST".equals(method) && path.matches(BASE + "/[^/]+/placements")) return AssetMessages.ASSIGN_FAILURE;
        if ("POST".equals(method) && path.matches(BASE + "/[^/]+/transfers")) return AssetMessages.TRANSFER_FAILURE;
        if (!"GET".equals(method)) return AssetMessages.SAVE_FAILURE;
        return BASE.equals(path) ? AssetMessages.LIST_FAILURE : AssetMessages.DETAIL_FAILURE;
    }

    private AssetRoutes() {}
}
