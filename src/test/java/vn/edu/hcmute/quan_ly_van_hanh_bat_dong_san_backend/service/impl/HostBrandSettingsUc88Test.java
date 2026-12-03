package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl;

import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AccountRole;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.HostBrandSettingsController;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.UpdateHostBrandRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.HostBrandResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.HostLogoUploadResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.AuthFailure;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.BadRequestException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.ConflictException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.GlobalExceptionHandling;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.ServiceUnavailableException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.Account;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.Host;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.BrandInfo;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.Principal;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.ScopedQuery;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.SessionIdentity;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.HostRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.AuthorizationService;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.HostBrandLogoStorageService;

import java.sql.SQLException;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class HostBrandSettingsUc88Test {
    private static final byte[] PNG_BYTES = new byte[]{
            (byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0x00, 0x01, 0x02, 0x03
    };
    private static final byte[] WEBP_BYTES = new byte[]{
            'R', 'I', 'F', 'F', 0x10, 0x00, 0x00, 0x00, 'W', 'E', 'B', 'P', 0x56, 0x50, 0x38, 0x20
    };

    @Mock
    private AuthorizationService authorizationService;

    @Mock
    private HostRepository hostRepository;

    @Mock
    private HostBrandLogoStorageService logoStorageService;

    private HostBrandSettingsServiceImpl service;
    private Account hostAccount;
    private Host host;
    private SessionIdentity hostIdentity;

    @BeforeEach
    void setUp() {
        service = new HostBrandSettingsServiceImpl(authorizationService, hostRepository, logoStorageService);
        hostAccount = new Account("host_login_original", "hashed-password", AccountRole.HOST);
        host = new Host(hostAccount, new BrandInfo(
                "RentOps Old Brand",
                "100 Le Loi",
                "0901234567",
                "old@rentops.vn",
                "https://cdn.rentops.vn/old.png"
        ));
        host.applyBrandLogo("https://cdn.rentops.vn/old.png",
                "hosts/" + host.getId() + "/brand/" + UUID.randomUUID() + ".png");

        Principal principal = new Principal(hostAccount.getId(), AccountRole.HOST, host.getId(), null);
        hostIdentity = new SessionIdentity(UUID.randomUUID(), principal, hostAccount.getLoginName());
        lenient().when(authorizationService.scopedQuery(principal))
                .thenReturn(new ScopedQuery(host.getId(), null, null, 0, 20));
    }

    @AfterEach
    void tearDown() {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    @Test
    void tcUc88_01_uploadValidLogoAndUpdateBrand_keepsAccountUnchangedAndCleansOldLogoAfterCommit() {
        String oldKey = host.getLogoObjectKey();
        String newKey = "hosts/" + host.getId() + "/brand/" + UUID.randomUUID() + ".png";
        String newUrl = "https://s3.ap-southeast-1.amazonaws.com/bucket/" + newKey;

        when(logoStorageService.upload(eq(host.getId()), any(byte[].class), eq("image/png"), eq("png")))
                .thenReturn(new HostLogoUploadResponse(newUrl, newKey, newUrl));
        when(logoStorageService.isValidManagedKeyForHost(host.getId(), newKey)).thenReturn(true);
        when(logoStorageService.presign(newKey)).thenReturn(newUrl);
        when(hostRepository.findById(host.getId())).thenReturn(Optional.of(host));
        when(hostRepository.saveAndFlush(host)).thenReturn(host);

        MockMultipartFile pngFile = new MockMultipartFile("file", "logo.png", "image/png", PNG_BYTES);
        HostLogoUploadResponse uploaded = service.uploadLogo(hostIdentity, pngFile);
        assertThat(uploaded.logoObjectKey()).isEqualTo(newKey);

        TransactionSynchronizationManager.initSynchronization();
        HostBrandResponse updated = service.updateBrand(hostIdentity, new UpdateHostBrandRequest(
                "RentOps New Brand",
                "200 Nguyen Hue, Q1",
                "0912345678",
                "NEW@RentOps.VN",
                uploaded.logoUrl(),
                uploaded.logoObjectKey(),
                false
        ));

        assertThat(updated.businessName()).isEqualTo("RentOps New Brand");
        assertThat(updated.businessEmail()).isEqualTo("new@rentops.vn");
        assertThat(updated.logoObjectKey()).isEqualTo(newKey);
        assertThat(hostAccount.getLoginName()).isEqualTo("host_login_original");

        // Must NOT delete old logo before commit
        verify(logoStorageService, never()).deleteQuietly(oldKey);

        // Trigger afterCommit synchronization
        for (TransactionSynchronization sync : TransactionSynchronizationManager.getSynchronizations()) {
            sync.afterCommit();
        }
        verify(logoStorageService).deleteQuietly(oldKey);
    }

    @Test
    void tcUc88_02_removeLogo_clearsLogoFieldsAndSchedulesCleanup() {
        String oldKey = host.getLogoObjectKey();
        when(hostRepository.findById(host.getId())).thenReturn(Optional.of(host));
        when(hostRepository.saveAndFlush(host)).thenReturn(host);

        HostBrandResponse updated = service.updateBrand(hostIdentity, new UpdateHostBrandRequest(
                "RentOps Plain Text",
                "100 Le Loi",
                "0901234567",
                "old@rentops.vn",
                null,
                null,
                true
        ));

        assertThat(updated.logoUrl()).isNull();
        assertThat(updated.logoObjectKey()).isNull();
        assertThat(host.getLogoUrl()).isNull();
        assertThat(host.getLogoObjectKey()).isNull();
        verify(logoStorageService).deleteQuietly(oldKey);
    }

    @Test
    void tcUc88_03_invalidLogoFormatOrTooLarge_throwsBrandLogoInvalid() {
        MockMultipartFile spoofedPdf = new MockMultipartFile(
                "file", "fake.png", "image/png", "%PDF-1.4 fake pdf content".getBytes());
        assertThatThrownBy(() -> service.uploadLogo(hostIdentity, spoofedPdf))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("BRAND_LOGO_INVALID");

        byte[] oversized = new byte[2 * 1024 * 1024 + 1];
        System.arraycopy(PNG_BYTES, 0, oversized, 0, PNG_BYTES.length);
        MockMultipartFile bigPng = new MockMultipartFile("file", "big.png", "image/png", oversized);
        assertThatThrownBy(() -> service.uploadLogo(hostIdentity, bigPng))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("BRAND_LOGO_INVALID");

        // Valid WEBP should pass validation and delegate to storage
        when(logoStorageService.upload(eq(host.getId()), any(byte[].class), eq("image/webp"), eq("webp")))
                .thenReturn(new HostLogoUploadResponse("https://cdn/w.webp", "hosts/" + host.getId() + "/brand/x.webp", "https://cdn/w.webp"));
        MockMultipartFile webpFile = new MockMultipartFile("file", "logo.webp", "image/webp", WEBP_BYTES);
        assertThat(service.uploadLogo(hostIdentity, webpFile).logoObjectKey()).endsWith(".webp");
    }

    @Test
    void tcUc88_04_s3StorageFailure_returnsHttp503BrandLogoStorageError() throws Exception {
        when(logoStorageService.upload(eq(host.getId()), any(byte[].class), eq("image/png"), eq("png")))
                .thenThrow(new ServiceUnavailableException("BRAND_LOGO_STORAGE_ERROR"));

        MockMvc mockMvc = MockMvcBuilders.standaloneSetup(new HostBrandSettingsController(service))
                .setControllerAdvice(new GlobalExceptionHandling())
                .setCustomArgumentResolvers(new StaticSessionIdentityResolver(hostIdentity))
                .build();

        mockMvc.perform(multipart("/api/v1/host/settings/brand/logo")
                        .file(new MockMultipartFile("file", "logo.png", "image/png", PNG_BYTES)))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.status").value(503))
                .andExpect(jsonPath("$.message").value("BRAND_LOGO_STORAGE_ERROR"));
    }

    @Test
    void tcUc88_05_invalidInputValidationAndDuplicateContactConflict() throws Exception {
        MockMvc mockMvc = MockMvcBuilders.standaloneSetup(new HostBrandSettingsController(service))
                .setControllerAdvice(new GlobalExceptionHandling())
                .setCustomArgumentResolvers(new StaticSessionIdentityResolver(hostIdentity))
                .build();

        mockMvc.perform(put("/api/v1/host/settings/brand")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "businessName": "   ",
                                  "businessPhone": "12",
                                  "businessEmail": "not-an-email",
                                  "removeLogo": false
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.businessName").value("BRAND_NAME_REQUIRED"))
                .andExpect(jsonPath("$.fieldErrors.businessPhone").value("BRAND_CONTACT_INVALID"))
                .andExpect(jsonPath("$.fieldErrors.businessEmail").value("BRAND_CONTACT_INVALID"));

        // Duplicate email -> 409 Conflict and must NOT delete old logo
        String oldKey = host.getLogoObjectKey();
        when(hostRepository.findById(host.getId())).thenReturn(Optional.of(host));
        when(hostRepository.saveAndFlush(host)).thenThrow(new DataIntegrityViolationException(
                "duplicate",
                new ConstraintViolationException("dup", new SQLException("dup", "23505"), "uk_hosts_business_email")));

        assertThatThrownBy(() -> service.updateBrand(hostIdentity, new UpdateHostBrandRequest(
                "RentOps Dup", "Addr", "0901234567", "taken@rentops.vn", null, null, true)))
                .isInstanceOf(ConflictException.class)
                .hasMessage("BRAND_CONTACT_DUPLICATE");
        verify(logoStorageService, never()).deleteQuietly(oldKey);
    }

    @Test
    void tcUc88_06_idorLogoObjectKeyRejectedAndCustomerForbidden() {
        UUID otherHostId = UUID.randomUUID();
        String otherHostKey = "hosts/" + otherHostId + "/brand/" + UUID.randomUUID() + ".png";
        when(hostRepository.findById(host.getId())).thenReturn(Optional.of(host));
        when(logoStorageService.isValidManagedKeyForHost(host.getId(), otherHostKey)).thenReturn(false);

        assertThatThrownBy(() -> service.updateBrand(hostIdentity, new UpdateHostBrandRequest(
                "RentOps Brand", "Addr", "0901234567", "old@rentops.vn",
                "https://evil/logo.png", otherHostKey, false)))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("BRAND_LOGO_INVALID");
        verify(logoStorageService, never()).deleteQuietly(any());

        // Customer role rejected with 403 FORBIDDEN
        Account customerAccount = new Account("cust1", "hash", AccountRole.CUSTOMER);
        Principal customerPrincipal = new Principal(customerAccount.getId(), AccountRole.CUSTOMER, host.getId(), UUID.randomUUID());
        SessionIdentity customerIdentity = new SessionIdentity(UUID.randomUUID(), customerPrincipal, "cust1");

        assertThatThrownBy(() -> service.getBrand(customerIdentity))
                .isInstanceOf(AuthFailure.class)
                .extracting(ex -> ((AuthFailure) ex).getStatus().value())
                .isEqualTo(403);
    }

    private static final class StaticSessionIdentityResolver implements org.springframework.web.method.support.HandlerMethodArgumentResolver {
        private final SessionIdentity identity;

        private StaticSessionIdentityResolver(SessionIdentity identity) {
            this.identity = identity;
        }

        @Override
        public boolean supportsParameter(org.springframework.core.MethodParameter parameter) {
            return SessionIdentity.class.isAssignableFrom(parameter.getParameterType());
        }

        @Override
        public Object resolveArgument(org.springframework.core.MethodParameter parameter,
                                      org.springframework.web.method.support.ModelAndViewContainer mavContainer,
                                      org.springframework.web.context.request.NativeWebRequest webRequest,
                                      org.springframework.web.bind.support.WebDataBinderFactory binderFactory) {
            return identity;
        }
    }
}
