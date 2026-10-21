package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service;

import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.Clock;

@Service
@RequiredArgsConstructor
public class SessionMaintenance {
    private final EntityManager entities;
    private final Clock clock;

    @Scheduled(fixedDelayString = "${app.auth.cleanup-delay:PT1H}", initialDelayString = "${app.auth.cleanup-delay:PT1H}")
    @Transactional
    public void removeExpiredRecords() {
        var now = clock.instant();
        entities.createQuery("delete from RefreshTokenHistory h where h.session.absoluteExpiresAt <= :now")
                .setParameter("now", now).executeUpdate();
        entities.createQuery("delete from AuthSession s where s.absoluteExpiresAt <= :now")
                .setParameter("now", now).executeUpdate();
        entities.createQuery("delete from PendingExternalLogin p where p.expiresAt <= :now")
                .setParameter("now", now).executeUpdate();
    }
}
