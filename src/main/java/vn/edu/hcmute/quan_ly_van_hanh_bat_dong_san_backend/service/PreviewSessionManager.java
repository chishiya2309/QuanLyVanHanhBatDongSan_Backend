package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.DocumentMessages;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.DocumentPreviewResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.AuthFailure;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Manages transient in-memory preview sessions with 30-minute TTL (UC79).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PreviewSessionManager {

    private final Map<String, PreviewSession> sessionCache = new ConcurrentHashMap<>();

    private static final Duration PREVIEW_TTL = Duration.ofMinutes(30);

    @Value("${server.servlet.context-path:}")
    private String contextPath;

    public DocumentPreviewResponse createSession(byte[] pdfBytes, UUID hostId, String templateName, UUID templateVersionId, Integer versionNo) {
        String token = UUID.randomUUID().toString();
        Instant now = Instant.now();
        Instant expiresAt = now.plus(PREVIEW_TTL);

        PreviewSession session = new PreviewSession(token, hostId, pdfBytes, templateName, templateVersionId, versionNo, expiresAt);
        sessionCache.put(token, session);

        String previewUrl = contextPath + "/api/v1/documents/preview/" + token;

        return DocumentPreviewResponse.builder()
                .previewToken(token)
                .previewUrl(previewUrl)
                .expiresAt(expiresAt)
                .templateVersionId(templateVersionId)
                .templateName(templateName)
                .versionNo(versionNo)
                .build();
    }

    public byte[] getPdfBytes(String token, UUID hostId) {
        PreviewSession session = sessionCache.get(token);
        if (session == null || Instant.now().isAfter(session.getExpiresAt())) {
            if (session != null) {
                sessionCache.remove(token);
            }
            throw new ResponseStatusException(HttpStatus.GONE, DocumentMessages.DOCUMENT_PREVIEW_EXPIRED);
        }

        if (!session.getHostId().equals(hostId)) {
            throw new AuthFailure(HttpStatus.FORBIDDEN, DocumentMessages.FORBIDDEN);
        }

        return session.getPdfBytes();
    }

    public void cleanupExpired() {
        Instant now = Instant.now();
        sessionCache.entrySet().removeIf(entry -> now.isAfter(entry.getValue().getExpiresAt()));
    }

    @Getter
    @RequiredArgsConstructor
    public static class PreviewSession {
        private final String token;
        private final UUID hostId;
        private final byte[] pdfBytes;
        private final String templateName;
        private final UUID templateVersionId;
        private final Integer versionNo;
        private final Instant expiresAt;
    }
}
