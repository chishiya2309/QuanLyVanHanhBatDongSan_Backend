package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request;
public record PatchField<T>(boolean present, T value) {
    public T orElse(T current) { return present ? value : current; }
}
