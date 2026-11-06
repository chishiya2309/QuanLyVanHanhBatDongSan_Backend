package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository;

import org.springframework.data.jpa.repository.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.PriceRevision;
import java.util.*;

public interface PriceRevisionRepository extends JpaRepository<PriceRevision, UUID> {
    @Query("select p from PriceRevision p where p.catalogService.host.id = :hostId and p.catalogService.id in :ids order by p.effectiveFrom, p.id")
    List<PriceRevision> historyForServices(UUID hostId, Collection<UUID> ids);
}
