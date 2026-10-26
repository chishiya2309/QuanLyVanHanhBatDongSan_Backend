package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.AdminProfile;
import java.util.*;

public interface AdminProfileRepository extends JpaRepository<AdminProfile, UUID> {
    Optional<AdminProfile> findByAccountId(UUID accountId);
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from AdminProfile p where p.account.id = :accountId")
    Optional<AdminProfile> lockByAccountId(UUID accountId);
}
