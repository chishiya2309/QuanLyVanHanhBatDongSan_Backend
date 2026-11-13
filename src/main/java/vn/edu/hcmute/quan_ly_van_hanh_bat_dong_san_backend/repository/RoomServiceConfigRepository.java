package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository;

import org.springframework.data.jpa.repository.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.RoomServiceConfig;
import java.util.*;

public interface RoomServiceConfigRepository extends JpaRepository<RoomServiceConfig, UUID> {
    @Query("select c from RoomServiceConfig c join fetch c.catalogService s where c.room.id=:roomId and c.room.floor.building.area.host.id=:hostId and s.host.id=:hostId order by s.name,s.id")
    List<RoomServiceConfig> forRoom(UUID roomId, UUID hostId);
    boolean existsByRoomIdAndCatalogServiceId(UUID roomId, UUID serviceId);
    @Query("select c from RoomServiceConfig c join fetch c.room r join fetch r.floor f join fetch f.building b join fetch c.catalogService s where c.id=:id and s.host.id=:hostId and b.area.host.id=:hostId")
    Optional<RoomServiceConfig> findScoped(UUID id, UUID hostId);
}
