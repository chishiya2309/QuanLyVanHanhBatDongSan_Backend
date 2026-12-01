package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl;

import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.ProrateMode;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.PropertyMessages;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.UpdateHostBillingSettingsRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.HostBillingSettingsResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.ProratePreviewResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.AuthFailure;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.BadRequestException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.ResourceNotFoundException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.Host;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.HostNotificationSettings;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.SessionIdentity;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.HostNotificationSettingsRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.HostRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.AuthorizationService;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.HostBillingSettingsService;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.ProrateCalculator;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.YearMonth;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class HostBillingSettingsServiceImpl implements HostBillingSettingsService {
    private static final int DEFAULT_INVOICE_DUE_DAYS = 5;
    private static final int MAX_INVOICE_DUE_DAYS = 90;
    private static final ProrateMode DEFAULT_PRORATE_MODE = ProrateMode.ACTUAL_MONTH_DAYS;

    private static final String BILLING_DUE_DAYS_INVALID = "BILLING_DUE_DAYS_INVALID";
    private static final String BILLING_PRORATE_MODE_INVALID = "BILLING_PRORATE_MODE_INVALID";
    private static final String BILLING_PRORATE_PREVIEW_INVALID = "BILLING_PRORATE_PREVIEW_INVALID";

    private final AuthorizationService authorizationService;
    private final HostRepository hostRepository;
    private final HostNotificationSettingsRepository notificationSettingsRepository;

    @Override
    @Transactional(readOnly = true)
    public HostBillingSettingsResponse getSettings(SessionIdentity identity) {
        UUID hostId = HostExpirySettingsServiceImpl.hostId(identity, authorizationService);
        Host host = hostRepository.findById(hostId)
                .orElseThrow(() -> new AuthFailure(HttpStatus.FORBIDDEN, PropertyMessages.FORBIDDEN));
        HostNotificationSettings settings = notificationSettingsRepository.getOrDefault(hostId);

        int dueDays = settings.getInvoiceDueDays() >= 1 ? settings.getInvoiceDueDays() : DEFAULT_INVOICE_DUE_DAYS;
        ProrateMode mode = settings.getProrateMode() != null ? settings.getProrateMode() : DEFAULT_PRORATE_MODE;
        return new HostBillingSettingsResponse(dueDays, mode, host.isAutoDraftEnabled(), settings.getUpdatedAt());
    }

    @Override
    @Transactional
    public HostBillingSettingsResponse updateSettings(
            SessionIdentity identity,
            UpdateHostBillingSettingsRequest request) {
        UUID hostId = HostExpirySettingsServiceImpl.hostId(identity, authorizationService);
        if (request == null || request.invoiceDueDays() == null
                || request.invoiceDueDays() < 1 || request.invoiceDueDays() > MAX_INVOICE_DUE_DAYS) {
            throw new BadRequestException(BILLING_DUE_DAYS_INVALID);
        }
        ProrateMode mode = ProrateMode.fromValue(request.prorateMode());
        if (mode == null) {
            throw new BadRequestException(BILLING_PRORATE_MODE_INVALID);
        }
        boolean autoDraft = Boolean.TRUE.equals(request.autoDraft());
        return persistAtomically(hostId, request.invoiceDueDays(), mode, autoDraft);
    }

    @Override
    @Transactional
    public HostBillingSettingsResponse resetSettings(SessionIdentity identity) {
        UUID hostId = HostExpirySettingsServiceImpl.hostId(identity, authorizationService);
        return persistAtomically(hostId, DEFAULT_INVOICE_DUE_DAYS, DEFAULT_PRORATE_MODE, true);
    }

    @Override
    @Transactional(readOnly = true)
    public ProratePreviewResponse previewProrate(
            SessionIdentity identity,
            BigDecimal monthlyRent,
            int stayedDays,
            int year,
            int month) {
        HostExpirySettingsServiceImpl.hostId(identity, authorizationService);
        if (year < 2000 || year > 2100 || month < 1 || month > 12) {
            throw new BadRequestException(BILLING_PRORATE_PREVIEW_INVALID);
        }
        YearMonth yearMonth = YearMonth.of(year, month);
        long actualAmount = ProrateCalculator.calculate(monthlyRent, stayedDays, yearMonth, ProrateMode.ACTUAL_MONTH_DAYS);
        long thirtyDayAmount = ProrateCalculator.calculate(monthlyRent, stayedDays, yearMonth, ProrateMode.THIRTY_DAY_MONTH);
        return new ProratePreviewResponse(
                monthlyRent,
                stayedDays,
                year,
                month,
                yearMonth.lengthOfMonth(),
                actualAmount,
                thirtyDayAmount
        );
    }

    private HostBillingSettingsResponse persistAtomically(
            UUID hostId,
            int invoiceDueDays,
            ProrateMode prorateMode,
            boolean autoDraft) {
        Instant now = Instant.now();
        int updatedRows = hostRepository.updateAutoDraftEnabled(hostId, autoDraft, now);
        if (updatedRows != 1) {
            throw new ResourceNotFoundException("HOST_NOT_FOUND");
        }
        HostNotificationSettings settings = notificationSettingsRepository.findById(hostId)
                .orElseGet(() -> HostNotificationSettings.defaults(hostId));
        settings.setInvoiceDueDays(invoiceDueDays);
        settings.setProrateMode(prorateMode);
        settings.setUpdatedAt(now);
        notificationSettingsRepository.save(settings);

        return new HostBillingSettingsResponse(invoiceDueDays, prorateMode, autoDraft, now);
    }
}
