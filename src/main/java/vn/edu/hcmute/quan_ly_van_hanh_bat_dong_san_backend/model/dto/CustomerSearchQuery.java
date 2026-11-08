package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto;

/** Scope is derived by the service, never supplied by clients. */
public record CustomerSearchQuery(int page, int size, String q) {}
