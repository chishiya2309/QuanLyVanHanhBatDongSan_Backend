package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.CancelDepositContractRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.CreateDepositContractRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.DepositContractFilterRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.QuickCreateCustomerRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.UpdateDepositContractRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.AvailableCustomerForDepositResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.AvailableRoomForDepositResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.DepositContractResponse;

import java.util.List;
import java.util.UUID;

public interface DepositContractService {

    DepositContractResponse createDepositContract(CreateDepositContractRequest request);

    DepositContractResponse updateDepositContract(UUID id, UpdateDepositContractRequest request);

    DepositContractResponse cancelDepositContract(UUID id, CancelDepositContractRequest request);

    DepositContractResponse getDepositContractDetail(UUID id);

    Page<DepositContractResponse> searchDepositContracts(DepositContractFilterRequest filter, Pageable pageable);

    List<AvailableRoomForDepositResponse> getAvailableRoomsForDeposit();

    List<AvailableCustomerForDepositResponse> getAvailableCustomersForDeposit();

    AvailableCustomerForDepositResponse quickCreateCustomer(QuickCreateCustomerRequest request);
}

