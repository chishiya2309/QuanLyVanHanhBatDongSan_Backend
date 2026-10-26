package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import jakarta.persistence.LockModeType;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.Account;
import java.util.UUID;
import java.util.Optional;

public interface AccountRepository extends JpaRepository<Account, UUID> {
    boolean existsByLoginNameNorm(String loginNameNorm);
    Optional<Account> findByLoginNameNorm(String loginNameNorm);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from Account a where a.id = :id")
    Optional<Account> lockById(UUID id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from Account a where a.loginNameNorm = :loginNameNorm")
    Optional<Account> lockByLoginNameNorm(String loginNameNorm);
}
