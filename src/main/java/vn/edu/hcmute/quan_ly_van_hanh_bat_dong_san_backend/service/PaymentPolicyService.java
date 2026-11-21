package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service;

import java.util.List;
import java.util.UUID;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.PaymentPolicyRequests;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.PaymentPolicyDtos.Application;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.PaymentPolicyDtos.RoomPolicy;

public interface PaymentPolicyService {
    RoomPolicy get(UUID roomId);

    List<RoomPolicy> applicable(UUID sourceRoomId);

    RoomPolicy save(UUID roomId, PaymentPolicyRequests.Save request);

    Application apply(UUID sourceRoomId, PaymentPolicyRequests.Apply request);
}
