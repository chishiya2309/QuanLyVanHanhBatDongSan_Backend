package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.UpdateHostNotificationSettingsRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.HostNotificationSettingsResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.BadRequestException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.ResourceNotFoundException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.HostNotificationSettings;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.SessionIdentity;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.HostNotificationSettingsRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.HostRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.AuthorizationService;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.HostNotificationSettingsService;

import java.time.Instant;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class HostNotificationSettingsServiceImpl implements HostNotificationSettingsService {
    private static final int DEFAULT_PAYMENT_REMINDER_DAYS = 3;
    private static final String PAYMENT_REMINDER_DAYS_INVALID = "PAYMENT_REMINDER_DAYS_INVALID";

    private final AuthorizationService authorizationService;
    private final HostRepository hostRepository;
    private final HostNotificationSettingsRepository notificationSettingsRepository;

    @Override
    @Transactional(readOnly = true)
    public HostNotificationSettingsResponse getSettings(SessionIdentity identity) {
        UUID hostId = HostExpirySettingsServiceImpl.hostId(identity, authorizationService);
        if (!hostRepository.existsById(hostId)) {
            throw new ResourceNotFoundException("HOST_NOT_FOUND");
        }
        HostNotificationSettings settings = notificationSettingsRepository.getOrDefault(hostId);
        return toResponse(settings);
    }

    @Override
    @Transactional
    public HostNotificationSettingsResponse updateSettings(
            SessionIdentity identity,
            UpdateHostNotificationSettingsRequest request) {
        UUID hostId = HostExpirySettingsServiceImpl.hostId(identity, authorizationService);
        if (request == null || request.paymentReminderDays() == null || request.paymentReminderDays() < 0) {
            throw new BadRequestException(PAYMENT_REMINDER_DAYS_INVALID);
        }
        if (!hostRepository.existsById(hostId)) {
            throw new ResourceNotFoundException("HOST_NOT_FOUND");
        }

        HostNotificationSettings settings = notificationSettingsRepository.findById(hostId)
                .orElseGet(() -> HostNotificationSettings.defaults(hostId));

        settings.setBillingReminderEnabled(Boolean.TRUE.equals(request.billingReminderEnabled()));
        settings.setNewInvoiceNotificationEnabled(Boolean.TRUE.equals(request.newInvoiceNotificationEnabled()));
        if (request.paymentReminderEnabled() != null) {
            settings.setPaymentReminderEnabled(request.paymentReminderEnabled());
        }
        settings.setPaymentReminderDays(request.paymentReminderDays());
        if (request.overdueAlertEnabled() != null) {
            settings.setOverdueAlertEnabled(request.overdueAlertEnabled());
        }
        settings.setEmailEnabled(Boolean.TRUE.equals(request.emailEnabled()));
        settings.setUpdatedAt(Instant.now());

        HostNotificationSettings saved = notificationSettingsRepository.save(settings);
        return toResponse(saved);
    }

    @Override
    @Transactional
    public HostNotificationSettingsResponse resetSettings(SessionIdentity identity) {
        UUID hostId = HostExpirySettingsServiceImpl.hostId(identity, authorizationService);
        if (!hostRepository.existsById(hostId)) {
            throw new ResourceNotFoundException("HOST_NOT_FOUND");
        }
        HostNotificationSettings settings = notificationSettingsRepository.findById(hostId)
                .orElseGet(() -> HostNotificationSettings.defaults(hostId));

        settings.setBillingReminderEnabled(true);
        settings.setNewInvoiceNotificationEnabled(true);
        settings.setPaymentReminderEnabled(true);
        settings.setPaymentReminderDays(DEFAULT_PAYMENT_REMINDER_DAYS);
        settings.setOverdueAlertEnabled(true);
        settings.setEmailEnabled(true);
        settings.setUpdatedAt(Instant.now());

        HostNotificationSettings saved = notificationSettingsRepository.save(settings);
        return toResponse(saved);
    }

    private static HostNotificationSettingsResponse toResponse(HostNotificationSettings settings) {
        return new HostNotificationSettingsResponse(
                settings.isBillingReminderEnabled(),
                settings.isNewInvoiceNotificationEnabled(),
                settings.isPaymentReminderEnabled(),
                settings.getPaymentReminderDays(),
                settings.isOverdueAlertEnabled(),
                settings.isEmailEnabled(),
                settings.getUpdatedAt()
        );
    }
}
