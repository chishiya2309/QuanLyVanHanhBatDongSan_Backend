package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.PasswordResetToken;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface PasswordResetTokenRepository extends JpaRepository<PasswordResetToken, UUID> {
    @EntityGraph(attributePaths = "account")
    Optional<PasswordResetToken> findByTokenHash(String tokenHash);

    @Query("select t.account.id from PasswordResetToken t where t.tokenHash = :hash")
    Optional<UUID> findAccountIdByTokenHash(String hash);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select t from PasswordResetToken t where t.tokenHash = :hash")
    Optional<PasswordResetToken> lockByTokenHash(String hash);

    @Modifying(flushAutomatically = true)
    @Query("update PasswordResetToken t set t.invalidatedAt = :now where t.account.id = :accountId "
            + "and t.id <> :usedId and t.usedAt is null and t.invalidatedAt is null")
    void invalidateUnused(UUID accountId, UUID usedId, Instant now);
    @Modifying(flushAutomatically = true)
    @Query("update PasswordResetToken t set t.invalidatedAt = :now where t.account.id = :accountId "
            + "and t.usedAt is null and t.invalidatedAt is null")
    void invalidateAllUnused(UUID accountId, Instant now);
}
