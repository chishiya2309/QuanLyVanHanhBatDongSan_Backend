package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.auth;

import org.junit.jupiter.api.*;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import org.slf4j.LoggerFactory;
import software.amazon.awssdk.awscore.exception.AwsErrorDetails;
import software.amazon.awssdk.core.exception.SdkClientException;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import software.amazon.awssdk.auth.credentials.*;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.*;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.config.ProfileStorageProperties;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.ValidatedProfileImage;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl.S3ProfileImageStorageServiceImpl;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.ProfileFailure;
import java.net.URI;
import java.time.Duration;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

class S3ProfileStorageTest {
    S3Client client;
    S3Presigner presigner;
    S3ProfileImageStorageServiceImpl storage;
    Logger storageLogger;
    ListAppender<ILoggingEvent> capturedLogs;

    @BeforeEach void setup() {
        storageLogger = (Logger) LoggerFactory.getLogger(S3ProfileImageStorageServiceImpl.class);
        capturedLogs = new ListAppender<>();
        capturedLogs.start();
        storageLogger.addAppender(capturedLogs);
        client = mock(S3Client.class);
        presigner = S3Presigner.builder().region(Region.AP_SOUTHEAST_1)
                .credentialsProvider(StaticCredentialsProvider.create(AwsBasicCredentials.create("fixture-access", "fixture-secret"))).build();
        var beans = new StaticListableBeanFactory(Map.of("client", client, "presigner", presigner));
        storage = new S3ProfileImageStorageServiceImpl(new ProfileStorageProperties(true, "private-fixture", "ap-southeast-1",
                Duration.ofMinutes(10), 5242880, 25000000, Set.of("JPEG", "PNG")), beans.getBeanProvider(S3Client.class), beans.getBeanProvider(S3Presigner.class));
    }
    @AfterEach void close() {
        presigner.close();
        storageLogger.detachAppender(capturedLogs);
        capturedLogs.stop();
    }

    @Test void uploadUsesOwnerPrefixRandomKeysAndNoPublicAcl() throws Exception {
        UUID host = UUID.randomUUID();
        var image = new ValidatedProfileImage(new byte[]{1, 2, 3}, "image/png", "png");
        String first = storage.upload(host, image), second = storage.upload(host, image);
        assertNotEquals(first, second);
        assertTrue(first.startsWith("profiles/hosts/" + host + "/"));
        var requests = org.mockito.ArgumentCaptor.forClass(PutObjectRequest.class);
        var bodies = org.mockito.ArgumentCaptor.forClass(RequestBody.class);
        verify(client, times(2)).putObject(requests.capture(), bodies.capture());
        assertEquals("private-fixture", requests.getValue().bucket());
        assertNull(requests.getValue().acl());
        assertEquals("image/png", requests.getValue().contentType());
        try (var stream = bodies.getValue().contentStreamProvider().newStream()) { assertArrayEquals(image.content(), stream.readAllBytes()); }
    }

    @Test void realSdkPresignerGeneratesBoundedGetUrlWithoutCallingAws() {
        String key = "profiles/hosts/" + UUID.randomUUID() + "/" + UUID.randomUUID() + ".png";
        URI uri = URI.create(storage.presign(key));
        assertEquals("https", uri.getScheme());
        assertEquals("private-fixture.s3.ap-southeast-1.amazonaws.com", uri.getHost());
        assertEquals("/" + key, uri.getPath());
        assertTrue(uri.getQuery().contains("X-Amz-Expires=600"));
        assertTrue(uri.getQuery().contains("X-Amz-Signature="));
        verifyNoInteractions(client);
        String brandKey = "hosts/" + UUID.randomUUID() + "/brand/" + UUID.randomUUID() + ".webp";
        URI brandUri = URI.create(storage.presign(brandKey));
        assertEquals("/" + brandKey, brandUri.getPath());
        assertThrows(ProfileFailure.class, () -> storage.presign("https://untrusted.example/logo.png"));
    }

    @Test void uploadFailureAttemptsCleanupOnlyForItsNewKey() {
        when(client.putObject(any(PutObjectRequest.class), any(RequestBody.class))).thenThrow(S3Exception.builder().statusCode(503).build());
        assertThrows(ProfileFailure.class, () -> storage.upload(UUID.randomUUID(), new ValidatedProfileImage(new byte[]{1}, "image/png", "png")));
        var uploaded = org.mockito.ArgumentCaptor.forClass(PutObjectRequest.class);
        var deleted = org.mockito.ArgumentCaptor.forClass(DeleteObjectRequest.class);
        verify(client).putObject(uploaded.capture(), any(RequestBody.class));
        verify(client).deleteObject(deleted.capture());
        assertEquals(uploaded.getValue().key(), deleted.getValue().key());
    }

    @Test void credentialsDiagnosticDoesNotExposeMessagesSecretsOrSignedUrls() {
        String sensitive = "fixture-private-secret";
        var failure = SdkClientException.builder().message("Unable to load credentials: " + sensitive
                + " https://example.test/logo?X-Amz-Signature=private-signature").build();
        when(client.putObject(any(PutObjectRequest.class), any(RequestBody.class))).thenThrow(failure);
        when(client.deleteObject(any(DeleteObjectRequest.class))).thenThrow(failure);
        assertThrows(ProfileFailure.class, () -> storage.upload(UUID.randomUUID(), new ValidatedProfileImage(new byte[]{1}, "image/png", "png")));
        assertEquals(2, capturedLogs.list.size());
        for (var event : capturedLogs.list) {
            String text = event.getFormattedMessage();
            assertTrue(text.contains("reason=CREDENTIALS_UNAVAILABLE"));
            assertFalse(text.contains(sensitive));
            assertFalse(text.contains("X-Amz-Signature"));
            assertNull(event.getThrowableProxy());
        }
        assertTrue(capturedLogs.list.get(1).getFormattedMessage().contains("operation=cleanup"));
    }

    @Test void diagnosticIncludesNestedDnsCauseWithoutLeakingItsMessage() {
        var failure = SdkClientException.builder().message("Unable to execute HTTP request")
                .cause(new java.net.UnknownHostException("private-host-value")).build();
        when(client.putObject(any(PutObjectRequest.class), any(RequestBody.class))).thenThrow(failure);
        assertThrows(ProfileFailure.class, () -> storage.upload(UUID.randomUUID(), new ValidatedProfileImage(new byte[]{1}, "image/png", "png")));
        String text = capturedLogs.list.getFirst().getFormattedMessage();
        assertTrue(text.contains("reason=DNS_FAILURE"));
        assertTrue(text.contains("UnknownHostException"));
        assertFalse(text.contains("private-host-value"));
    }

    @Test void diagnosticIncludesAwsStatusCodeAndRequestIdWithoutServiceMessage() {
        var failure = S3Exception.builder().statusCode(403).requestId("fixture-request-id")
                .awsErrorDetails(AwsErrorDetails.builder().errorCode("AccessDenied").errorMessage("private-service-message").build()).build();
        when(client.putObject(any(PutObjectRequest.class), any(RequestBody.class))).thenThrow(failure);
        assertThrows(ProfileFailure.class, () -> storage.upload(UUID.randomUUID(), new ValidatedProfileImage(new byte[]{1}, "image/png", "png")));
        String text = capturedLogs.list.getFirst().getFormattedMessage();
        assertTrue(text.contains("awsStatus=403"));
        assertTrue(text.contains("awsErrorCode=AccessDenied"));
        assertTrue(text.contains("requestId=fixture-request-id"));
        assertFalse(text.contains("private-service-message"));
    }
}
