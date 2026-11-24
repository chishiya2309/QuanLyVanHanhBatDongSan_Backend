package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto;

import java.util.UUID;

public record CustomerLookupQuery(int page, int size, String q, UUID roomId, Mode mode) {
    public enum Mode { ALL, CURRENT }
}
