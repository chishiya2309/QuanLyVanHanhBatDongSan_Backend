package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller;

import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.ApiResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.SessionIdentity;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.DepositOverview;

@RestController
@RequiredArgsConstructor
@PreAuthorize("hasRole('HOST')")
public class DepositOverviewController {
    private final DepositOverview overview;

    @GetMapping(value="/api/v1/deposit-contracts", params="overview=true")
    public ApiResponse<DepositOverview.Result> list(@AuthenticationPrincipal SessionIdentity identity,
                                                   @ModelAttribute DepositOverview.Filter filter) {
        return new ApiResponse<>(200, "Danh sách hợp đồng đặt cọc",
                overview.search(identity.principal().hostId(), filter));
    }
}
