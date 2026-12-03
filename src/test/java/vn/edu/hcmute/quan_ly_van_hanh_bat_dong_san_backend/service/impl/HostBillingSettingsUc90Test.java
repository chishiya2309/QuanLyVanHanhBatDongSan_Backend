package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AccountRole;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.ProrateMode;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.UpdateHostBillingSettingsRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.HostBillingSettingsResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.ProratePreviewResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.AuthFailure;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.BadRequestException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.HostNotificationSettings;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.Principal;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.ScopedQuery;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.SessionIdentity;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.HostNotificationSettingsRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.HostRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.AuthorizationService;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class HostBillingSettingsUc90Test {
    @Mock
    private AuthorizationService authorizationService;

    @Mock
    private HostRepository hostRepository;

    @Mock
    private HostNotificationSettingsRepository notificationSettingsRepository;

    private HostBillingSettingsServiceImpl service;
    private UUID hostId;
    private SessionIdentity hostIdentity;

    @BeforeEach
    void setUp() {
        service = new HostBillingSettingsServiceImpl(
                authorizationService, hostRepository, notificationSettingsRepository);
        hostId = UUID.randomUUID();
        Principal principal = new Principal(UUID.randomUUID(), AccountRole.HOST, hostId, null);
        hostIdentity = new SessionIdentity(UUID.randomUUID(), principal, "host_uc90");
        lenient().when(authorizationService.scopedQuery(principal))
                .thenReturn(new ScopedQuery(hostId, null, null, 0, 20));
    }

    @Test
    void tcUc90_01_validUpdate_syncsHostAutoDraftAndUpsertsNotificationSettings() {
        when(hostRepository.updateAutoDraftEnabled(eq(hostId), eq(true), any(Instant.class))).thenReturn(1);
        when(notificationSettingsRepository.findById(hostId)).thenReturn(Optional.empty());
        when(notificationSettingsRepository.save(any(HostNotificationSettings.class)))
                .thenAnswer(inv -> inv.getArgument(0));

        HostBillingSettingsResponse res = service.updateSettings(hostIdentity,
                new UpdateHostBillingSettingsRequest(7, "THIRTY_DAY_MONTH", true));

        assertThat(res.invoiceDueDays()).isEqualTo(7);
        assertThat(res.prorateMode()).isEqualTo(ProrateMode.THIRTY_DAY_MONTH);
        assertThat(res.autoDraft()).isTrue();

        verify(hostRepository).updateAutoDraftEnabled(eq(hostId), eq(true), any(Instant.class));
        ArgumentCaptor<HostNotificationSettings> captor = ArgumentCaptor.forClass(HostNotificationSettings.class);
        verify(notificationSettingsRepository).save(captor.capture());
        assertThat(captor.getValue().getInvoiceDueDays()).isEqualTo(7);
        assertThat(captor.getValue().getProrateMode()).isEqualTo(ProrateMode.THIRTY_DAY_MONTH);
    }

    @Test
    void tcUc90_02_prorateRoundingAccuracy_februaryAndMarch() {
        BigDecimal rent = new BigDecimal("3000000");

        ProratePreviewResponse feb = service.previewProrate(hostIdentity, rent, 10, 2026, 2);
        assertThat(feb.daysInMonth()).isEqualTo(28);
        assertThat(feb.actualMonthDaysAmount()).isEqualTo(1_071_429L);
        assertThat(feb.thirtyDayMonthAmount()).isEqualTo(1_000_000L);

        ProratePreviewResponse mar = service.previewProrate(hostIdentity, rent, 10, 2026, 3);
        assertThat(mar.daysInMonth()).isEqualTo(31);
        assertThat(mar.actualMonthDaysAmount()).isEqualTo(967_742L);
        assertThat(mar.thirtyDayMonthAmount()).isEqualTo(1_000_000L);
    }

    @Test
    void tcUc90_03_resetToDefault_setsDueDays5ActualMonthAndAutoDraftTrue() {
        when(hostRepository.updateAutoDraftEnabled(eq(hostId), eq(true), any(Instant.class))).thenReturn(1);
        when(notificationSettingsRepository.findById(hostId)).thenReturn(Optional.empty());
        when(notificationSettingsRepository.save(any(HostNotificationSettings.class)))
                .thenAnswer(inv -> inv.getArgument(0));

        HostBillingSettingsResponse res = service.resetSettings(hostIdentity);

        assertThat(res.invoiceDueDays()).isEqualTo(5);
        assertThat(res.prorateMode()).isEqualTo(ProrateMode.ACTUAL_MONTH_DAYS);
        assertThat(res.autoDraft()).isTrue();
    }

    @Test
    void tcUc90_04_invalidDueDaysAndInvalidProrateModeAndPreviewBounds_throwExpectedCodes() {
        assertThatThrownBy(() -> service.updateSettings(hostIdentity,
                new UpdateHostBillingSettingsRequest(0, "ACTUAL_MONTH_DAYS", true)))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("BILLING_DUE_DAYS_INVALID");

        assertThatThrownBy(() -> service.updateSettings(hostIdentity,
                new UpdateHostBillingSettingsRequest(-3, "ACTUAL_MONTH_DAYS", true)))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("BILLING_DUE_DAYS_INVALID");

        assertThatThrownBy(() -> service.updateSettings(hostIdentity,
                new UpdateHostBillingSettingsRequest(5, "INVALID_ENUM", true)))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("BILLING_PRORATE_MODE_INVALID");

        assertThatThrownBy(() -> service.previewProrate(hostIdentity, new BigDecimal("3000000"), 30, 2026, 2))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("BILLING_PRORATE_PREVIEW_INVALID");

        assertThatThrownBy(() -> service.previewProrate(hostIdentity, new BigDecimal("-1"), 10, 2026, 2))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("BILLING_PRORATE_PREVIEW_INVALID");
    }

    @Test
    void tcUc90_05_updatePreservesOtherSettingsFields() {
        HostNotificationSettings existing = HostNotificationSettings.defaults(hostId);
        existing.setContractReminderDays("45,30,15");
        existing.setEmailEnabled(false);

        when(hostRepository.updateAutoDraftEnabled(eq(hostId), eq(false), any(Instant.class))).thenReturn(1);
        when(notificationSettingsRepository.findById(hostId)).thenReturn(Optional.of(existing));
        when(notificationSettingsRepository.save(any(HostNotificationSettings.class)))
                .thenAnswer(inv -> inv.getArgument(0));

        service.updateSettings(hostIdentity, new UpdateHostBillingSettingsRequest(10, "THIRTY_DAY_MONTH", false));

        assertThat(existing.getContractReminderDays()).isEqualTo("45,30,15");
        assertThat(existing.isEmailEnabled()).isFalse();
        assertThat(existing.getInvoiceDueDays()).isEqualTo(10);
        assertThat(existing.getProrateMode()).isEqualTo(ProrateMode.THIRTY_DAY_MONTH);
    }

    @Test
    void tcUc90_06_customerForbidden() {
        Principal customerPrincipal = new Principal(UUID.randomUUID(), AccountRole.CUSTOMER, hostId, UUID.randomUUID());
        SessionIdentity customerIdentity = new SessionIdentity(UUID.randomUUID(), customerPrincipal, "cust_uc90");

        assertThatThrownBy(() -> service.getSettings(customerIdentity))
                .isInstanceOf(AuthFailure.class)
                .extracting(ex -> ((AuthFailure) ex).getStatus().value())
                .isEqualTo(403);
    }
}
