package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto;

import java.util.UUID;

/** Scope loaded from the resource by the backend, never from an authorization request payload. */
public record ResourceScope(UUID hostId, UUID customerId) {}
