package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common;

public final class CatalogRoutes {
    public static final String BASE = "/api/v1/services";
    public static boolean matches(String path) { return BASE.equals(path) || path.startsWith(BASE + "/"); }
    public static String failureMessage(String method, String path) {
        if (isPolicy(path)) return "GET".equals(method) ? PolicyMessages.GET_FAILURE : PolicyMessages.SAVE_FAILURE;
        if ("GET".equals(method)) return BASE.equals(path) ? CatalogMessages.LIST_FAILURE : CatalogMessages.DETAIL_FAILURE;
        if ("POST".equals(method)) return CatalogMessages.CREATE_FAILURE;
        return "PATCH".equals(method) ? CatalogMessages.STATUS_FAILURE : CatalogMessages.UPDATE_FAILURE;
    }
    public static boolean isPolicy(String path) { return matches(path) && path.endsWith("/policy"); }
    private CatalogRoutes() {}
}
