package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository;

import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.*;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

@Repository
@RequiredArgsConstructor
public class AutomaticPaymentRepository {
    private final EntityManager entities;

    public void persist(Object entity) {
        entities.persist(entity);
    }

    public void flush() {
        entities.flush();
    }

    public Optional<AutomaticPaymentSession> session(UUID id) {
        return Optional.ofNullable(entities.find(AutomaticPaymentSession.class, id));
    }

    public Optional<AutomaticPaymentSession> byBankHubToken(UUID token) {
        return entities.createQuery("from AutomaticPaymentSession s where s.bankhubTokenXid = :token",
                AutomaticPaymentSession.class).setParameter("token", token).getResultList().stream().findFirst();
    }

    public Optional<AutomaticPaymentConnection> latestBankHub(UUID source) {
        return entities.createQuery("""
                from AutomaticPaymentConnection c where c.sourceId = :source and c.mode = 'SANDBOX'
                order by c.connectedAt desc
                """, AutomaticPaymentConnection.class).setParameter("source", source).setMaxResults(1).getResultList().stream().findFirst();
    }

    public Optional<AutomaticPaymentConnection> currentBankHub(UUID account) {
        return entities.createQuery("""
                from AutomaticPaymentConnection c where c.externalId = :account and c.mode = 'SANDBOX'
                and c.provider = 'SEPAY_BANK_HUB' and c.endedAt is null
                """, AutomaticPaymentConnection.class).setParameter("account", account.toString()).getResultList().stream().findFirst();
    }

    public boolean wasBankHubEnabled(UUID source, UUID account, Instant when) {
        return entities.createQuery("""
                select count(w) from AutomaticPaymentWindow w, AutomaticPaymentConnection c
                where c.id = w.connectionId and c.sourceId = :source and c.externalId = :account
                and c.mode = 'SANDBOX' and c.provider = 'SEPAY_BANK_HUB'
                and w.startedAt <= :when and (w.endedAt is null or w.endedAt > :when)
                """, Long.class).setParameter("source", source).setParameter("account", account.toString())
                .setParameter("when", when).getSingleResult() > 0;
    }

    public Optional<AutomaticPaymentSession> pendingSession(UUID sourceId) {
        return entities.createQuery("""
                from AutomaticPaymentSession s where s.sourceId = :source
                and s.state not in (COMPLETED, CLOSED)
                """, AutomaticPaymentSession.class).setParameter("source", sourceId).getResultList().stream().findFirst();
    }

    public Optional<AutomaticPaymentConnection> current(UUID sourceId) {
        return entities.createQuery("""
                from AutomaticPaymentConnection c where c.sourceId = :source and c.endedAt is null
                """, AutomaticPaymentConnection.class).setParameter("source", sourceId).getResultList().stream().findFirst();
    }

    public void invalidateForSourceChange(UUID sourceId, boolean bankChanged, Instant now) {
        current(sourceId).ifPresent(connection -> {
            closeWindow(connection.getId(), now);
            connection.sourceChanged(bankChanged);
        });
    }

    public boolean externalIdInUse(String provider, String mode, String externalId, UUID sourceId) {
        return entities.createQuery("""
                select count(c) from AutomaticPaymentConnection c
                where c.provider = :provider and c.mode = :mode and c.externalId = :external
                and c.sourceId <> :source and c.endedAt is null
                """, Long.class).setParameter("provider", provider).setParameter("mode", mode)
                .setParameter("external", externalId).setParameter("source", sourceId).getSingleResult() > 0;
    }

    public void closeWindow(UUID connectionId, Instant now) {
        entities.createQuery("""
                update AutomaticPaymentWindow w set w.endedAt = :now
                where w.connectionId = :connection and w.endedAt is null
                """).setParameter("connection", connectionId).setParameter("now", now).executeUpdate();
    }

    public boolean wasEnabled(UUID connectionId, Instant when) {
        return entities.createQuery("""
                select count(w) from AutomaticPaymentWindow w where w.connectionId = :connection
                and w.startedAt <= :when and (w.endedAt is null or w.endedAt > :when)
                """, Long.class).setParameter("connection", connectionId).setParameter("when", when).getSingleResult() > 0;
    }

    public Optional<AutomaticPaymentEvent> event(AutomaticPaymentConnection connection, String eventId) {
        return entities.createQuery("""
                from AutomaticPaymentEvent e where e.sourceId = :source and e.provider = :provider
                and e.mode = :mode and e.eventId = :event
                """, AutomaticPaymentEvent.class).setParameter("source", connection.getSourceId())
                .setParameter("provider", connection.getProvider()).setParameter("mode", connection.getMode())
                .setParameter("event", eventId).getResultList().stream().findFirst();
    }
}
