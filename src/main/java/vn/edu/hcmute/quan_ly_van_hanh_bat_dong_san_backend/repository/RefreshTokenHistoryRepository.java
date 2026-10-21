package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository;

import org.springframework.data.jpa.repository.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.RefreshTokenHistory;
import java.util.Optional;
import java.util.UUID;

public interface RefreshTokenHistoryRepository extends JpaRepository<RefreshTokenHistory, String> {
    @Query("select h.session.id from RefreshTokenHistory h where h.tokenHash = :hash")
    Optional<UUID> findSessionIdByTokenHash(String hash);
}
