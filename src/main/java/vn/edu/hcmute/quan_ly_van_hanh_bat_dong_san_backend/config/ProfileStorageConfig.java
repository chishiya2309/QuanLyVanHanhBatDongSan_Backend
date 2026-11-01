package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.config;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.*;
import org.springframework.core.env.Environment;
import software.amazon.awssdk.auth.credentials.*;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(ProfileStorageProperties.class)
public class ProfileStorageConfig {
    @Bean @ConditionalOnProperty(name = "app.profile.s3.enabled", havingValue = "true")
    public AwsCredentialsProvider profileS3Credentials(Environment environment) {
        // Spring imports .env as properties; the SDK's default chain cannot read that property source.
        String accessKey = environment.getProperty("AWS_ACCESS_KEY_ID", "").strip();
        String secretKey = environment.getProperty("AWS_SECRET_ACCESS_KEY", "").strip();
        String sessionToken = environment.getProperty("AWS_SESSION_TOKEN", "").strip();
        if (accessKey.isEmpty() && secretKey.isEmpty() && sessionToken.isEmpty())
            return DefaultCredentialsProvider.builder().build();
        if (accessKey.isEmpty() || secretKey.isEmpty())
            throw new IllegalArgumentException("Profile S3 requires both AWS_ACCESS_KEY_ID and AWS_SECRET_ACCESS_KEY when explicit credentials are configured");
        return StaticCredentialsProvider.create(sessionToken.isEmpty()
                ? AwsBasicCredentials.create(accessKey, secretKey)
                : AwsSessionCredentials.create(accessKey, secretKey, sessionToken));
    }

    @Bean @ConditionalOnProperty(name = "app.profile.s3.enabled", havingValue = "true")
    public S3Client profileS3Client(ProfileStorageProperties properties, AwsCredentialsProvider profileS3Credentials) {
        return S3Client.builder().region(Region.of(properties.region())).credentialsProvider(profileS3Credentials).build();
    }
    @Bean @ConditionalOnProperty(name = "app.profile.s3.enabled", havingValue = "true")
    public S3Presigner profileS3Presigner(ProfileStorageProperties properties, AwsCredentialsProvider profileS3Credentials) {
        return S3Presigner.builder().region(Region.of(properties.region())).credentialsProvider(profileS3Credentials).build();
    }
}
