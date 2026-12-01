package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.PropertyMessages;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.UpdateHostBrandRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.HostBrandResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.HostLogoUploadResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.AuthFailure;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.BadRequestException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.ConflictException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.Host;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.BrandInfo;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.SessionIdentity;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.HostRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.AuthorizationService;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.HostBrandLogoStorageService;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.HostBrandSettingsService;

import java.io.IOException;
import java.time.Instant;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class HostBrandSettingsServiceImpl implements HostBrandSettingsService {
    private static final long MAX_LOGO_BYTES = 2L * 1024 * 1024;
    private static final String BRAND_LOGO_INVALID = "BRAND_LOGO_INVALID";
    private static final String BRAND_CONTACT_DUPLICATE = "BRAND_CONTACT_DUPLICATE";

    private final AuthorizationService authorizationService;
    private final HostRepository hostRepository;
    private final HostBrandLogoStorageService logoStorageService;

    @Override
    @Transactional(readOnly = true)
    public HostBrandResponse getBrand(SessionIdentity identity) {
        UUID hostId = HostExpirySettingsServiceImpl.hostId(identity, authorizationService);
        Host host = hostRepository.findById(hostId)
                .orElseThrow(() -> new AuthFailure(HttpStatus.FORBIDDEN, PropertyMessages.FORBIDDEN));
        return toResponse(host, null);
    }

    @Override
    public HostLogoUploadResponse uploadLogo(SessionIdentity identity, MultipartFile file) {
        UUID hostId = HostExpirySettingsServiceImpl.hostId(identity, authorizationService);
        if (file == null || file.isEmpty() || file.getSize() > MAX_LOGO_BYTES) {
            throw new BadRequestException(BRAND_LOGO_INVALID);
        }
        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException ex) {
            throw new BadRequestException(BRAND_LOGO_INVALID);
        }
        if (bytes.length == 0 || bytes.length > MAX_LOGO_BYTES) {
            throw new BadRequestException(BRAND_LOGO_INVALID);
        }
        ImageFormat format = detectAndValidateImageFormat(file.getContentType(), bytes);
        if (format == null) {
            throw new BadRequestException(BRAND_LOGO_INVALID);
        }
        return logoStorageService.upload(hostId, bytes, format.contentType, format.extension);
    }

    @Override
    @Transactional
    public HostBrandResponse updateBrand(SessionIdentity identity, UpdateHostBrandRequest request) {
        UUID hostId = HostExpirySettingsServiceImpl.hostId(identity, authorizationService);
        Host host = hostRepository.findById(hostId)
                .orElseThrow(() -> new AuthFailure(HttpStatus.FORBIDDEN, PropertyMessages.FORBIDDEN));

        String oldLogoObjectKey = host.getLogoObjectKey();
        String newLogoUrl;
        String newLogoObjectKey;

        if (request.removeLogo()) {
            newLogoUrl = null;
            newLogoObjectKey = null;
        } else if (request.logoObjectKey() != null && !request.logoObjectKey().isBlank()) {
            String candidateKey = request.logoObjectKey().trim();
            boolean keepingExisting = Objects.equals(candidateKey, oldLogoObjectKey);
            if (!keepingExisting && !logoStorageService.isValidManagedKeyForHost(hostId, candidateKey)) {
                throw new BadRequestException(BRAND_LOGO_INVALID);
            }
            newLogoObjectKey = candidateKey;
            newLogoUrl = normalizeOptional(request.logoUrl());
        } else {
            newLogoObjectKey = oldLogoObjectKey;
            String requestedUrl = normalizeOptional(request.logoUrl());
            newLogoUrl = requestedUrl != null ? requestedUrl : host.getLogoUrl();
        }

        String businessName = request.businessName().trim();
        String officeAddress = normalizeOptional(request.officeAddress());
        String businessPhone = request.businessPhone().trim();
        String businessEmail = request.businessEmail().trim().toLowerCase(Locale.ROOT);

        host.updateBrand(new BrandInfo(businessName, officeAddress, businessPhone, businessEmail, newLogoUrl));
        host.applyBrandLogo(newLogoUrl, newLogoObjectKey);

        try {
            hostRepository.saveAndFlush(host);
        } catch (DataIntegrityViolationException ex) {
            if (isBrandContactDuplicate(ex)) {
                throw new ConflictException(BRAND_CONTACT_DUPLICATE);
            }
            throw ex;
        }

        if (oldLogoObjectKey != null && !Objects.equals(oldLogoObjectKey, newLogoObjectKey)) {
            scheduleOldLogoDeletion(oldLogoObjectKey);
        }

        return toResponse(host, Instant.now());
    }

    private void scheduleOldLogoDeletion(String oldLogoObjectKey) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    try {
                        logoStorageService.deleteQuietly(oldLogoObjectKey);
                    } catch (RuntimeException ex) {
                        log.warn("Post-commit cleanup of old host logo failed for key={}: {}",
                                oldLogoObjectKey, ex.getClass().getSimpleName());
                    }
                }
            });
        } else {
            try {
                logoStorageService.deleteQuietly(oldLogoObjectKey);
            } catch (RuntimeException ex) {
                log.warn("Cleanup of old host logo failed for key={}: {}",
                        oldLogoObjectKey, ex.getClass().getSimpleName());
            }
        }
    }

    private HostBrandResponse toResponse(Host host, Instant updatedAt) {
        String effectiveLogoUrl = host.getLogoUrl();
        if (host.getLogoObjectKey() != null) {
            String signed = logoStorageService.presign(host.getLogoObjectKey());
            if (signed != null) {
                effectiveLogoUrl = signed;
            }
        }
        return new HostBrandResponse(
                host.getId(),
                host.getBusinessName(),
                host.getOfficeAddress(),
                host.getBusinessPhone(),
                host.getBusinessEmail(),
                effectiveLogoUrl,
                host.getLogoObjectKey(),
                updatedAt
        );
    }

    private static boolean isBrandContactDuplicate(DataIntegrityViolationException ex) {
        for (Throwable cause = ex; cause != null; cause = cause.getCause()) {
            if (cause instanceof ConstraintViolationException violation) {
                String constraint = violation.getConstraintName();
                if (constraint != null) {
                    String lower = constraint.toLowerCase(Locale.ROOT);
                    if (lower.contains("uk_hosts_business_email") || lower.contains("uk_hosts_business_phone")) {
                        return true;
                    }
                }
                if ("23505".equals(violation.getSQLState())) {
                    return true;
                }
            }
        }
        String msg = ex.getMostSpecificCause() != null ? ex.getMostSpecificCause().getMessage() : ex.getMessage();
        if (msg != null) {
            String lower = msg.toLowerCase(Locale.ROOT);
            return lower.contains("uk_hosts_business_email") || lower.contains("uk_hosts_business_phone");
        }
        return false;
    }

    private static String normalizeOptional(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    static ImageFormat detectAndValidateImageFormat(String rawContentType, byte[] bytes) {
        if (rawContentType == null || bytes == null) {
            return null;
        }
        String contentType = rawContentType.toLowerCase(Locale.ROOT).split(";")[0].trim();
        if (isPng(bytes) && "image/png".equals(contentType)) {
            return new ImageFormat("image/png", "png");
        }
        if (isJpeg(bytes) && ("image/jpeg".equals(contentType) || "image/jpg".equals(contentType))) {
            return new ImageFormat("image/jpeg", "jpg");
        }
        if (isWebp(bytes) && "image/webp".equals(contentType)) {
            return new ImageFormat("image/webp", "webp");
        }
        return null;
    }

    private static boolean isPng(byte[] bytes) {
        return bytes.length >= 8
                && (bytes[0] & 0xFF) == 0x89
                && bytes[1] == 0x50
                && bytes[2] == 0x4E
                && bytes[3] == 0x47
                && bytes[4] == 0x0D
                && bytes[5] == 0x0A
                && bytes[6] == 0x1A
                && bytes[7] == 0x0A;
    }

    private static boolean isJpeg(byte[] bytes) {
        return bytes.length >= 3
                && (bytes[0] & 0xFF) == 0xFF
                && (bytes[1] & 0xFF) == 0xD8
                && (bytes[2] & 0xFF) == 0xFF;
    }

    private static boolean isWebp(byte[] bytes) {
        return bytes.length >= 12
                && bytes[0] == 'R' && bytes[1] == 'I' && bytes[2] == 'F' && bytes[3] == 'F'
                && bytes[8] == 'W' && bytes[9] == 'E' && bytes[10] == 'B' && bytes[11] == 'P';
    }

    record ImageFormat(String contentType, String extension) {}
}
