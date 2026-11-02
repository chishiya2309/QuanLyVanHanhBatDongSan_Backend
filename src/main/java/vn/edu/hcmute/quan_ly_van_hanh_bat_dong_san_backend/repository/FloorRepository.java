package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.Floor;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface FloorRepository extends JpaRepository<Floor, UUID> {

    List<Floor> findAllByBuildingIdOrderByLevelAsc(UUID buildingId);

    Optional<Floor> findByIdAndBuildingId(UUID id, UUID buildingId);

    Optional<Floor> findByIdAndBuilding_Area_Host_Id(UUID id, UUID hostId);

    boolean existsByBuildingIdAndLevel(UUID buildingId, Integer level);

    boolean existsByBuildingIdAndLevelAndIdNot(UUID buildingId, Integer level, UUID id);
}

