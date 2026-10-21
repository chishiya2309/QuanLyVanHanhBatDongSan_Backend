package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.PendingExternalLogin;
import java.util.Optional;
import java.util.UUID;

public interface PendingExternalLoginRepository extends JpaRepository<PendingExternalLogin, UUID> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from PendingExternalLogin p where p.id = :id")
    Optional<PendingExternalLogin> lockById(UUID id);
}
