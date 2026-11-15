package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository;

import org.springframework.data.jpa.repository.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.BuildingServiceConfig;
import java.util.*;

public interface BuildingServiceConfigRepository extends JpaRepository<BuildingServiceConfig, UUID> {
    @Query("select c from BuildingServiceConfig c join fetch c.catalogService s where c.building.id=:buildingId and c.building.area.host.id=:hostId and s.host.id=:hostId")
    List<BuildingServiceConfig> forBuilding(UUID buildingId, UUID hostId);
    @Query("select c from BuildingServiceConfig c join fetch c.building b where c.catalogService.id=:serviceId and c.catalogService.host.id=:hostId and b.area.host.id=:hostId order by b.name,b.id")
    List<BuildingServiceConfig> forPolicy(UUID serviceId, UUID hostId);
    @Query("select c.catalogService.id from BuildingServiceConfig c where c.building.id=:buildingId and c.building.area.host.id=:hostId and c.catalogService.host.id=:hostId and c.defaultForNewRoom=true order by c.catalogService.id")
    List<UUID> defaultServiceIds(UUID buildingId, UUID hostId);
    @Query("select c from BuildingServiceConfig c where c.building.id=:buildingId and c.catalogService.id=:serviceId and c.building.area.host.id=:hostId and c.catalogService.host.id=:hostId")
    Optional<BuildingServiceConfig> findScoped(UUID buildingId, UUID serviceId, UUID hostId);
}
