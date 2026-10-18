package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.Host;
import java.util.UUID;

public interface HostRepository extends JpaRepository<Host, UUID> {
    @Query("select (count(h) > 0) from Host h where lower(h.businessEmail) = lower(:email)")
    boolean existsByEmailIgnoreCase(@Param("email") String email);

    @Query("select (count(h) > 0) from Host h where h.businessPhone = :phoneNumber")
    boolean existsByPhoneNumber(@Param("phoneNumber") String phoneNumber);
}
