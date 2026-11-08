package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.CustomerFailure;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.security.CustomerHostAccess;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.CustomerService;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.validation.CustomerInputValidator;
import java.time.Clock;
import java.util.*;
import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.CustomerMessages.*;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
public class CustomerServiceImpl implements CustomerService {
    private final CustomerRepository customers;
    private final VehicleRepository vehicles;
    private final AuthSessionRepository sessions;
    private final CustomerInputValidator input;
    private final Clock clock;

    @Override public PageResponse<CustomerResponse> list(CustomerSearchQuery query) {
        UUID hostId = currentHost().getId();
        query = input.search(query);
        String pattern = query.q() == null ? null : "%" + query.q().toLowerCase(Locale.ROOT)
                .replace("!", "!!").replace("%", "!%").replace("_", "!_") + "%";
        var pageable = PageRequest.of(query.page(), query.size(), Sort.by("fullName", "id"));
        if (pageable.getOffset() >= Integer.MAX_VALUE) {
            long total = customers.countSearch(hostId, pattern);
            var content = pageable.getOffset() >= total ? List.<Customer>of()
                    : customers.largeOffsetWindow(hostId, pattern, query.size(), pageable.getOffset());
            int totalPages = (int) Math.min(Integer.MAX_VALUE,
                    total / query.size() + (total % query.size() == 0 ? 0 : 1));
            // SliceImpl.hasNext() overflows at page=Integer.MAX_VALUE; calculate in long.
            return new PageResponse<>(content.stream().map(CustomerResponse::from).toList(), query.page(), query.size(),
                    total, totalPages, query.page() == 0, (long) query.page() + 1 >= totalPages);
        }
        return PageResponse.from(customers.search(hostId, pattern, pageable).map(CustomerResponse::from));
    }
    @Override public CustomerResponse get(UUID customerId) {
        return CustomerResponse.from(find(customerId, currentHost().getId(), false));
    }
    @Override @Transactional(rollbackFor = Exception.class, isolation = Isolation.READ_COMMITTED)
    public CustomerResponse create(CreateCustomerRequest request) {
        Host host = currentHost();
        if (request == null) throw CustomerFailure.validation(Map.of());
        var info = input.profile(request.info());
        uniqueIdentity(host.getId(), null, info);
        return CustomerResponse.from(customers.saveAndFlush(new Customer(host, info)));
    }
    @Override @Transactional(rollbackFor = Exception.class, isolation = Isolation.READ_COMMITTED)
    public CustomerResponse update(UUID customerId, UpdateCustomerRequest request) {
        var customer = lock(customerId, currentHost().getId(), false);
        if (request == null) throw CustomerFailure.validation(Map.of());
        checkVersion(customer.getVersion(), request.version(), "version", STALE);
        var info = input.profile(request.info());
        uniqueIdentity(customer.getHost().getId(), customerId, info);
        customer.update(info);
        customers.flush();
        return CustomerResponse.from(customer);
    }
    @Override public CustomerVehiclesResponse listVehicles(UUID customerId) {
        UUID hostId = currentHost().getId();
        var customer = find(customerId, hostId, false);
        return new CustomerVehiclesResponse(customerId, customer.getVersion(), vehicles.listScoped(customerId, hostId)
                .stream().map(v -> VehicleResponse.from(v, customer.getVersion())).toList());
    }
    @Override public VehicleResponse getVehicle(UUID customerId, UUID vehicleId) {
        UUID hostId = currentHost().getId();
        var customer = find(customerId, hostId, true);
        CustomerInputValidator.id(vehicleId, "vehicleId");
        var vehicle = vehicles.findByIdAndCustomerIdAndCustomerHostId(vehicleId, customerId, hostId)
                .orElseThrow(() -> new CustomerFailure(HttpStatus.NOT_FOUND, VEHICLE_NOT_FOUND));
        return VehicleResponse.from(vehicle, customer.getVersion());
    }
    @Override @Transactional(rollbackFor = Exception.class, isolation = Isolation.READ_COMMITTED)
    public VehicleResponse createVehicle(UUID customerId, CreateCustomerVehicleRequest request) {
        UUID hostId = currentHost().getId();
        var customer = lock(customerId, hostId, false);
        if (request == null) throw CustomerFailure.validation(Map.of());
        checkVersion(customer.getVersion(), request.customerVersion(), "customerVersion", STALE);
        var info = input.vehicle(null, request.type(), request.plateNumber(), request.note());
        var vehicle = vehicles.saveAndFlush(new Vehicle(customer, info));
        return VehicleResponse.from(vehicle, customer.getVersion());
    }
    @Override @Transactional(rollbackFor = Exception.class, isolation = Isolation.READ_COMMITTED)
    public VehicleResponse updateVehicle(UUID customerId, UUID vehicleId, UpdateCustomerVehicleRequest request) {
        UUID hostId = currentHost().getId();
        var customer = lock(customerId, hostId, true);
        CustomerInputValidator.id(vehicleId, "vehicleId");
        // Check the entire ownership chain before disclosing version conflicts.
        var vehicle = vehicles.lockScoped(vehicleId, customerId, hostId)
                .orElseThrow(() -> new CustomerFailure(HttpStatus.NOT_FOUND, VEHICLE_NOT_FOUND));
        if (request == null) throw CustomerFailure.validation(Map.of());
        checkVersion(customer.getVersion(), request.customerVersion(), "customerVersion", STALE);
        checkVersion(vehicle.getVersion(), request.version(), "version", VEHICLE_STALE);
        vehicle.update(input.vehicle(vehicleId, request.type(), request.plateNumber(), request.note()));
        vehicles.flush();
        return VehicleResponse.from(vehicle, customer.getVersion());
    }
    private Host currentHost() { return CustomerHostAccess.requireHost(sessions, clock); }
    private Customer find(UUID id, UUID hostId, boolean selectingVehicle) {
        CustomerInputValidator.id(id, "customerId");
        return customers.findByIdAndHostId(id, hostId)
                .orElseThrow(() -> new CustomerFailure(HttpStatus.NOT_FOUND, selectingVehicle ? VEHICLE_NOT_FOUND : NOT_FOUND));
    }
    private Customer lock(UUID id, UUID hostId, boolean selectingVehicle) {
        CustomerInputValidator.id(id, "customerId");
        return customers.lockByIdAndHostId(id, hostId)
                .orElseThrow(() -> new CustomerFailure(HttpStatus.NOT_FOUND, selectingVehicle ? VEHICLE_NOT_FOUND : NOT_FOUND));
    }
    private void uniqueIdentity(UUID hostId, UUID id, CustomerInfo info) {
        if (info.identityType() != null && customers.countIdentity(hostId, info.identityType(), info.identityNo(), id) != 0)
            throw new CustomerFailure(HttpStatus.CONFLICT, IDENTITY_DUPLICATE, Map.of("identityNo", IDENTITY_DUPLICATE));
    }
    private void checkVersion(Long current, Long supplied, String field, String message) {
        CustomerInputValidator.version(supplied, field);
        if (!Objects.equals(current, supplied)) throw new CustomerFailure(HttpStatus.CONFLICT, message, Map.of(field, message));
    }
}
