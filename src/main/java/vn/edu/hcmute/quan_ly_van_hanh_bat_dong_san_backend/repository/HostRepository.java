package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.Host;
import java.util.UUID;
import java.util.Optional;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;

public interface HostRepository extends JpaRepository<Host, UUID> {
    @Modifying
    @Query(value = "update hosts set expiry_threshold_days = :days where id = :id", nativeQuery = true)
    int updateExpiryThreshold(@Param("id") UUID id, @Param("days") int days);

    @Modifying
    @Query(value = "update hosts set auto_draft_enabled = :enabled, auto_draft_updated_at = :updatedAt where id = :id", nativeQuery = true)
    int updateAutoDraftEnabled(@Param("id") UUID id, @Param("enabled") boolean enabled, @Param("updatedAt") java.time.Instant updatedAt);

    @Query("select h from Host h join fetch h.account where h.autoDraftEnabled = true")
    java.util.List<Host> findAllAutoDraftEnabledWithAccount();

    Optional<Host> findByAccountId(UUID accountId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select h from Host h where h.account.id = :accountId")
    Optional<Host> lockByAccountId(UUID accountId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select h from Host h where h.id = :id")
    Optional<Host> findByIdForUpdate(@Param("id") UUID id);

    boolean existsByBusinessPhoneAndIdNot(String businessPhone, UUID id);
    boolean existsByLogoObjectKey(String logoObjectKey);

    @Query("select (count(h) > 0) from Host h where lower(h.businessEmail) = lower(:email)")
    boolean existsByEmailIgnoreCase(@Param("email") String email);

    @Query("select (count(h) > 0) from Host h where h.businessPhone = :phoneNumber")
    boolean existsByPhoneNumber(@Param("phoneNumber") String phoneNumber);
}
