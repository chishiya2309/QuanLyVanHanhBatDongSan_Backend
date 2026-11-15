package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.ConvertDepositToRentalRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.CreateRentalContractRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.ExtendRentalContractRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.RentalContractFilterRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.UpdateActiveRentalContractRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.AmendmentResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.AvailableCustomerForDepositResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.AvailableRoomForDepositResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.ExpiringRentalContractResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.RentalContractResponse;

import java.util.List;
import java.util.UUID;

public interface RentalContractService {

    // UC26
    RentalContractResponse convertFromDeposit(UUID depositId, ConvertDepositToRentalRequest request);

    // UC27
    RentalContractResponse createRentalContract(CreateRentalContractRequest request);

    RentalContractResponse updateActiveRentalContract(UUID id, UpdateActiveRentalContractRequest request);

    RentalContractResponse updateDraftRentalContract(UUID id, CreateRentalContractRequest request);

    List<AvailableRoomForDepositResponse> getAvailableRooms();

    List<AvailableCustomerForDepositResponse> getAvailableCustomers();

    // UC28
    RentalContractResponse getRentalContractDetail(UUID id);

    Page<RentalContractResponse> searchRentalContracts(RentalContractFilterRequest filter, Pageable pageable);

    Page<ExpiringRentalContractResponse> getExpiringRentalContracts(int days, Pageable pageable);

    long countExpiringRentalContracts(int days);

    Page<RentalContractResponse> getMyRentalContracts(Pageable pageable);

    // UC29
    RentalContractResponse extendRentalContract(UUID id, ExtendRentalContractRequest request);

    List<AmendmentResponse> getContractAmendments(UUID id);

    // UC30
    RentalContractResponse transferRoom(UUID id, vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.TransferRoomRequest request);

    List<AvailableRoomForDepositResponse> getAvailableRoomsForTransfer(UUID id);

    // UC31
    vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.TerminationRecordResponse terminateRentalContract(
            UUID id, vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.TerminateRentalContractRequest request);

    vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.TerminationRecordResponse getTerminationRecord(UUID id);
}
