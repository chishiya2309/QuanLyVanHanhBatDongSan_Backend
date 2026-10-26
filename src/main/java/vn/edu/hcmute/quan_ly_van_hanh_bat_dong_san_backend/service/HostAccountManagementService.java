package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service;

import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.HostAccountDetailResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.HostAccountSummaryResponse;
import java.util.List;
import java.util.UUID;

public interface HostAccountManagementService {
    List<HostAccountSummaryResponse> listHosts();
    HostAccountDetailResponse getHost(UUID accountId);
    void lockHost(UUID accountId);
    void unlockHost(UUID accountId);
}
