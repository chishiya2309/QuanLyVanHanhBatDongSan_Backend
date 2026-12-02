package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.GetObjectPresignRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.config.PaymentProofStorageProperties;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.PaymentProofStorageService;

import java.util.UUID;

@Service
@ConditionalOnProperty(name = "app.payment-proofs.s3.enabled", havingValue = "true")
@Slf4j
public class S3PaymentProofStorageServiceImpl implements PaymentProofStorageService {

    private static final String PREFIX = "payment-proofs/";

    private final PaymentProofStorageProperties properties;
    private final ObjectProvider<S3Client> clients;
    private final ObjectProvider<S3Presigner> presigners;

    public S3PaymentProofStorageServiceImpl(
            PaymentProofStorageProperties properties,
            @Qualifier("paymentProofS3Client") ObjectProvider<S3Client> clients,
            @Qualifier("paymentProofS3Presigner") ObjectProvider<S3Presigner> presigners
    ) {
        this.properties = properties;
        this.clients = clients;
        this.presigners = presigners;
    }

    @Override
    public String upload(UUID hostId, UUID invoiceId, byte[] bytes, String extension, String contentType) {
        String key = PREFIX + hostId + "/" + invoiceId + "/" + UUID.randomUUID() + "." + extension;
        try {
            clients.getObject().putObject(
                    PutObjectRequest.builder()
                            .bucket(properties.bucket())
                            .key(key)
                            .contentType(contentType)
                            .build(),
                    RequestBody.fromBytes(bytes)
            );
            return key;
        } catch (RuntimeException ex) {
            log.error("Failed to upload payment proof to S3 for invoice {}: {}", invoiceId, ex.getMessage(), ex);
            deleteIfExists(key);
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Không thể lưu ảnh biên lai lúc này. Vui lòng thử lại.");
        }
    }

    @Override
    public String presign(String storageKey) {
        if (storageKey == null || !storageKey.startsWith(PREFIX) || storageKey.contains("..")) {
            throw new IllegalArgumentException("Invalid payment proof storage key");
        }
        try {
            return presigners.getObject().presignGetObject(
                    GetObjectPresignRequest.builder()
                            .signatureDuration(properties.urlTtl())
                            .getObjectRequest(GetObjectRequest.builder()
                                    .bucket(properties.bucket())
                                    .key(storageKey)
                                    .build())
                            .build()
            ).url().toString();
        } catch (RuntimeException ex) {
            log.error("Failed to presign payment proof {}: {}", storageKey, ex.getMessage(), ex);
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Không thể tạo liên kết xem ảnh biên lai.");
        }
    }

    @Override
    public void deleteIfExists(String storageKey) {
        if (storageKey == null || storageKey.isBlank() || !storageKey.startsWith(PREFIX) || storageKey.contains("..")) {
            return;
        }
        try {
            clients.getObject().deleteObject(
                    DeleteObjectRequest.builder()
                            .bucket(properties.bucket())
                            .key(storageKey)
                            .build()
            );
        } catch (RuntimeException ex) {
            log.warn("Failed to cleanup S3 payment proof {}: {}", storageKey, ex.getMessage());
        }
    }
}
