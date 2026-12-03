package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.GetObjectPresignRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.config.ProfileStorageProperties;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.HostLogoUploadResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.ServiceUnavailableException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.HostBrandLogoStorageService;

import java.util.UUID;
import java.util.regex.Pattern;

@Service
@RequiredArgsConstructor
@Slf4j
public class S3HostBrandLogoStorageServiceImpl implements HostBrandLogoStorageService {
    private static final String STORAGE_ERROR_CODE = "BRAND_LOGO_STORAGE_ERROR";
    private static final Pattern ANY_MANAGED_KEY = Pattern.compile(
            "^(hosts/[0-9a-f-]{36}/brand/[0-9a-f-]{36}\\.(png|jpg|jpeg|webp)|profiles/hosts/[0-9a-f-]{36}/[0-9a-f-]{36}\\.(png|jpg|jpeg|webp))$");

    private final ProfileStorageProperties properties;
    private final ObjectProvider<S3Client> clients;
    private final ObjectProvider<S3Presigner> presigners;

    @Override
    public HostLogoUploadResponse upload(UUID hostId, byte[] content, String contentType, String extension) {
        if (!properties.enabled()) {
            log.warn("Host brand logo upload failed: S3 storage is disabled (app.profile.s3.enabled=false)");
            throw new ServiceUnavailableException(STORAGE_ERROR_CODE);
        }
        String objectKey = "hosts/" + hostId + "/brand/" + UUID.randomUUID() + "." + extension;
        try {
            S3Client client = clients.getObject();
            client.putObject(PutObjectRequest.builder()
                            .bucket(properties.bucket())
                            .key(objectKey)
                            .contentType(contentType)
                            .build(),
                    RequestBody.fromBytes(content));
            String signedUrl = presign(objectKey);
            String fallbackUrl = "https://" + properties.bucket() + ".s3." + properties.region() + ".amazonaws.com/" + objectKey;
            String effectiveUrl = signedUrl != null ? signedUrl : fallbackUrl;
            return new HostLogoUploadResponse(effectiveUrl, objectKey, effectiveUrl);
        } catch (ServiceUnavailableException ex) {
            throw ex;
        } catch (RuntimeException ex) {
            log.warn("Host brand logo upload failed for hostId={} bucket={} region={} exceptionType={}",
                    hostId, properties.bucket(), properties.region(), ex.getClass().getSimpleName());
            deleteQuietly(objectKey);
            throw new ServiceUnavailableException(STORAGE_ERROR_CODE, ex);
        }
    }

    @Override
    public String presign(String objectKey) {
        if (!properties.enabled() || objectKey == null || !ANY_MANAGED_KEY.matcher(objectKey).matches()) {
            return null;
        }
        try {
            S3Presigner presigner = presigners.getIfAvailable();
            if (presigner == null) {
                return null;
            }
            return presigner.presignGetObject(GetObjectPresignRequest.builder()
                            .signatureDuration(properties.urlTtl())
                            .getObjectRequest(GetObjectRequest.builder()
                                    .bucket(properties.bucket())
                                    .key(objectKey)
                                    .build())
                            .build())
                    .url()
                    .toString();
        } catch (RuntimeException ex) {
            log.warn("Host brand logo presign failed for key={} exceptionType={}",
                    objectKey, ex.getClass().getSimpleName());
            return null;
        }
    }

    @Override
    public void deleteQuietly(String objectKey) {
        if (!properties.enabled() || objectKey == null || !ANY_MANAGED_KEY.matcher(objectKey).matches()) {
            return;
        }
        try {
            S3Client client = clients.getIfAvailable();
            if (client == null) {
                return;
            }
            client.deleteObject(DeleteObjectRequest.builder()
                    .bucket(properties.bucket())
                    .key(objectKey)
                    .build());
        } catch (RuntimeException ex) {
            log.warn("Best-effort delete of old host brand logo failed: key={} exceptionType={}",
                    objectKey, ex.getClass().getSimpleName());
        }
    }

    @Override
    public boolean isValidManagedKeyForHost(UUID hostId, String objectKey) {
        if (hostId == null || objectKey == null || objectKey.contains("..")) {
            return false;
        }
        String prefix = "hosts/" + hostId + "/brand/";
        if (!objectKey.startsWith(prefix)) {
            return false;
        }
        String filename = objectKey.substring(prefix.length());
        return filename.matches("^[0-9a-f-]{36}\\.(png|jpg|jpeg|webp)$");
    }
}
