package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.auth;

import org.junit.jupiter.api.*;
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

    @BeforeEach void setup() {
        client = mock(S3Client.class);
        presigner = S3Presigner.builder().region(Region.AP_SOUTHEAST_1)
                .credentialsProvider(StaticCredentialsProvider.create(AwsBasicCredentials.create("fixture-access", "fixture-secret"))).build();
        var beans = new StaticListableBeanFactory(Map.of("client", client, "presigner", presigner));
        storage = new S3ProfileImageStorageServiceImpl(new ProfileStorageProperties(true, "private-fixture", "ap-southeast-1",
                Duration.ofMinutes(10), 5242880, 25000000, Set.of("JPEG", "PNG")), beans.getBeanProvider(S3Client.class), beans.getBeanProvider(S3Presigner.class));
    }
    @AfterEach void close() { presigner.close(); }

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
}
