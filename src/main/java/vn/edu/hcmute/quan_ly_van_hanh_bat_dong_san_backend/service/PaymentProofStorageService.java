package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service;

import java.util.UUID;

public interface PaymentProofStorageService {

    String upload(UUID hostId, UUID invoiceId, byte[] bytes, String extension, String contentType);

    String presign(String storageKey);

    void deleteIfExists(String storageKey);
}
