package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.AuthSession;
import java.util.Optional;
import java.util.UUID;

public interface AuthSessionRepository extends JpaRepository<AuthSession, UUID> {
    @Query("""
        select h.id from AuthSession s join s.account a join a.hostProfile h
        where s.id=:sessionId and a.id=:accountId
          and a.role=vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AccountRole.HOST
          and a.status=vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AccountStatus.ACTIVE
          and s.revokedAt is null and s.expiresAt>:now and s.absoluteExpiresAt>:now
        """)
    Optional<UUID> findValidHostId(UUID sessionId, UUID accountId, java.time.Instant now);

    @Override
    @EntityGraph(attributePaths = {"account", "account.hostProfile", "account.customerProfile", "account.customerProfile.host"})
    Optional<AuthSession> findById(UUID id);

    @Query("select s.id from AuthSession s where s.tokenHash = :hash")
    Optional<UUID> findIdByTokenHash(String hash);

    @Query("select s.account.id from AuthSession s where s.id = :id")
    Optional<UUID> findAccountIdById(UUID id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from AuthSession s where s.id = :id")
    Optional<AuthSession> lockById(UUID id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from AuthSession s where s.account.id = :accountId and s.revokedAt is null")
    java.util.List<AuthSession> lockActiveByAccountId(@org.springframework.data.repository.query.Param("accountId") UUID accountId);
}

