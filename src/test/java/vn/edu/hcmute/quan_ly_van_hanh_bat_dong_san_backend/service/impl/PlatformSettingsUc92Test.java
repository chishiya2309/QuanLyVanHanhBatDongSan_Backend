package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import tools.jackson.databind.ObjectMapper;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AccountRole;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.SettingType;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.PlatformSettingsController;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.PlatformSettingResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.AuthFailure;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.BadRequestException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.GlobalExceptionHandling;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.ResourceNotFoundException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.Account;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.PlatformSetting;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.Principal;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.SessionIdentity;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.AccountRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.PlatformSettingRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class PlatformSettingsUc92Test {
    @Mock
    private PlatformSettingRepository settingRepository;

    @Mock
    private AccountRepository accountRepository;

    private PlatformServiceImpl service;
    private Account adminAccount;
    private SessionIdentity adminIdentity;

    @BeforeEach
    void setUp() {
        service = new PlatformServiceImpl(settingRepository, accountRepository, new ObjectMapper());
        adminAccount = new Account("admin_uc92", "hashed", AccountRole.ADMIN);
        Principal principal = new Principal(adminAccount.getId(), AccountRole.ADMIN, null, null);
        adminIdentity = new SessionIdentity(UUID.randomUUID(), principal, adminAccount.getLoginName());
    }

    @AfterEach
    void tearDown() {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    @Test
    void tcUc92_01_updateSetting_hotReloadsCacheAfterCommitAndSupportsDottedPathKey() throws Exception {
        PlatformSetting maintenance = new PlatformSetting(
                "platform.maintenance.enabled", "false", "false", SettingType.BOOLEAN, "Maintenance mode");
        PlatformSetting maxUpload = new PlatformSetting(
                "platform.upload.max_file_size_mb", "5", "5", SettingType.INTEGER, "Max upload MB");

        when(settingRepository.findById("platform.maintenance.enabled")).thenReturn(Optional.of(maintenance));
        when(settingRepository.findById("platform.upload.max_file_size_mb")).thenReturn(Optional.of(maxUpload));
        when(settingRepository.save(any(PlatformSetting.class))).thenAnswer(inv -> inv.getArgument(0));
        when(accountRepository.findById(adminAccount.getId())).thenReturn(Optional.of(adminAccount));

        // Seed cache before update
        assertThat(service.getBoolean("platform.maintenance.enabled", false)).isFalse();

        // Update inside active transaction synchronization -> cache must NOT update before commit
        TransactionSynchronizationManager.initSynchronization();
        PlatformSettingResponse updated = service.updateSetting(adminIdentity, "platform.maintenance.enabled", "TRUE");
        assertThat(updated.value()).isEqualTo("true");
        assertThat(updated.updatedByAccountId()).isEqualTo(adminAccount.getId());
        assertThat(updated.updatedByLoginName()).isEqualTo("admin_uc92");

        for (TransactionSynchronization sync : TransactionSynchronizationManager.getSynchronizations()) {
            sync.afterCommit();
        }
        TransactionSynchronizationManager.clearSynchronization();
        assertThat(service.getBoolean("platform.maintenance.enabled", false)).isTrue();

        // Verify dotted key works through MockMvc PUT /api/v1/admin/platform-settings/{key}
        MockMvc mockMvc = MockMvcBuilders.standaloneSetup(new PlatformSettingsController(service))
                .setControllerAdvice(new GlobalExceptionHandling())
                .setCustomArgumentResolvers(new StaticSessionIdentityResolver(adminIdentity))
                .build();

        mockMvc.perform(put("/api/v1/admin/platform-settings/platform.upload.max_file_size_mb")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"value\":\"10\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.key").value("platform.upload.max_file_size_mb"))
                .andExpect(jsonPath("$.data.value").value("10"));
        assertThat(service.getInt("platform.upload.max_file_size_mb", 5)).isEqualTo(10);
    }

    @Test
    void tcUc92_02_listSettings_filtersByKeywordAndType() {
        PlatformSetting s1 = new PlatformSetting(
                "platform.upload.max_file_size_mb", "5", "5", SettingType.INTEGER, "Giới hạn upload");
        PlatformSetting s2 = new PlatformSetting(
                "platform.maintenance.enabled", "false", "false", SettingType.BOOLEAN, "Bảo trì");
        when(settingRepository.findAllByOrderBySettingKeyAsc()).thenReturn(List.of(s2, s1));

        List<PlatformSettingResponse> res = service.listSettings(adminIdentity, "upload", SettingType.INTEGER);
        assertThat(res).hasSize(1);
        assertThat(res.get(0).key()).isEqualTo("platform.upload.max_file_size_mb");
    }

    @Test
    void tcUc92_03_resetSetting_restoresDefaultValueAndUpdatesCache() {
        PlatformSetting maxUpload = new PlatformSetting(
                "platform.upload.max_file_size_mb", "25", "5", SettingType.INTEGER, "Max upload MB");
        when(settingRepository.findById("platform.upload.max_file_size_mb")).thenReturn(Optional.of(maxUpload));
        when(settingRepository.save(any(PlatformSetting.class))).thenAnswer(inv -> inv.getArgument(0));
        when(accountRepository.findById(adminAccount.getId())).thenReturn(Optional.of(adminAccount));

        PlatformSettingResponse res = service.resetSetting(adminIdentity, "platform.upload.max_file_size_mb");
        assertThat(res.value()).isEqualTo("5");
        assertThat(service.getInt("platform.upload.max_file_size_mb", 0)).isEqualTo(5);
    }

    @Test
    void tcUc92_04_nonAdminForbidden() {
        SessionIdentity hostIdentity = new SessionIdentity(
                UUID.randomUUID(),
                new Principal(UUID.randomUUID(), AccountRole.HOST, UUID.randomUUID(), null),
                "host1");
        SessionIdentity customerIdentity = new SessionIdentity(
                UUID.randomUUID(),
                new Principal(UUID.randomUUID(), AccountRole.CUSTOMER, UUID.randomUUID(), UUID.randomUUID()),
                "cust1");

        assertThatThrownBy(() -> service.listSettings(hostIdentity, null, null))
                .isInstanceOf(AuthFailure.class)
                .extracting(ex -> ((AuthFailure) ex).getStatus().value())
                .isEqualTo(403);

        assertThatThrownBy(() -> service.listSettings(customerIdentity, null, null))
                .isInstanceOf(AuthFailure.class)
                .extracting(ex -> ((AuthFailure) ex).getStatus().value())
                .isEqualTo(403);
    }

    @Test
    void tcUc92_05_invalidTypesAndDomainBounds_throwValueInvalid() {
        PlatformSetting maxUpload = new PlatformSetting(
                "platform.upload.max_file_size_mb", "5", "5", SettingType.INTEGER, "Max upload MB");
        PlatformSetting maintenance = new PlatformSetting(
                "platform.maintenance.enabled", "false", "false", SettingType.BOOLEAN, "Maintenance");
        PlatformSetting emailPolicy = new PlatformSetting(
                "platform.notification.email_sender_policy", "{}", "{}", SettingType.JSON, "Policy");

        when(settingRepository.findById("platform.upload.max_file_size_mb")).thenReturn(Optional.of(maxUpload));
        when(settingRepository.findById("platform.maintenance.enabled")).thenReturn(Optional.of(maintenance));
        when(settingRepository.findById("platform.notification.email_sender_policy")).thenReturn(Optional.of(emailPolicy));

        assertThatThrownBy(() -> service.updateSetting(adminIdentity, "platform.upload.max_file_size_mb", "abc"))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("PLATFORM_SETTING_VALUE_INVALID");

        assertThatThrownBy(() -> service.updateSetting(adminIdentity, "platform.upload.max_file_size_mb", "0"))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("PLATFORM_SETTING_VALUE_INVALID");

        assertThatThrownBy(() -> service.updateSetting(adminIdentity, "platform.maintenance.enabled", "yes"))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("PLATFORM_SETTING_VALUE_INVALID");

        assertThatThrownBy(() -> service.updateSetting(adminIdentity, "platform.notification.email_sender_policy", "{bad json"))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("PLATFORM_SETTING_VALUE_INVALID");

        // Primitive JSON ("123") must also be rejected (must be object or array)
        assertThatThrownBy(() -> service.updateSetting(adminIdentity, "platform.notification.email_sender_policy", "123"))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("PLATFORM_SETTING_VALUE_INVALID");
    }

    @Test
    void tcUc92_06_nonExistentKey_throwsNotFound() {
        when(settingRepository.findById("non.existent.key")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.updateSetting(adminIdentity, "non.existent.key", "123"))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("PLATFORM_SETTING_NOT_FOUND");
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
