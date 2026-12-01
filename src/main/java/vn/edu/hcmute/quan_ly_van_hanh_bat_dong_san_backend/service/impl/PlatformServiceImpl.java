package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AccountRole;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.PropertyMessages;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.SettingType;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.PlatformSettingResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.AuthFailure;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.BadRequestException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.ResourceNotFoundException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.Account;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.PlatformSetting;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.SessionIdentity;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.AccountRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.PlatformSettingRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.PlatformService;

import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class PlatformServiceImpl implements PlatformService {
    private static final String NOT_FOUND_CODE = "PLATFORM_SETTING_NOT_FOUND";
    private static final String VALUE_INVALID_CODE = "PLATFORM_SETTING_VALUE_INVALID";
    private static final int MAX_STRING_LENGTH = 2000;

    private final PlatformSettingRepository settingRepository;
    private final AccountRepository accountRepository;
    private final ObjectMapper objectMapper;

    private final ConcurrentHashMap<String, PlatformSetting> inMemoryCache = new ConcurrentHashMap<>();

    @EventListener(ApplicationReadyEvent.class)
    public void warmUpCache() {
        try {
            List<PlatformSetting> all = settingRepository.findAllByOrderBySettingKeyAsc();
            for (PlatformSetting setting : all) {
                inMemoryCache.put(setting.getSettingKey(), setting);
            }
            log.info("Loaded {} platform settings into in-memory cache", all.size());
        } catch (RuntimeException ex) {
            log.warn("Skipped platform settings cache warm-up: {}", ex.getClass().getSimpleName());
        }
    }

    @Override
    @Transactional(readOnly = true)
    public List<PlatformSettingResponse> listSettings(SessionIdentity identity, String keyword, SettingType type) {
        requireAdminAccountId(identity);
        String normalizedKeyword = keyword == null ? "" : keyword.trim().toLowerCase(Locale.ROOT);
        List<PlatformSetting> all = settingRepository.findAllByOrderBySettingKeyAsc();
        List<PlatformSetting> filtered = all.stream()
                .filter(item -> type == null || item.getSettingType() == type)
                .filter(item -> normalizedKeyword.isEmpty()
                        || item.getSettingKey().toLowerCase(Locale.ROOT).contains(normalizedKeyword)
                        || (item.getDescription() != null
                        && item.getDescription().toLowerCase(Locale.ROOT).contains(normalizedKeyword)))
                .toList();

        Set<UUID> accountIds = filtered.stream()
                .map(PlatformSetting::getUpdatedByAccountId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Map<UUID, String> loginNames = new HashMap<>();
        if (!accountIds.isEmpty()) {
            for (Account account : accountRepository.findAllById(accountIds)) {
                loginNames.put(account.getId(), account.getLoginName());
            }
        }
        return filtered.stream()
                .map(item -> toResponse(item, loginNames.get(item.getUpdatedByAccountId())))
                .toList();
    }

    @Override
    @Transactional
    public PlatformSettingResponse updateSetting(SessionIdentity identity, String key, String value) {
        UUID adminAccountId = requireAdminAccountId(identity);
        return updateSetting(key, value, adminAccountId);
    }

    @Override
    @Transactional
    public PlatformSettingResponse updateSetting(String key, String value, UUID adminAccountId) {
        if (key == null || key.isBlank()) {
            throw new ResourceNotFoundException(NOT_FOUND_CODE);
        }
        PlatformSetting setting = settingRepository.findById(key.trim())
                .orElseThrow(() -> new ResourceNotFoundException(NOT_FOUND_CODE));

        String normalizedValue = validateAndNormalize(setting.getSettingKey(), setting.getSettingType(), value);
        String oldValue = setting.getSettingValue();
        setting.setSettingValue(normalizedValue);
        setting.setUpdatedByAccountId(adminAccountId);
        setting.setUpdatedAt(Instant.now());

        PlatformSetting saved = settingRepository.save(setting);
        scheduleCacheUpdate(saved);
        log.info("Admin {} updated platform setting '{}': '{}' -> '{}'",
                adminAccountId, saved.getSettingKey(), oldValue, normalizedValue);

        String loginName = resolveLoginName(adminAccountId);
        return toResponse(saved, loginName);
    }

    @Override
    @Transactional
    public PlatformSettingResponse resetSetting(SessionIdentity identity, String key) {
        UUID adminAccountId = requireAdminAccountId(identity);
        if (key == null || key.isBlank()) {
            throw new ResourceNotFoundException(NOT_FOUND_CODE);
        }
        PlatformSetting setting = settingRepository.findById(key.trim())
                .orElseThrow(() -> new ResourceNotFoundException(NOT_FOUND_CODE));

        String oldValue = setting.getSettingValue();
        setting.setSettingValue(setting.getDefaultValue());
        setting.setUpdatedByAccountId(adminAccountId);
        setting.setUpdatedAt(Instant.now());

        PlatformSetting saved = settingRepository.save(setting);
        scheduleCacheUpdate(saved);
        log.info("Admin {} reset platform setting '{}': '{}' -> default '{}'",
                adminAccountId, saved.getSettingKey(), oldValue, saved.getDefaultValue());

        String loginName = resolveLoginName(adminAccountId);
        return toResponse(saved, loginName);
    }

    @Override
    public boolean getBoolean(String key, boolean defaultValue) {
        PlatformSetting setting = getCachedOrLoad(key);
        if (setting == null || setting.getSettingValue() == null) {
            return defaultValue;
        }
        String val = setting.getSettingValue().trim().toLowerCase(Locale.ROOT);
        if ("true".equals(val)) return true;
        if ("false".equals(val)) return false;
        return defaultValue;
    }

    @Override
    public int getInt(String key, int defaultValue) {
        PlatformSetting setting = getCachedOrLoad(key);
        if (setting == null || setting.getSettingValue() == null) {
            return defaultValue;
        }
        try {
            return Integer.parseInt(setting.getSettingValue().trim());
        } catch (NumberFormatException ex) {
            return defaultValue;
        }
    }

    @Override
    public String getString(String key, String defaultValue) {
        PlatformSetting setting = getCachedOrLoad(key);
        if (setting == null || setting.getSettingValue() == null) {
            return defaultValue;
        }
        return setting.getSettingValue();
    }

    private PlatformSetting getCachedOrLoad(String key) {
        if (key == null || key.isBlank()) {
            return null;
        }
        PlatformSetting cached = inMemoryCache.get(key);
        if (cached != null) {
            return cached;
        }
        return settingRepository.findById(key).map(found -> {
            inMemoryCache.put(key, found);
            return found;
        }).orElse(null);
    }

    private void scheduleCacheUpdate(PlatformSetting saved) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    inMemoryCache.put(saved.getSettingKey(), saved);
                }
            });
        } else {
            inMemoryCache.put(saved.getSettingKey(), saved);
        }
    }

    private String validateAndNormalize(String key, SettingType type, String rawValue) {
        if (rawValue == null) {
            throw new BadRequestException(VALUE_INVALID_CODE);
        }
        return switch (type) {
            case INTEGER -> validateInteger(key, rawValue);
            case BOOLEAN -> validateBoolean(rawValue);
            case JSON -> validateJson(rawValue);
            case STRING -> {
                if (rawValue.length() > MAX_STRING_LENGTH) {
                    throw new BadRequestException(VALUE_INVALID_CODE);
                }
                yield rawValue;
            }
        };
    }

    private String validateInteger(String key, String rawValue) {
        String trimmed = rawValue.trim();
        if (trimmed.isEmpty()) {
            throw new BadRequestException(VALUE_INVALID_CODE);
        }
        long parsed;
        try {
            parsed = Long.parseLong(trimmed);
        } catch (NumberFormatException ex) {
            throw new BadRequestException(VALUE_INVALID_CODE);
        }
        if ("platform.upload.max_file_size_mb".equals(key) && (parsed < 1 || parsed > 100)) {
            throw new BadRequestException(VALUE_INVALID_CODE);
        }
        if ("platform.session.timeout_minutes".equals(key) && (parsed < 5 || parsed > 10080)) {
            throw new BadRequestException(VALUE_INVALID_CODE);
        }
        if ("platform.subscription.grace_period_days".equals(key) && (parsed < 0 || parsed > 60)) {
            throw new BadRequestException(VALUE_INVALID_CODE);
        }
        return Long.toString(parsed);
    }

    private String validateBoolean(String rawValue) {
        String lower = rawValue.trim().toLowerCase(Locale.ROOT);
        if (!"true".equals(lower) && !"false".equals(lower)) {
            throw new BadRequestException(VALUE_INVALID_CODE);
        }
        return lower;
    }

    private String validateJson(String rawValue) {
        String trimmed = rawValue.trim();
        if (trimmed.isEmpty()) {
            throw new BadRequestException(VALUE_INVALID_CODE);
        }
        try {
            JsonNode node = objectMapper.readTree(trimmed);
            if (node == null || (!node.isObject() && !node.isArray())) {
                throw new BadRequestException(VALUE_INVALID_CODE);
            }
            return trimmed;
        } catch (JacksonException ex) {
            throw new BadRequestException(VALUE_INVALID_CODE);
        }
    }

    private String resolveLoginName(UUID accountId) {
        if (accountId == null) {
            return null;
        }
        return accountRepository.findById(accountId).map(Account::getLoginName).orElse(null);
    }

    private static UUID requireAdminAccountId(SessionIdentity identity) {
        if (identity == null || identity.principal() == null) {
            throw new AuthFailure(HttpStatus.UNAUTHORIZED, PropertyMessages.SESSION_INVALID);
        }
        if (identity.principal().role() != AccountRole.ADMIN || identity.principal().accountId() == null) {
            throw new AuthFailure(HttpStatus.FORBIDDEN, PropertyMessages.FORBIDDEN);
        }
        return identity.principal().accountId();
    }

    private static PlatformSettingResponse toResponse(PlatformSetting setting, String updatedByLoginName) {
        return new PlatformSettingResponse(
                setting.getSettingKey(),
                setting.getSettingValue(),
                setting.getDefaultValue(),
                setting.getSettingType(),
                setting.getDescription(),
                setting.getUpdatedByAccountId(),
                updatedByLoginName,
                setting.getUpdatedAt()
        );
    }
}
