package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller;

import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.RestController;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.ApiResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.SessionIdentity;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.RentalOverview;

@RestController
@RequiredArgsConstructor
@PreAuthorize("hasRole('HOST')")
public class RentalOverviewController {
    private final RentalOverview overview;

    @GetMapping(value = "/api/v1/rental-contracts", params = "overview=true")
    public ApiResponse<RentalOverview.Result> list(
            @AuthenticationPrincipal SessionIdentity identity,
            @ModelAttribute RentalOverview.Filter filter) {
        return new ApiResponse<>(200, "Danh sách hợp đồng thuê",
                overview.search(identity.principal().hostId(), filter));
    }
}
