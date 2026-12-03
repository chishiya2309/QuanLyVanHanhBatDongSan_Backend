package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AccountRole;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.UpdateContractReminderSettingsRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.ContractReminderSettingsResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.AuthFailure;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.BadRequestException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.HostNotificationSettings;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.Principal;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.ScopedQuery;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.SessionIdentity;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.HostNotificationSettingsRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.HostRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.AuthorizationService;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class HostContractSettingsUc89Test {
    @Mock
    private AuthorizationService authorizationService;

    @Mock
    private HostRepository hostRepository;

    @Mock
    private HostNotificationSettingsRepository notificationSettingsRepository;

    private HostContractSettingsServiceImpl service;
    private UUID hostId;
    private SessionIdentity hostIdentity;

    @BeforeEach
    void setUp() {
        service = new HostContractSettingsServiceImpl(
                authorizationService, hostRepository, notificationSettingsRepository);
        hostId = UUID.randomUUID();
        UUID accountId = UUID.randomUUID();
        Principal principal = new Principal(accountId, AccountRole.HOST, hostId, null);
        hostIdentity = new SessionIdentity(UUID.randomUUID(), principal, "host_uc89");
        lenient().when(authorizationService.scopedQuery(principal))
                .thenReturn(new ScopedQuery(hostId, null, null, 0, 20));
    }

    @Test
    void tcUc89_01_validUpdate_syncsHostThresholdAndUpsertsNotificationSettings() {
        when(notificationSettingsRepository.findById(hostId)).thenReturn(Optional.empty());
        when(hostRepository.updateExpiryThreshold(hostId, 45)).thenReturn(1);
        when(notificationSettingsRepository.save(any(HostNotificationSettings.class)))
                .thenAnswer(inv -> inv.getArgument(0));

        ContractReminderSettingsResponse res = service.updateSettings(hostIdentity,
                new UpdateContractReminderSettingsRequest(45, true, List.of(7, 45, 1, 30, 15)));

        assertThat(res.expiryThresholdDays()).isEqualTo(45);
        assertThat(res.contractReminderEnabled()).isTrue();
        assertThat(res.contractReminderDays()).containsExactly(45, 30, 15, 7, 1);

        verify(hostRepository).updateExpiryThreshold(hostId, 45);
        ArgumentCaptor<HostNotificationSettings> captor = ArgumentCaptor.forClass(HostNotificationSettings.class);
        verify(notificationSettingsRepository).save(captor.capture());
        assertThat(captor.getValue().getHostId()).isEqualTo(hostId);
        assertThat(captor.getValue().isContractReminderEnabled()).isTrue();
        assertThat(captor.getValue().getContractReminderDays()).isEqualTo("45,30,15,7,1");
    }

    @Test
    void tcUc89_02_disableReminderAndLowerThreshold_autoFiltersOldMilestonesWithoutError() {
        HostNotificationSettings existing = HostNotificationSettings.defaults(hostId);
        existing.setContractReminderDays("30,15,7");
        when(notificationSettingsRepository.findById(hostId)).thenReturn(Optional.of(existing));
        when(hostRepository.updateExpiryThreshold(hostId, 10)).thenReturn(1);
        when(notificationSettingsRepository.save(any(HostNotificationSettings.class)))
                .thenAnswer(inv -> inv.getArgument(0));

        ContractReminderSettingsResponse res = service.updateSettings(hostIdentity,
                new UpdateContractReminderSettingsRequest(10, false, List.of(30, 15, 7)));

        assertThat(res.expiryThresholdDays()).isEqualTo(10);
        assertThat(res.contractReminderEnabled()).isFalse();
        assertThat(res.contractReminderDays()).containsExactly(7);
        assertThat(existing.getContractReminderDays()).isEqualTo("7");
    }

    @Test
    void tcUc89_03_resetToDefault_sets30DaysAndStandardFiveMilestones() {
        when(notificationSettingsRepository.findById(hostId)).thenReturn(Optional.empty());
        when(hostRepository.updateExpiryThreshold(hostId, 30)).thenReturn(1);
        when(notificationSettingsRepository.save(any(HostNotificationSettings.class)))
                .thenAnswer(inv -> inv.getArgument(0));

        ContractReminderSettingsResponse res = service.resetSettings(hostIdentity);

        assertThat(res.expiryThresholdDays()).isEqualTo(30);
        assertThat(res.contractReminderEnabled()).isTrue();
        assertThat(res.contractReminderDays()).containsExactly(30, 15, 7, 3, 1);
        verify(hostRepository).updateExpiryThreshold(hostId, 30);
    }

    @Test
    void tcUc89_04_invalidInputs_throwExpectedErrorCodes() {
        assertThatThrownBy(() -> service.updateSettings(hostIdentity,
                new UpdateContractReminderSettingsRequest(0, true, List.of(7))))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("CONTRACT_THRESHOLD_INVALID");

        when(notificationSettingsRepository.findById(hostId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.updateSettings(hostIdentity,
                new UpdateContractReminderSettingsRequest(30, true, List.of(15, 15))))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("CONTRACT_REMINDER_DAYS_INVALID");

        assertThatThrownBy(() -> service.updateSettings(hostIdentity,
                new UpdateContractReminderSettingsRequest(30, true, List.of(7, 0))))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("CONTRACT_REMINDER_DAYS_INVALID");

        assertThatThrownBy(() -> service.updateSettings(hostIdentity,
                new UpdateContractReminderSettingsRequest(30, true, List.of(30, 20, 15, 10, 5, 1))))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("CONTRACT_REMINDER_DAYS_LIMIT_EXCEEDED");
    }

    @Test
    void tcUc89_05_milestoneExceedsThreshold_throwsContractReminderExceedsThreshold() {
        when(notificationSettingsRepository.findById(hostId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.updateSettings(hostIdentity,
                new UpdateContractReminderSettingsRequest(30, true, List.of(45, 15))))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("CONTRACT_REMINDER_EXCEEDS_THRESHOLD");
    }

    @Test
    void tcUc89_06_customerForbiddenAndHostIsolated() {
        Principal customerPrincipal = new Principal(UUID.randomUUID(), AccountRole.CUSTOMER, hostId, UUID.randomUUID());
        SessionIdentity customerIdentity = new SessionIdentity(UUID.randomUUID(), customerPrincipal, "cust_uc89");

        assertThatThrownBy(() -> service.getSettings(customerIdentity))
                .isInstanceOf(AuthFailure.class)
                .extracting(ex -> ((AuthFailure) ex).getStatus().value())
                .isEqualTo(403);
    }
}
