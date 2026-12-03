package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl;

import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.PropertyMessages;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.UpdateContractReminderSettingsRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.ContractReminderSettingsResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.AuthFailure;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.BadRequestException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.ResourceNotFoundException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.Host;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.HostNotificationSettings;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.SessionIdentity;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.HostNotificationSettingsRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.HostRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.AuthorizationService;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.HostContractSettingsService;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class HostContractSettingsServiceImpl implements HostContractSettingsService {
    private static final int DEFAULT_THRESHOLD_DAYS = 30;
    private static final int MAX_THRESHOLD_DAYS = 365;
    private static final int MAX_REMINDER_MILESTONES = 5;
    private static final List<Integer> DEFAULT_REMINDER_DAYS = List.of(30, 15, 7, 3, 1);

    private static final String CONTRACT_THRESHOLD_INVALID = "CONTRACT_THRESHOLD_INVALID";
    private static final String CONTRACT_REMINDER_DAYS_INVALID = "CONTRACT_REMINDER_DAYS_INVALID";
    private static final String CONTRACT_REMINDER_DAYS_LIMIT_EXCEEDED = "CONTRACT_REMINDER_DAYS_LIMIT_EXCEEDED";
    private static final String CONTRACT_REMINDER_EXCEEDS_THRESHOLD = "CONTRACT_REMINDER_EXCEEDS_THRESHOLD";

    private final AuthorizationService authorizationService;
    private final HostRepository hostRepository;
    private final HostNotificationSettingsRepository notificationSettingsRepository;

    @Override
    @Transactional(readOnly = true)
    public ContractReminderSettingsResponse getSettings(SessionIdentity identity) {
        UUID hostId = HostExpirySettingsServiceImpl.hostId(identity, authorizationService);
        Host host = hostRepository.findById(hostId)
                .orElseThrow(() -> new AuthFailure(HttpStatus.FORBIDDEN, PropertyMessages.FORBIDDEN));
        HostNotificationSettings settings = notificationSettingsRepository.getOrDefault(hostId);

        int threshold = (host.getExpiryThresholdDays() != null && host.getExpiryThresholdDays() >= 1)
                ? host.getExpiryThresholdDays()
                : DEFAULT_THRESHOLD_DAYS;
        List<Integer> parsedDays = parseCsvDays(settings.getContractReminderDays());
        return new ContractReminderSettingsResponse(
                threshold,
                settings.isContractReminderEnabled(),
                parsedDays,
                settings.getUpdatedAt()
        );
    }

    @Override
    @Transactional
    public ContractReminderSettingsResponse updateSettings(
            SessionIdentity identity,
            UpdateContractReminderSettingsRequest request) {
        UUID hostId = HostExpirySettingsServiceImpl.hostId(identity, authorizationService);
        if (request == null || request.expiryThresholdDays() == null
                || request.expiryThresholdDays() < 1 || request.expiryThresholdDays() > MAX_THRESHOLD_DAYS) {
            throw new BadRequestException(CONTRACT_THRESHOLD_INVALID);
        }
        int threshold = request.expiryThresholdDays();
        boolean enabled = Boolean.TRUE.equals(request.contractReminderEnabled());

        HostNotificationSettings settings = notificationSettingsRepository.findById(hostId)
                .orElseGet(() -> HostNotificationSettings.defaults(hostId));

        List<Integer> normalizedDays;
        if (enabled) {
            normalizedDays = validateAndNormalizeEnabledDays(request.contractReminderDays(), threshold);
        } else {
            List<Integer> source = (request.contractReminderDays() != null && !request.contractReminderDays().isEmpty())
                    ? request.contractReminderDays()
                    : parseCsvDays(settings.getContractReminderDays());
            normalizedDays = sanitizeDisabledDays(source, threshold);
        }

        return persistAtomically(hostId, settings, threshold, enabled, normalizedDays);
    }

    @Override
    @Transactional
    public ContractReminderSettingsResponse resetSettings(SessionIdentity identity) {
        UUID hostId = HostExpirySettingsServiceImpl.hostId(identity, authorizationService);
        HostNotificationSettings settings = notificationSettingsRepository.findById(hostId)
                .orElseGet(() -> HostNotificationSettings.defaults(hostId));
        return persistAtomically(hostId, settings, DEFAULT_THRESHOLD_DAYS, true, DEFAULT_REMINDER_DAYS);
    }

    private ContractReminderSettingsResponse persistAtomically(
            UUID hostId,
            HostNotificationSettings settings,
            int threshold,
            boolean enabled,
            List<Integer> normalizedDays) {
        int updatedRows = hostRepository.updateExpiryThreshold(hostId, threshold);
        if (updatedRows != 1) {
            throw new ResourceNotFoundException("HOST_NOT_FOUND");
        }
        Instant now = Instant.now();
        settings.setContractReminderEnabled(enabled);
        settings.setContractReminderDays(toCsv(normalizedDays));
        settings.setUpdatedAt(now);
        notificationSettingsRepository.save(settings);

        return new ContractReminderSettingsResponse(threshold, enabled, normalizedDays, now);
    }

    private static List<Integer> validateAndNormalizeEnabledDays(List<Integer> rawDays, int threshold) {
        if (rawDays == null || rawDays.isEmpty()) {
            throw new BadRequestException(CONTRACT_REMINDER_DAYS_INVALID);
        }
        if (rawDays.size() > MAX_REMINDER_MILESTONES) {
            throw new BadRequestException(CONTRACT_REMINDER_DAYS_LIMIT_EXCEEDED);
        }
        Set<Integer> seen = new HashSet<>();
        int maxDay = 0;
        for (Integer day : rawDays) {
            if (day == null || day <= 0 || !seen.add(day)) {
                throw new BadRequestException(CONTRACT_REMINDER_DAYS_INVALID);
            }
            if (day > maxDay) {
                maxDay = day;
            }
        }
        if (maxDay > threshold) {
            throw new BadRequestException(CONTRACT_REMINDER_EXCEEDS_THRESHOLD);
        }
        return seen.stream()
                .sorted(Comparator.reverseOrder())
                .toList();
    }

    private static List<Integer> sanitizeDisabledDays(List<Integer> source, int threshold) {
        List<Integer> filtered = source == null ? List.of() : source.stream()
                .filter(day -> day != null && day > 0 && day <= threshold)
                .distinct()
                .sorted(Comparator.reverseOrder())
                .limit(MAX_REMINDER_MILESTONES)
                .toList();
        if (filtered.isEmpty()) {
            return List.of(Math.min(7, threshold));
        }
        return filtered;
    }

    private static List<Integer> parseCsvDays(String csv) {
        if (csv == null || csv.isBlank()) {
            return List.of();
        }
        List<Integer> result = new ArrayList<>();
        for (String token : csv.split(",")) {
            String trimmed = token.trim();
            if (trimmed.isEmpty()) {
                continue;
            }
            try {
                int val = Integer.parseInt(trimmed);
                if (val > 0 && !result.contains(val)) {
                    result.add(val);
                }
            } catch (NumberFormatException ignored) {
                // Skip malformed legacy tokens safely
            }
        }
        result.sort(Comparator.reverseOrder());
        return List.copyOf(result);
    }

    private static String toCsv(List<Integer> days) {
        return days.stream().map(String::valueOf).collect(Collectors.joining(","));
    }
}
