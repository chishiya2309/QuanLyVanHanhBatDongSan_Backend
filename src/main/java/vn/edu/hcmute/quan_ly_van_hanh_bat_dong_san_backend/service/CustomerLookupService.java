package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service;

import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.CustomerLookupDtos.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.CustomerLookupQuery;
import java.util.UUID;

public interface CustomerLookupService {
    LookupPage search(CustomerLookupQuery query);
    RentalHistory history(UUID customerId);
}
