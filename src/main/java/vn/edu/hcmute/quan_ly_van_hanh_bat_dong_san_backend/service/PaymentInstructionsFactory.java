package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service;

import java.util.UUID;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.PaymentInstructions;

public interface PaymentInstructionsFactory {
    PaymentInstructions create(UUID roomId);
}
