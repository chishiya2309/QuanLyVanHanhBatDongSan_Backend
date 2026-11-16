package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.HandoverReport;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.HandoverType;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface HandoverReportRepository extends JpaRepository<HandoverReport, UUID> {

    @Query("SELECT hr FROM HandoverReport hr " +
           "JOIN hr.roomTenancy rt " +
           "JOIN rt.rentalContract rc " +
           "WHERE hr.id = :id AND rc.host.id = :hostId")
    Optional<HandoverReport> findByIdAndHostId(@Param("id") UUID id, @Param("hostId") UUID hostId);

    boolean existsByRoomTenancy_IdAndTypeAndConfirmedTrue(UUID roomTenancyId, HandoverType type);

    Optional<HandoverReport> findFirstByRoomTenancy_IdAndTypeOrderByRecordedAtDesc(UUID roomTenancyId, HandoverType type);

    Optional<HandoverReport> findFirstByRoomTenancy_IdAndTypeAndConfirmedTrueOrderByRecordedAtDesc(UUID roomTenancyId, HandoverType type);

    Optional<HandoverReport> findFirstByRoomTenancy_IdAndTypeAndConfirmedFalseOrderByRecordedAtDesc(UUID roomTenancyId, HandoverType type);

    @Query("SELECT hr FROM HandoverReport hr " +
           "JOIN hr.roomTenancy rt " +
           "WHERE rt.rentalContract.id = :contractId " +
           "ORDER BY hr.recordedAt DESC")
    List<HandoverReport> findAllByRentalContractIdOrderByRecordedAtDesc(@Param("contractId") UUID contractId);

    List<HandoverReport> findAllByRoomTenancy_IdOrderByRecordedAtDesc(UUID roomTenancyId);
}
