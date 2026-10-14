package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service;

import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.Customer;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.Principal;

/**
 * Customer access is limited to its authenticated account, customerId and Host.
 * Implementations recheck account status and never grant access from caller-supplied scope.
 *
 * <p>Deferred until the corresponding entities/value types are implemented.
 * These operations return all of the customer's matching records; invoices must be ISSUED:</p>
 * <pre>{@code
 * List<Room> currentRooms(Principal p);
 * List<RentalContract> contracts(Principal p);
 * List<Invoice> invoices(Principal p);
 * List<Payment> payments(Principal p);
 * List<ChargeQuote> charges(Principal p);
 * }</pre>
 */
public interface CustomerPortalService {
    Customer profile(Principal p);
}
