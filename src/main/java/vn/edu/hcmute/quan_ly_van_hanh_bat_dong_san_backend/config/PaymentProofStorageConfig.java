package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.config;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.AwsCredentialsProvider;
import software.amazon.awssdk.auth.credentials.AwsSessionCredentials;
import software.amazon.awssdk.auth.credentials.DefaultCredentialsProvider;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties({PaymentProofStorageProperties.class, ReceiptOcrProperties.class})
public class PaymentProofStorageConfig {

    @Bean("paymentProofS3Credentials")
    @ConditionalOnProperty(name = "app.payment-proofs.s3.enabled", havingValue = "true")
    public AwsCredentialsProvider paymentProofS3Credentials(Environment environment) {
        String accessKey = environment.getProperty("AWS_ACCESS_KEY_ID", "").strip();
        String secretKey = environment.getProperty("AWS_SECRET_ACCESS_KEY", "").strip();
        String sessionToken = environment.getProperty("AWS_SESSION_TOKEN", "").strip();
        if (accessKey.isEmpty() && secretKey.isEmpty() && sessionToken.isEmpty()) {
            return DefaultCredentialsProvider.builder().build();
        }
        if (accessKey.isEmpty() || secretKey.isEmpty()) {
            throw new IllegalArgumentException(
                    "Payment proof S3 requires both AWS_ACCESS_KEY_ID and AWS_SECRET_ACCESS_KEY when explicit credentials are configured"
            );
        }
        return StaticCredentialsProvider.create(sessionToken.isEmpty()
                ? AwsBasicCredentials.create(accessKey, secretKey)
                : AwsSessionCredentials.create(accessKey, secretKey, sessionToken));
    }

    @Bean("paymentProofS3Client")
    @ConditionalOnProperty(name = "app.payment-proofs.s3.enabled", havingValue = "true")
    public S3Client paymentProofS3Client(
            PaymentProofStorageProperties properties,
            @Qualifier("paymentProofS3Credentials") AwsCredentialsProvider credentials
    ) {
        return S3Client.builder()
                .region(Region.of(properties.region()))
                .credentialsProvider(credentials)
                .build();
    }

    @Bean("paymentProofS3Presigner")
    @ConditionalOnProperty(name = "app.payment-proofs.s3.enabled", havingValue = "true")
    public S3Presigner paymentProofS3Presigner(
            PaymentProofStorageProperties properties,
            @Qualifier("paymentProofS3Credentials") AwsCredentialsProvider credentials
    ) {
        return S3Presigner.builder()
                .region(Region.of(properties.region()))
                .credentialsProvider(credentials)
                .build();
    }
}
