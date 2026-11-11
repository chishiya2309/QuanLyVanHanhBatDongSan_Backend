package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request;

import lombok.Getter;
import lombok.Setter;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.DepositStatus;

import java.util.UUID;

@Getter
@Setter
public class DepositContractFilterRequest {
    private String keyword;
    private DepositStatus status;
    private UUID roomId;
    private Integer page = 0;
    private Integer size = 20;
}

