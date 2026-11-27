package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository;

import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;

@Repository
@RequiredArgsConstructor
public class SchedulerLockRepository {
    private final EntityManager entities;

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public boolean tryAcquire(String lockName, String owner, Instant now, Instant lockedUntil) {
        OffsetDateTime nowTs = OffsetDateTime.ofInstant(now, ZoneOffset.UTC);
        OffsetDateTime untilTs = OffsetDateTime.ofInstant(lockedUntil, ZoneOffset.UTC);
        int affected = entities.createNativeQuery("""
                insert into scheduler_locks(lock_name, locked_until, locked_by, acquired_at)
                values (:lockName, :lockedUntil, :owner, :now)
                on conflict (lock_name) do update
                set locked_until = excluded.locked_until,
                    locked_by = excluded.locked_by,
                    acquired_at = excluded.acquired_at
                where scheduler_locks.locked_until <= :now
                   or scheduler_locks.locked_by = :owner
                """)
                .setParameter("lockName", lockName)
                .setParameter("lockedUntil", untilTs)
                .setParameter("owner", owner)
                .setParameter("now", nowTs)
                .executeUpdate();
        return affected == 1;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void release(String lockName, String owner) {
        entities.createNativeQuery("""
                delete from scheduler_locks
                where lock_name = :lockName and locked_by = :owner
                """)
                .setParameter("lockName", lockName)
                .setParameter("owner", owner)
                .executeUpdate();
    }
}
