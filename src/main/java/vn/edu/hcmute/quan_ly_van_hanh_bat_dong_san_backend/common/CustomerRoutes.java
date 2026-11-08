package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common;

public final class CustomerRoutes {
    public static final String BASE = "/api/v1/customers";
    public static boolean matches(String path) { return BASE.equals(path) || path.startsWith(BASE + "/"); }
    public static boolean vehicle(String path) { return path.startsWith(BASE + "/") && path.contains("/vehicles"); }
    public static String failureMessage(String method, String path) {
        if (vehicle(path)) {
            if ("POST".equals(method)) return CustomerMessages.VEHICLE_CREATE_FAILURE;
            if ("PUT".equals(method)) return CustomerMessages.VEHICLE_UPDATE_FAILURE;
            return path.endsWith("/vehicles") ? CustomerMessages.VEHICLES_FAILURE : CustomerMessages.VEHICLE_FAILURE;
        }
        if ("POST".equals(method)) return CustomerMessages.CREATE_FAILURE;
        if ("PUT".equals(method)) return CustomerMessages.UPDATE_FAILURE;
        return BASE.equals(path) ? CustomerMessages.LIST_FAILURE : CustomerMessages.DETAIL_FAILURE;
    }
    private CustomerRoutes() {}
}
