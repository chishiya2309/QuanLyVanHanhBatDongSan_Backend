package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.IdentityType;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

@JsonInclude(JsonInclude.Include.ALWAYS)
public record CustomerRentalProfileResponse(Profile profile, List<RentedRoom> rooms,
                                            RoomsStatus roomsStatus, String roomsMessage) {
    @JsonInclude(JsonInclude.Include.ALWAYS)
    public record Profile(String fullName, String phone, String email, IdentityType identityType,
                          String identityNo, LocalDate birthDate, String address) {}

    public record RoomAsset(String name, String condition) {}

    public record RentedRoom(String code, String name, BigDecimal area, String floor,
                             String buildingName, String buildingAddress,
                             String contractNumber, BigDecimal rent, BigDecimal depositRequired,
                             LocalDate startDate, LocalDate endDate, List<RoomAsset> assets) {
        public RentedRoom(String code, String name, BigDecimal area, String floor,
                          String buildingName, String buildingAddress) {
            this(code, name, area, floor, buildingName, buildingAddress,
                    null, null, null, null, null, List.of());
        }
    }

    public enum RoomsStatus {
        LOADED(null),
        EMPTY("Chưa có phòng đang thuê"),
        LOAD_FAILED("Không thể tải thông tin phòng"),
        INVALID_LINK("Không thể xác định đầy đủ thông tin phòng");

        private final String message;

        RoomsStatus(String message) { this.message = message; }

        public String message() { return message; }
    }
}
