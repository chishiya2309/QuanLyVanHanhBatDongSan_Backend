package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto;

import lombok.Builder;

import java.io.Serializable;

@Builder
public record ContractParties(
        String hostName,
        String hostAddress,
        String customerName,
        String identityNo,
        String phone
) implements Serializable {
}

