package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.ConvertDepositToRentalRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.CreateRentalContractRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.RentalContractFilterRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.UpdateActiveRentalContractRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.AvailableCustomerForDepositResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.AvailableRoomForDepositResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.RentalContractResponse;

import java.util.List;
import java.util.UUID;

public interface RentalContractService {

    // UC26
    RentalContractResponse convertFromDeposit(UUID depositId, ConvertDepositToRentalRequest request);

    RentalContractResponse getRentalContractDetail(UUID id);

    // UC27
    RentalContractResponse createRentalContract(CreateRentalContractRequest request);

    RentalContractResponse updateActiveRentalContract(UUID id, UpdateActiveRentalContractRequest request);

    RentalContractResponse updateDraftRentalContract(UUID id, CreateRentalContractRequest request);

    List<AvailableRoomForDepositResponse> getAvailableRooms();

    List<AvailableCustomerForDepositResponse> getAvailableCustomers();

    Page<RentalContractResponse> searchRentalContracts(RentalContractFilterRequest filter, Pageable pageable);
}
