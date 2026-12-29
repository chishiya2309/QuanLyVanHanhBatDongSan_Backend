package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service;

import jakarta.persistence.Tuple;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.CustomerMessages;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.ProfileMessages;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.CustomerRentalProfileResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.CustomerRentalProfileResponse.Profile;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.CustomerRentalProfileResponse.RentedRoom;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.CustomerRentalProfileResponse.RoomAsset;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.CustomerFailure;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.Customer;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.CustomerLookupRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.CustomerRepository;

import java.math.BigDecimal;
import java.sql.Date;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.CustomerRentalProfileResponse.RoomsStatus.*;

@Service
@RequiredArgsConstructor
@Slf4j
public class CustomerRentalProfileService {
    private static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private final CustomerRepository customers;
    private final CustomerLookupRepository lookup;
    private final Clock clock;

    public CustomerRentalProfileResponse get(UUID accountId) {
        LocalDate today = LocalDate.ofInstant(clock.instant(), BUSINESS_ZONE);
        Customer customer;
        try {
            customer = customers.findByAccountId(accountId).orElse(null);
        } catch (RuntimeException failure) {
            log.error("UC23 profile lookup failed", failure);
            throw new CustomerFailure(HttpStatus.INTERNAL_SERVER_ERROR, "Không thể tải hồ sơ cá nhân");
        }
        if (customer == null || customer.getHost() == null) {
            throw new CustomerFailure(HttpStatus.NOT_FOUND, ProfileMessages.NOT_FOUND);
        }
        var profile = new Profile(customer.getFullName(), customer.getPhone(), customer.getEmail(),
                customer.getIdentityType(), customer.getIdentityNo(), customer.getBirthDate(), customer.getAddress());

        List<Tuple> rows;
        try {
            rows = lookup.currentRentalProfileRooms(accountId, customer.getId(), customer.getHost().getId(), today);
        } catch (RuntimeException failure) {
            log.error("UC23 room lookup failed", failure);
            return new CustomerRentalProfileResponse(profile, null, LOAD_FAILED, LOAD_FAILED.message());
        }
        if (rows.stream().anyMatch(row -> "FORBIDDEN".equals(row.get("link_status")))) {
            throw new CustomerFailure(HttpStatus.FORBIDDEN, CustomerMessages.FORBIDDEN);
        }
        if (rows.stream().anyMatch(row -> "INVALID_LINK".equals(row.get("link_status")))) {
            return new CustomerRentalProfileResponse(profile, null, INVALID_LINK, INVALID_LINK.message());
        }

        Map<String, List<RoomAsset>> assetsByRoom = new LinkedHashMap<>();
        List<UUID> roomUuids = rows.stream()
                .map(row -> row.get("room_id", String.class))
                .filter(id -> id != null && !id.isBlank())
                .distinct()
                .map(UUID::fromString)
                .toList();
        if (!roomUuids.isEmpty()) {
            try {
                for (Tuple assetRow : lookup.currentRoomAssets(roomUuids, customer.getHost().getId())) {
                    String roomId = assetRow.get("room_id", String.class);
                    String assetName = assetRow.get("asset_name", String.class);
                    String condition = assetRow.get("asset_condition", String.class);
                    if (roomId != null && assetName != null) {
                        assetsByRoom.computeIfAbsent(roomId, ignored -> new ArrayList<>())
                                .add(new RoomAsset(assetName, condition));
                    }
                }
            } catch (RuntimeException failure) {
                log.warn("UC23 room assets lookup skipped", failure);
            }
        }

        Map<String, RentedRoom> rooms = new LinkedHashMap<>();
        for (Tuple row : rows) {
            String roomId = row.get("room_id", String.class);
            rooms.putIfAbsent(roomId, new RentedRoom(
                    row.get("room_code", String.class),
                    row.get("room_name", String.class),
                    row.get("room_area", BigDecimal.class),
                    row.get("floor_name", String.class),
                    row.get("building_name", String.class),
                    row.get("building_address", String.class),
                    row.get("contract_number", String.class),
                    row.get("rent", BigDecimal.class),
                    row.get("deposit_required", BigDecimal.class),
                    toLocalDate(row.get("start_date")),
                    toLocalDate(row.get("end_date")),
                    List.copyOf(assetsByRoom.getOrDefault(roomId, List.of()))
            ));
        }
        var status = rooms.isEmpty() ? EMPTY : LOADED;
        return new CustomerRentalProfileResponse(profile, List.copyOf(rooms.values()), status, status.message());
    }

    private static LocalDate toLocalDate(Object value) {
        if (value instanceof LocalDate localDate) return localDate;
        if (value instanceof Date sqlDate) return sqlDate.toLocalDate();
        return null;
    }
}
