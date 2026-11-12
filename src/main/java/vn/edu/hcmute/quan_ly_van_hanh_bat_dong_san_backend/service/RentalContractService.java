package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service;

import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.ConvertDepositToRentalRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.RentalContractResponse;

import java.util.UUID;

public interface RentalContractService {

    RentalContractResponse convertFromDeposit(UUID depositId, ConvertDepositToRentalRequest request);

    RentalContractResponse getRentalContractDetail(UUID id);
}

