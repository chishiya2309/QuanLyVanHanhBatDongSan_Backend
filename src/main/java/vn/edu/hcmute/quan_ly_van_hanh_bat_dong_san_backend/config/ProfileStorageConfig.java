package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.config;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.*;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(ProfileStorageProperties.class)
public class ProfileStorageConfig {
    @Bean @ConditionalOnProperty(name = "app.profile.s3.enabled", havingValue = "true")
    public S3Client profileS3Client(ProfileStorageProperties properties) {
        return S3Client.builder().region(Region.of(properties.region())).build();
    }
    @Bean @ConditionalOnProperty(name = "app.profile.s3.enabled", havingValue = "true")
    public S3Presigner profileS3Presigner(ProfileStorageProperties properties) {
        return S3Presigner.builder().region(Region.of(properties.region())).build();
    }
}
