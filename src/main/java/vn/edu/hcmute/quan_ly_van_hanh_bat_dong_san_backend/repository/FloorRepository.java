package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.Floor;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface FloorRepository extends JpaRepository<Floor, UUID> {

    // Bulk delete deliberately bypasses Floor.rooms cascade and orphan removal.
    @Modifying
    @Query(value = """
            DELETE FROM floors WHERE id = ?1 AND building_id = ?2
              AND NOT EXISTS (SELECT 1 FROM rooms WHERE floor_id = ?1)
            """, nativeQuery = true)
    int deleteIfEmpty(UUID floorId, UUID buildingId);

    @Query(value = "SELECT count(*) FROM rooms WHERE floor_id = ?1", nativeQuery = true)
    long countRooms(UUID floorId);

    List<Floor> findAllByBuildingIdOrderByLevelAsc(UUID buildingId);

    Optional<Floor> findByIdAndBuildingId(UUID id, UUID buildingId);

    Optional<Floor> findByIdAndBuilding_Area_Host_Id(UUID id, UUID hostId);

    boolean existsByBuildingIdAndLevel(UUID buildingId, Integer level);

    boolean existsByBuildingIdAndLevelAndIdNot(UUID buildingId, Integer level, UUID id);
}

