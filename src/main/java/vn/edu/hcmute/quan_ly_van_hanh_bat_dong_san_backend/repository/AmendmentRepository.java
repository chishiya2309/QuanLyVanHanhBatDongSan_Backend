package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.Amendment;

import java.util.List;
import java.util.UUID;

@Repository
public interface AmendmentRepository extends JpaRepository<Amendment, UUID> {
    List<Amendment> findAllByRentalContract_IdOrderByRecordedAtDesc(UUID rentalContractId);
}
