package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.Building;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface BuildingRepository extends JpaRepository<Building, UUID> {

    long countByArea_Host_Id(UUID hostId);

    List<Building> findAllByArea_Host_IdOrderByCreatedAtDesc(UUID hostId);

    Optional<Building> findByIdAndArea_Host_Id(UUID id, UUID hostId);
}

