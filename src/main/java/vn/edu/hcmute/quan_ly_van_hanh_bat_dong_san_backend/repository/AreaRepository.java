package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.Area;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface AreaRepository extends JpaRepository<Area, UUID> {

    List<Area> findAllByHostIdOrderByCreatedAtDesc(UUID hostId);

    List<Area> findAllByHostIdAndActiveTrueOrderByCreatedAtDesc(UUID hostId);

    Optional<Area> findByIdAndHostId(UUID id, UUID hostId);
}
