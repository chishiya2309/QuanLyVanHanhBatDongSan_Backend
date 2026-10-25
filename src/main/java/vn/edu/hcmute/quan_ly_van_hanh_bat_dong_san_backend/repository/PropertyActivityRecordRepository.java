package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.PropertyActivityRecord;

import java.util.List;
import java.util.UUID;

@Repository
public interface PropertyActivityRecordRepository extends JpaRepository<PropertyActivityRecord, UUID> {

    List<PropertyActivityRecord> findAllByAreaIdOrderByChangedAtDesc(UUID areaId);
}
