package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.VehicleType;

import java.util.UUID;

/** A null id creates a new vehicle; a supplied id selects an existing vehicle. */
public record VehicleInfo(
        UUID id,
        @NotNull VehicleType type,
        @NotBlank String plateNumber,
        String note
) {
}
