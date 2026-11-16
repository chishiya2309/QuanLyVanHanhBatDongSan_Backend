package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.TerminationRecord;

import java.util.Optional;
import java.util.UUID;

@Repository
public interface TerminationRecordRepository extends JpaRepository<TerminationRecord, UUID> {

    Optional<TerminationRecord> findByRentalContract_Id(UUID rentalContractId);

    Optional<TerminationRecord> findByRentalContract_IdAndRentalContract_Host_Id(UUID rentalContractId, UUID hostId);
}
