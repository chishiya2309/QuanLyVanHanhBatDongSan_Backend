package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service;

import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.Customer;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.Vehicle;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.CustomerInfo;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.ScopedQuery;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.VehicleInfo;

import java.util.List;
import java.util.UUID;

/**
 * View 01 customer operations within the authenticated Host scope.
 * Implementations enforce identity uniqueness within that Host, allow repeated
 * customer emails/phones and verify ownership for every customer/vehicle id.
 *
 * <p>Deferred until the rental entities are implemented:</p>
 * <pre>{@code
 * List<RentalContract> activeRentals(UUID customerId);
 * List<RoomTenancy> rentalHistory(UUID customerId);
 * }</pre>
 */
public interface CustomerService {
    /** Creates a profile for the authenticated HOST, without requiring an account. */
    Customer create(CustomerInfo info);

    void update(UUID id, CustomerInfo info);

    /** Creates when info.id is null; otherwise updates that customer's existing vehicle. */
    Vehicle saveVehicle(UUID customerId, VehicleInfo info);

    /** Validates q's scope against the authenticated principal before querying. */
    List<Customer> search(ScopedQuery q);
}
