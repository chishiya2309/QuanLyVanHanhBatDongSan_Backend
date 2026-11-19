package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service;

import java.util.List;
import java.util.UUID;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.FundingType;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.FundingRequests;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.FundingDtos.Bank;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.FundingDtos.Impact;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.FundingDtos.Source;

public interface FundingService {
    List<Source> list(FundingType type, Boolean active);

    List<Bank> banks();

    Source get(UUID id);

    Impact impact(UUID id);

    Source create(FundingRequests.Create request);

    Source update(UUID id, FundingRequests.Update request);

    Source changeStatus(UUID id, FundingRequests.ChangeStatus request);
}
