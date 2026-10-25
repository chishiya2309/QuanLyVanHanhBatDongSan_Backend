package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.auth;

import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.boot.test.system.*;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.TransactionSystemException;
import tools.jackson.databind.json.JsonMapper;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AccountRole;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.config.ProfileStorageProperties;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.ProfileUpdateRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.HostProfileResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.ProfileFailure;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl.PersonalProfileServiceImpl;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.validation.*;
import java.awt.image.BufferedImage;
import javax.imageio.ImageIO;
import java.io.ByteArrayOutputStream;
import java.time.Duration;
import java.util.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;
import static org.junit.jupiter.api.Assertions.*;
import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.ProfileMessages.SAVE_FAILURE;

@ExtendWith(OutputCaptureExtension.class)
class ProfileCompensationTest {
    enum Outcome { COMMITTED, ROLLED_BACK, UNKNOWN, CLEANUP_FAILED }

    @AfterEach void clearContext() { SecurityContextHolder.clearContext(); }

    @ParameterizedTest @EnumSource(Outcome.class)
    void compensationNeverDeletesAnObjectUntilDatabaseConfirmsItIsUnreferenced(Outcome outcome, CapturedOutput output) throws Exception {
        var transactions = mock(ProfileTransactionService.class);
        var images = mock(ProfileImageStorageService.class);
        UUID account = UUID.randomUUID(), host = UUID.randomUUID();
        var principal = new Principal(account, AccountRole.HOST, host, null);
        SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                new SessionIdentity(UUID.randomUUID(), principal, "host"), null, List.of()));
        when(transactions.read(principal)).thenReturn(new ProfileSnapshot(host,
                new HostProfileResponse(AccountRole.HOST, "Host", "+84901234567", "host@example.test", null, null), null));
        String key = "profiles/hosts/" + host + "/" + UUID.randomUUID() + ".png";
        when(images.upload(any(), any())).thenReturn(key);
        when(transactions.update(any(), any(), eq(key))).thenThrow(new TransactionSystemException("private-commit-detail"));
        if (outcome == Outcome.UNKNOWN) when(transactions.isLogoReferenced(key)).thenThrow(new DataAccessResourceFailureException("private-read-detail"));
        else when(transactions.isLogoReferenced(key)).thenReturn(outcome == Outcome.COMMITTED);
        if (outcome == Outcome.CLEANUP_FAILED) doThrow(new IllegalStateException("private-cleanup-detail")).when(images).deleteUnreferenced(key);
        var properties = new ProfileStorageProperties(false, "", "", Duration.ofMinutes(10), 5242880, 25000000, Set.of("JPEG", "PNG"));
        var service = new PersonalProfileServiceImpl(transactions, images, new ProfilePatchValidator(), new ProfileImageValidator(properties));
        var out = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(1, 1, BufferedImage.TYPE_INT_RGB), "png", out);
        var body = JsonMapper.builder().build().readValue("{\"businessName\":\"New\"}", ProfileUpdateRequest.class);
        var error = assertThrows(ProfileFailure.class, () -> service.updateCurrentProfile(body,
                new MockMultipartFile("logo", "logo.png", "image/png", out.toByteArray()), Map.of()));
        assertEquals(SAVE_FAILURE, error.getMessage());
        verify(images, outcome == Outcome.ROLLED_BACK || outcome == Outcome.CLEANUP_FAILED ? times(1) : never()).deleteUnreferenced(key);
        assertFalse(output.getAll().contains("private-commit-detail"));
        assertFalse(output.getAll().contains("private-read-detail"));
        assertFalse(output.getAll().contains("private-cleanup-detail"));
    }
}
