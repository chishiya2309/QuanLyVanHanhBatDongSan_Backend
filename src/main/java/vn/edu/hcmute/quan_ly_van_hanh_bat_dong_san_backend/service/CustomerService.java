package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service;

import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.CustomerSearchQuery;
import java.util.UUID;

public interface CustomerService {
    PageResponse<CustomerResponse> list(CustomerSearchQuery query);
    CustomerResponse get(UUID customerId);
    CustomerResponse create(CreateCustomerRequest request);
    CustomerResponse update(UUID customerId, UpdateCustomerRequest request);
    CustomerVehiclesResponse listVehicles(UUID customerId);
    VehicleResponse getVehicle(UUID customerId, UUID vehicleId);
    VehicleResponse createVehicle(UUID customerId, CreateCustomerVehicleRequest request);
    VehicleResponse updateVehicle(UUID customerId, UUID vehicleId, UpdateCustomerVehicleRequest request);
}
