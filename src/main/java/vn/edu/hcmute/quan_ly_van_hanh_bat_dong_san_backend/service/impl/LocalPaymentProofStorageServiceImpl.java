package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl;

import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Service;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.FileStorageService;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.PaymentProofStorageService;

import java.util.UUID;

@Service
@Primary
@ConditionalOnProperty(name = "app.payment-proofs.s3.enabled", havingValue = "false", matchIfMissing = true)
@RequiredArgsConstructor
public class LocalPaymentProofStorageServiceImpl implements PaymentProofStorageService {

    private final FileStorageService fileStorageService;

    @Override
    public String upload(UUID hostId, UUID invoiceId, byte[] bytes, String extension, String contentType) {
        String subDir = "payment-proofs/" + hostId + "/" + invoiceId;
        var stored = fileStorageService.store(bytes, "receipt." + extension, subDir);
        return stored.fileKey();
    }

    @Override
    public String presign(String storageKey) {
        return "/api/v1/document-templates/files/" + storageKey;
    }

    @Override
    public void deleteIfExists(String storageKey) {
        fileStorageService.deleteIfExists(storageKey);
    }
}
