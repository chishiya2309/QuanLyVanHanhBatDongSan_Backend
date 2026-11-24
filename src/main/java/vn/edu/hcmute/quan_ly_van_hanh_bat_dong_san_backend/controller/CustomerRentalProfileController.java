package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.CustomerRoutes;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.ApiResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.CustomerRentalProfileResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.CustomerFailure;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.SessionIdentity;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.CustomerRentalProfileService;

import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.CustomerMessages.FORBIDDEN;

@RestController
@RequiredArgsConstructor
@SecurityRequirement(name = "accessCookie")
public class CustomerRentalProfileController {
    private final CustomerRentalProfileService service;

    @GetMapping(CustomerRoutes.RENTAL_PROFILE)
    @Operation(summary = "Xem hồ sơ và phòng đang thuê", description = "UC23 / FC-05-07 / US-03")
    public ApiResponse<CustomerRentalProfileResponse> get(@AuthenticationPrincipal SessionIdentity identity,
                                                         HttpServletRequest request) {
        if (request.getParameter("customerId") != null || request.getParameter("hostId") != null
                || request.getHeader("X-Customer-Id") != null || request.getHeader("X-Host-Id") != null) {
            throw new CustomerFailure(HttpStatus.FORBIDDEN, FORBIDDEN);
        }
        var data = service.get(identity.principal().accountId());
        String message = data.roomsMessage() == null ? "Đã tải hồ sơ và phòng đang thuê" : data.roomsMessage();
        return new ApiResponse<>(200, message, data);
    }
}
