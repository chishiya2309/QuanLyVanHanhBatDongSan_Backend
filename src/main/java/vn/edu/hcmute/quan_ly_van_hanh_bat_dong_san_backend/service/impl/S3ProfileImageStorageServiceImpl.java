package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.*;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.GetObjectPresignRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.config.ProfileStorageProperties;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.ProfileFailure;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.ValidatedProfileImage;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.ProfileImageStorageService;
import java.util.*;
import static org.springframework.http.HttpStatus.INTERNAL_SERVER_ERROR;
import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.ProfileMessages.IMAGE_FAILURE;

@Service
@RequiredArgsConstructor
@Slf4j
public class S3ProfileImageStorageServiceImpl implements ProfileImageStorageService {
    private final ProfileStorageProperties properties;
    private final ObjectProvider<S3Client> clients;
    private final ObjectProvider<S3Presigner> presigners;

    @Override public String upload(UUID hostId, ValidatedProfileImage image) {
        String key = "profiles/hosts/" + hostId + "/" + UUID.randomUUID() + "." + image.extension();
        try {
            clients.getObject().putObject(PutObjectRequest.builder().bucket(properties.bucket()).key(key)
                    .contentType(image.contentType()).build(), RequestBody.fromBytes(image.content()));
            return key;
        } catch (RuntimeException failure) {
            log.warn("Profile image upload failed: exceptionType={}", failure.getClass().getSimpleName());
            try { deleteUnreferenced(key); }
            catch (RuntimeException cleanup) { log.warn("Profile image cleanup deferred: exceptionType={}", cleanup.getClass().getSimpleName()); }
            throw unavailable();
        }
    }

    @Override public String presign(String objectKey) {
        try {
            requireManagedKey(objectKey);
            return presigners.getObject().presignGetObject(GetObjectPresignRequest.builder().signatureDuration(properties.urlTtl())
                    .getObjectRequest(GetObjectRequest.builder().bucket(properties.bucket()).key(objectKey).build()).build()).url().toString();
        } catch (RuntimeException failure) {
            log.warn("Profile image signing failed: exceptionType={}", failure.getClass().getSimpleName());
            throw unavailable();
        }
    }

    @Override public void deleteUnreferenced(String objectKey) {
        requireManagedKey(objectKey);
        clients.getObject().deleteObject(DeleteObjectRequest.builder().bucket(properties.bucket()).key(objectKey).build());
    }

    private void requireManagedKey(String key) {
        if (key == null || !key.matches("profiles/hosts/[0-9a-f-]{36}/[0-9a-f-]{36}\\.(png|jpg)")) throw unavailable();
    }
    private ProfileFailure unavailable() { return new ProfileFailure(INTERNAL_SERVER_ERROR, IMAGE_FAILURE, Map.of("logo", IMAGE_FAILURE)); }
}
