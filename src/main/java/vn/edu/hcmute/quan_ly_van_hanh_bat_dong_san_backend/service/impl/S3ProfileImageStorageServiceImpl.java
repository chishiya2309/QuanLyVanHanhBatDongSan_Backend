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
            logFailure("upload", failure);
            try { deleteUnreferenced(key); }
            catch (RuntimeException cleanup) { logFailure("cleanup", cleanup); }
            throw unavailable();
        }
    }

    @Override public String presign(String objectKey) {
        try {
            requireManagedKey(objectKey);
            return presigners.getObject().presignGetObject(GetObjectPresignRequest.builder().signatureDuration(properties.urlTtl())
                    .getObjectRequest(GetObjectRequest.builder().bucket(properties.bucket()).key(objectKey).build()).build()).url().toString();
        } catch (RuntimeException failure) {
            logFailure("signing", failure);
            throw unavailable();
        }
    }

    @Override public void deleteUnreferenced(String objectKey) {
        requireManagedKey(objectKey);
        clients.getObject().deleteObject(DeleteObjectRequest.builder().bucket(properties.bucket()).key(objectKey).build());
    }

    private void requireManagedKey(String key) {
        if (key == null || !key.matches("(profiles/hosts/[0-9a-f-]{36}/[0-9a-f-]{36}|hosts/[0-9a-f-]{36}/brand/[0-9a-f-]{36})\\.(png|jpg|jpeg|webp)"))
            throw unavailable();
    }

    /** Classify causes without logging SDK messages, which may contain credentials or signed URLs. */
    private void logFailure(String operation, RuntimeException failure) {
        List<Throwable> causes = new ArrayList<>();
        Set<Throwable> visited = Collections.newSetFromMap(new IdentityHashMap<>());
        for (Throwable cause = failure; cause != null && causes.size() < 12 && visited.add(cause); cause = cause.getCause())
            causes.add(cause);
        S3Exception serviceFailure = causes.stream().filter(S3Exception.class::isInstance)
                .map(S3Exception.class::cast).findFirst().orElse(null);
        var diagnostic = diagnose(causes, serviceFailure);
        String chain = String.join(" -> ", causes.stream().map(cause -> cause.getClass().getSimpleName()).toList());
        log.warn("Profile image S3 operation failed: operation={} enabled={} bucket={} region={} exceptionType={} causeChain={} reason={} hint={} awsStatus={} awsErrorCode={} requestId={}",
                operation, properties.enabled(), properties.bucket(), properties.region(), failure.getClass().getSimpleName(),
                chain, diagnostic.reason(), diagnostic.hint(), serviceFailure == null ? null : serviceFailure.statusCode(),
                serviceFailure == null || serviceFailure.awsErrorDetails() == null ? null : safeToken(serviceFailure.awsErrorDetails().errorCode()),
                serviceFailure == null ? null : safeToken(serviceFailure.requestId()));
    }

    private Diagnostic diagnose(List<Throwable> causes, S3Exception serviceFailure) {
        if (!properties.enabled()) return new Diagnostic("S3_DISABLED", "Set PROFILE_S3_ENABLED=true and restart the backend");
        if (serviceFailure != null) return new Diagnostic("AWS_REJECTED_REQUEST", "Check awsStatus/awsErrorCode, IAM policy, bucket region and credential validity");
        for (Throwable cause : causes) {
            String message = Objects.toString(cause.getMessage(), "").toLowerCase(Locale.ROOT);
            if (message.contains("unable to load credentials") || message.contains("unable to load aws credentials")
                    || message.contains("aws_access_key_id") || message.contains("aws_secret_access_key")
                    || message.contains("access key id cannot be blank") || message.contains("secret access key cannot be blank"))
                return new Diagnostic("CREDENTIALS_UNAVAILABLE", "AWS SDK cannot resolve credentials; Spring .env properties are not OS environment variables; check the credentials provider");
        }
        for (Throwable cause : causes) {
            if (cause instanceof java.net.UnknownHostException)
                return new Diagnostic("DNS_FAILURE", "Check PROFILE_S3_REGION, DNS resolution and proxy settings");
            if (cause instanceof javax.net.ssl.SSLException || cause instanceof java.security.cert.CertificateException)
                return new Diagnostic("TLS_FAILURE", "Check the JDK trust store, system clock and HTTPS proxy certificate");
            if (cause instanceof java.net.SocketTimeoutException || cause instanceof java.util.concurrent.TimeoutException
                    || cause.getClass().getSimpleName().contains("Timeout"))
                return new Diagnostic("NETWORK_TIMEOUT", "Check outbound HTTPS connectivity to the S3 region and proxy settings");
            if (cause instanceof java.net.ConnectException)
                return new Diagnostic("CONNECTION_FAILURE", "Check network access, firewall and proxy settings");
            if (cause instanceof org.springframework.beans.factory.NoSuchBeanDefinitionException)
                return new Diagnostic("STORAGE_CLIENT_MISSING", "Check app.profile.s3.enabled and the S3 client bean configuration");
        }
        return new Diagnostic("SDK_CLIENT_FAILURE", "Inspect causeChain; check credentials, region and network configuration; SDK messages are omitted to protect secrets");
    }

    private static String safeToken(String value) {
        return value != null && value.matches("[A-Za-z0-9_+/=.-]{1,128}") ? value : null;
    }

    private record Diagnostic(String reason, String hint) {}

    private ProfileFailure unavailable() { return new ProfileFailure(INTERNAL_SERVER_ERROR, IMAGE_FAILURE, Map.of("logo", IMAGE_FAILURE)); }
}
