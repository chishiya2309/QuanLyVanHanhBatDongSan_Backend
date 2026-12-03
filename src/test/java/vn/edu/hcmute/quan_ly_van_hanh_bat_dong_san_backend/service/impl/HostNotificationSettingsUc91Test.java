package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AccountRole;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.ProrateMode;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.UpdateHostNotificationSettingsRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.HostNotificationSettingsResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.AuthFailure;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.BadRequestException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.ResourceNotFoundException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.HostNotificationSettings;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.Principal;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.ScopedQuery;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.SessionIdentity;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.HostNotificationSettingsRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.HostRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.AuthorizationService;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class HostNotificationSettingsUc91Test {
    @Mock
    private AuthorizationService authorizationService;

    @Mock
    private HostRepository hostRepository;

    @Mock
    private HostNotificationSettingsRepository notificationSettingsRepository;

    private HostNotificationSettingsServiceImpl service;
    private UUID hostId;
    private SessionIdentity hostIdentity;

    @BeforeEach
    void setUp() {
        service = new HostNotificationSettingsServiceImpl(
                authorizationService, hostRepository, notificationSettingsRepository);
        hostId = UUID.randomUUID();
        Principal principal = new Principal(UUID.randomUUID(), AccountRole.HOST, hostId, null);
        hostIdentity = new SessionIdentity(UUID.randomUUID(), principal, "host_uc91");
        lenient().when(authorizationService.scopedQuery(principal))
                .thenReturn(new ScopedQuery(hostId, null, null, 0, 20));
    }

    @Test
    void tcUc91_01_validUpdate_preservesUc89AndUc90FieldsAndBackwardCompatibleBooleans() {
        HostNotificationSettings existing = HostNotificationSettings.defaults(hostId);
        existing.setContractReminderDays("45,30,15");
        existing.setInvoiceDueDays(10);
        existing.setProrateMode(ProrateMode.THIRTY_DAY_MONTH);

        when(hostRepository.existsById(hostId)).thenReturn(true);
        when(notificationSettingsRepository.findById(hostId)).thenReturn(Optional.of(existing));
        when(notificationSettingsRepository.save(any(HostNotificationSettings.class)))
                .thenAnswer(inv -> inv.getArgument(0));

        // Null paymentReminderEnabled / overdueAlertEnabled must preserve existing true values
        HostNotificationSettingsResponse res = service.updateSettings(hostIdentity,
                new UpdateHostNotificationSettingsRequest(false, true, null, 2, null, true));

        assertThat(res.billingReminderEnabled()).isFalse();
        assertThat(res.newInvoiceNotificationEnabled()).isTrue();
        assertThat(res.paymentReminderEnabled()).isTrue();
        assertThat(res.paymentReminderDays()).isEqualTo(2);
        assertThat(res.overdueAlertEnabled()).isTrue();
        assertThat(res.emailEnabled()).isTrue();

        assertThat(existing.getContractReminderDays()).isEqualTo("45,30,15");
        assertThat(existing.getInvoiceDueDays()).isEqualTo(10);
        assertThat(existing.getProrateMode()).isEqualTo(ProrateMode.THIRTY_DAY_MONTH);
    }

    @Test
    void tcUc91_02_disableEmail_savesEmailEnabledFalse() {
        when(hostRepository.existsById(hostId)).thenReturn(true);
        when(notificationSettingsRepository.findById(hostId)).thenReturn(Optional.empty());
        when(notificationSettingsRepository.save(any(HostNotificationSettings.class)))
                .thenAnswer(inv -> inv.getArgument(0));

        HostNotificationSettingsResponse res = service.updateSettings(hostIdentity,
                new UpdateHostNotificationSettingsRequest(true, true, true, 3, true, false));

        assertThat(res.emailEnabled()).isFalse();
    }

    @Test
    void tcUc91_03_resetToDefault_setsAllTrueAndDays3() {
        HostNotificationSettings existing = HostNotificationSettings.defaults(hostId);
        existing.setEmailEnabled(false);
        existing.setBillingReminderEnabled(false);
        existing.setPaymentReminderDays(0);
        existing.setContractReminderDays("60,30");

        when(hostRepository.existsById(hostId)).thenReturn(true);
        when(notificationSettingsRepository.findById(hostId)).thenReturn(Optional.of(existing));
        when(notificationSettingsRepository.save(any(HostNotificationSettings.class)))
                .thenAnswer(inv -> inv.getArgument(0));

        HostNotificationSettingsResponse res = service.resetSettings(hostIdentity);

        assertThat(res.billingReminderEnabled()).isTrue();
        assertThat(res.newInvoiceNotificationEnabled()).isTrue();
        assertThat(res.paymentReminderEnabled()).isTrue();
        assertThat(res.paymentReminderDays()).isEqualTo(3);
        assertThat(res.overdueAlertEnabled()).isTrue();
        assertThat(res.emailEnabled()).isTrue();
        assertThat(existing.getContractReminderDays()).isEqualTo("60,30");
    }

    @Test
    void tcUc91_04_negativePaymentReminderDays_throwsInvalidError() {
        assertThatThrownBy(() -> service.updateSettings(hostIdentity,
                new UpdateHostNotificationSettingsRequest(true, true, true, -1, true, true)))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("PAYMENT_REMINDER_DAYS_INVALID");
    }

    @Test
    void tcUc91_05_zeroPaymentReminderDaysBoundary_succeeds() {
        when(hostRepository.existsById(hostId)).thenReturn(true);
        when(notificationSettingsRepository.findById(hostId)).thenReturn(Optional.empty());
        when(notificationSettingsRepository.save(any(HostNotificationSettings.class)))
                .thenAnswer(inv -> inv.getArgument(0));

        HostNotificationSettingsResponse res = service.updateSettings(hostIdentity,
                new UpdateHostNotificationSettingsRequest(true, true, true, 0, true, true));

        assertThat(res.paymentReminderDays()).isEqualTo(0);
    }

    @Test
    void tcUc91_06_customerForbiddenAndMissingHostThrowsNotFound() {
        Principal customerPrincipal = new Principal(UUID.randomUUID(), AccountRole.CUSTOMER, hostId, UUID.randomUUID());
        SessionIdentity customerIdentity = new SessionIdentity(UUID.randomUUID(), customerPrincipal, "cust_uc91");

        assertThatThrownBy(() -> service.getSettings(customerIdentity))
                .isInstanceOf(AuthFailure.class)
                .extracting(ex -> ((AuthFailure) ex).getStatus().value())
                .isEqualTo(403);

        when(hostRepository.existsById(hostId)).thenReturn(false);
        assertThatThrownBy(() -> service.updateSettings(hostIdentity,
                new UpdateHostNotificationSettingsRequest(true, true, true, 3, true, true)))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("HOST_NOT_FOUND");
    }
}
