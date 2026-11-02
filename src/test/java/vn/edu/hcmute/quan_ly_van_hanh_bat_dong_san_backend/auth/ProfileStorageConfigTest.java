package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.auth;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.mock.env.MockEnvironment;
import software.amazon.awssdk.auth.credentials.*;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.GetObjectPresignRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.config.ProfileStorageConfig;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.config.ProfileStorageProperties;

import java.time.Duration;
import java.util.Set;
import static org.junit.jupiter.api.Assertions.*;

class ProfileStorageConfigTest {
    private final ProfileStorageConfig config = new ProfileStorageConfig();

    @Test void readsCredentialsFromSpringPropertiesWithoutNeedingOsEnvironmentVariables() {
        var environment = new MockEnvironment().withProperty("AWS_ACCESS_KEY_ID", "fixture-access")
                .withProperty("AWS_SECRET_ACCESS_KEY", "fixture-secret");
        var credentials = config.profileS3Credentials(environment).resolveCredentials();
        assertInstanceOf(AwsBasicCredentials.class, credentials);
        assertEquals("fixture-access", credentials.accessKeyId());
        assertEquals("fixture-secret", credentials.secretAccessKey());
    }

    @Test void supportsTemporaryCredentialsAndStripsAccidentalOuterWhitespace() {
        var environment = new MockEnvironment().withProperty("AWS_ACCESS_KEY_ID", " fixture-access ")
                .withProperty("AWS_SECRET_ACCESS_KEY", " fixture-secret ").withProperty("AWS_SESSION_TOKEN", " fixture-session ");
        var credentials = assertInstanceOf(AwsSessionCredentials.class, config.profileS3Credentials(environment).resolveCredentials());
        assertEquals("fixture-access", credentials.accessKeyId());
        assertEquals("fixture-secret", credentials.secretAccessKey());
        assertEquals("fixture-session", credentials.sessionToken());
    }

    @Test void keepsTheDefaultChainForIamRolesAndSharedAwsProfiles() {
        var provider = assertInstanceOf(DefaultCredentialsProvider.class, config.profileS3Credentials(new MockEnvironment()));
        provider.close();
    }

    @Test void rejectsIncompleteExplicitCredentialsWithoutExposingValues() {
        for (String variable : new String[]{"AWS_ACCESS_KEY_ID", "AWS_SECRET_ACCESS_KEY", "AWS_SESSION_TOKEN"}) {
            var failure = assertThrows(IllegalArgumentException.class,
                    () -> config.profileS3Credentials(new MockEnvironment().withProperty(variable, "private-fixture-value")));
            assertFalse(failure.getMessage().contains("private-fixture-value"));
        }
    }

    @Test void normalizesBucketAndRegionBeforeBuildingAwsRequests() {
        var properties = new ProfileStorageProperties(true, " rentops-fixture  ", " ap-southeast-1 ",
                Duration.ofMinutes(10), 5242880, 25000000, Set.of("JPEG", "PNG"));
        assertEquals("rentops-fixture", properties.bucket());
        assertEquals("ap-southeast-1", properties.region());
    }

    @Test void wiresBothAwsClientsAndSignsUsingTheSpringCredentialsWithoutCallingAws() {
        new ApplicationContextRunner().withUserConfiguration(ProfileStorageConfig.class).withPropertyValues(
                "app.profile.s3.enabled=true", "app.profile.s3.bucket=private-fixture", "app.profile.s3.region=ap-southeast-1",
                "AWS_ACCESS_KEY_ID=fixture-access", "AWS_SECRET_ACCESS_KEY=fixture-secret").run(context -> {
                    assertNull(context.getStartupFailure());
                    assertNotNull(context.getBean(S3Client.class));
                    var provider = context.getBean(AwsCredentialsProvider.class);
                    assertEquals("fixture-access", provider.resolveCredentials().accessKeyId());
                    var presigner = context.getBean(S3Presigner.class);
                    var url = presigner.presignGetObject(GetObjectPresignRequest.builder().signatureDuration(Duration.ofMinutes(10))
                            .getObjectRequest(GetObjectRequest.builder().bucket("private-fixture").key("fixture.png").build()).build()).url();
                    assertEquals("private-fixture.s3.ap-southeast-1.amazonaws.com", url.getHost());
                    assertTrue(url.getQuery().contains("X-Amz-Credential=fixture-access%2F"));
                });
    }

    @Test void doesNotCreateAwsClientsWhenStorageIsDisabled() {
        new ApplicationContextRunner().withUserConfiguration(ProfileStorageConfig.class)
                .withPropertyValues("app.profile.s3.enabled=false").run(context -> {
                    assertNull(context.getStartupFailure());
                    assertTrue(context.getBeansOfType(S3Client.class).isEmpty());
                    assertTrue(context.getBeansOfType(S3Presigner.class).isEmpty());
                    assertTrue(context.getBeansOfType(AwsCredentialsProvider.class).isEmpty());
                });
    }
}
