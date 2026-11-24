package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.CatalogService;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.CatalogSystemCode;
import java.util.*;

public interface CatalogServiceRepository extends JpaRepository<CatalogService, UUID> {
    List<CatalogService> findAllByHostIdOrderByNameAscIdAsc(UUID hostId);
    List<CatalogService> findAllByHostIdAndMethodOrderByNameAsc(UUID hostId, vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.ChargeMethod method);
    Optional<CatalogService> findByIdAndHostId(UUID id, UUID hostId);
    boolean existsByHostIdAndSystemCode(UUID hostId, CatalogSystemCode code);
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from CatalogService s where s.id = :id and s.host.id = :hostId")
    Optional<CatalogService> lockByIdAndHostId(UUID id, UUID hostId);
}
