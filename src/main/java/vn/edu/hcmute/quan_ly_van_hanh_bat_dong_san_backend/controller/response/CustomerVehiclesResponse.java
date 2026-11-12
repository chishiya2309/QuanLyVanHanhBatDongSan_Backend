package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response;
import java.util.List;
import java.util.UUID;
public record CustomerVehiclesResponse(UUID customerId, Long customerVersion, List<VehicleResponse> vehicles) {
    public CustomerVehiclesResponse { vehicles = List.copyOf(vehicles); }
}
