package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.VehicleType;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.Vehicle;
import java.util.UUID;

public record VehicleResponse(UUID id, UUID customerId, VehicleType type, String plateNumber,
        String note, Long version, Long customerVersion) {
    public static VehicleResponse from(Vehicle vehicle, Long customerVersion) {
        return new VehicleResponse(vehicle.getId(), vehicle.getCustomer().getId(), vehicle.getType(),
                vehicle.getPlateNumber(), vehicle.getNote(), vehicle.getVersion(), customerVersion);
    }
}
